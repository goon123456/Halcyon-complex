package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/** A skin the Molt has grown out of. It stands where it was left, and now and then there is somebody in it again. */
public class Husk extends Mob {
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(Husk.class, EntityDataSerializers.FLOAT);
    private static final int FOOLS = 200;
    private static final double NOTICED = 26;
    /** The Molt is in here. Whoever looks closely can tell. */
    private static final EntityDataAccessor<Boolean> FULL = SynchedEntityData.defineId(Husk.class, EntityDataSerializers.BOOLEAN);
    @Nullable private UUID owner;
    /** A person stepped out of this one: ticks for which it is still taken for them. */
    private int fools;
    /** Only used on the client. */
    public Object clientAnimation;
    public int clientHit = 1000;

    public Husk(EntityType<? extends Husk> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    static Husk leave(ServerLevel level, Molt from, double x, double y, double z, float yaw, float size) {
        Husk h = new Husk(ModEntities.HUSK.get(), level);
        h.owner = from.getUUID();
        h.entityData.set(SIZE, size);
        h.refreshDimensions();
        h.moveTo(x, y, z, yaw, 0);
        h.setYBodyRot(yaw);
        h.setYHeadRot(yaw);
        level.addFreshEntity(h);
        return h;
    }

    /** They were in it until now. */
    public static void shed(ServerLevel level, net.minecraft.world.entity.player.Player who) {
        Husk h = new Husk(ModEntities.HUSK.get(), level);
        h.fools = FOOLS;
        h.moveTo(who.getX(), who.getY(), who.getZ(), who.yBodyRot, 0);
        h.setYBodyRot(who.yBodyRot);
        h.setYHeadRot(who.yBodyRot);
        level.addFreshEntity(h);
    }

    /** Everything goes to it, and the first that gets there finds out. */
    private void fool(ServerLevel level) {
        if (--fools == 0) {
            kill();
            return;
        }
        if (fools % 10 != 0) return;
        for (Mob m : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(NOTICED), m -> m != this && m.isAlive() && !(m instanceof Husk))) {
            com.halcyon.graft.Grafts.lure(m, position());
            if (fools < FOOLS - 30 && m instanceof net.minecraft.world.entity.monster.Enemy && m.distanceTo(this) < m.getBbWidth() / 2 + 1) {
                Blood.burst(level, position().add(0, 1.1, 0), new net.minecraft.world.phys.Vec3(0, 0.25, 0), 16, Blood.Kind.RED);
                fools = 0;
                kill();
                return;
            }
        }
    }

    public float size() { return entityData.get(SIZE); }
    public boolean full() { return entityData.get(FULL); }
    void full(boolean on) { entityData.set(FULL, on); }
    boolean of(Molt m) { return m.getUUID().equals(owner); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SIZE, 1f);
        builder.define(FULL, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.scalable(0.6f, 1.8f).scale(size());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level() instanceof ServerLevel level && full() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            full(false);
            if (owner != null && level.getEntity(owner) instanceof Molt m && m.isAlive()) {
                Blood.burst(level, position().add(0, 1.2 * size(), 0), new net.minecraft.world.phys.Vec3(0, 0.3, 0), 30, Blood.Kind.RED);
                m.found(this, source, amount);
                return true;
            }
        }
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide) level().broadcastEntityEvent(this, Titan.EVENT_FLINCH);
        return hit;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == Titan.EVENT_FLINCH) clientHit = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    public void tick() {
        super.tick();
        yBodyRot = yHeadRot = getYRot();
        if (level().isClientSide) clientHit++;
        else if (fools > 0 && isAlive()) fool((ServerLevel) level());
        else if (tickCount % 100 == 50 && owner != null && !(((ServerLevel) level()).getEntity(owner) instanceof Molt m && m.isAlive()) && level().hasNearbyAlivePlayer(getX(), getY(), getZ(), 30) && random.nextInt(4) == 0) kill(); // there is nobody left to hold them up
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Size", size());
        tag.putBoolean("Full", full());
        tag.putInt("Fools", fools);
        if (owner != null) tag.putUUID("Owner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Size")) entityData.set(SIZE, tag.getFloat("Size"));
        full(tag.getBoolean("Full"));
        fools = tag.getInt("Fools");
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
        refreshDimensions();
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (!level().isClientSide && deathTime > 20 * 60 && !isRemoved()) remove(RemovalReason.KILLED);
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.MOLT_HUSK.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.MOLT_HUSK.get(); }
    @Override public boolean isInvulnerableTo(DamageSource source) { return source.getEntity() instanceof Molt || super.isInvulnerableTo(source); }
}
