package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.compat.Corpses;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One half of someone, lying where it was dropped. */
public class Remains extends Entity {
    private static final int LASTS = 20 * 60 * 5;
    /** From the floor to the middle of a body that lies on it. */
    private static final double THICK = 0.125;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> UPPER = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Quaternionf> FELL = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.QUATERNION);

    /** Whether a click on it opens anything. */
    private static final EntityDataAccessor<Boolean> OPENS = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.BOOLEAN);

    /** What they had on, see Worn. */
    private static final EntityDataAccessor<CompoundTag> WORN = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.COMPOUND_TAG);

    private int age, landed;
    /** The body the Corpse mod left, with their things in it, for as long as it lies under this one. */
    @Nullable private UUID corpse;

    public Remains(EntityType<? extends Remains> type, Level level) {
        super(type, level);
    }

    static void drop(Entity by, UUID owner, boolean upper, Tearing.Frame from, CompoundTag worn, @Nullable UUID corpse) {
        Remains r = new Remains(ModEntities.REMAINS.get(), by.level());
        r.setPos(from.at().subtract(0, THICK, 0));
        r.entityData.set(OWNER, Optional.of(owner));
        r.entityData.set(UPPER, upper);
        r.entityData.set(WORN, worn);
        r.entityData.set(FELL, new Quaternionf(from.turn()));
        Vec3 out = from.at().subtract(by.position()).multiply(1, 0, 1).normalize();
        double push = by instanceof Butcher b && b.tearing() == Tearing.BITE ? 0.11 : 0.05; // the one is dropped, the other flung out of a mouth
        r.setDeltaMovement(out.x * push, 0.02, out.z * push);
        r.corpse = corpse;
        r.cover();
        by.level().addFreshEntity(r);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, Optional.empty());
        builder.define(UPPER, true);
        builder.define(FELL, new Quaternionf());
        builder.define(OPENS, false);
        builder.define(WORN, new CompoundTag());
    }

    @Nullable
    public UUID owner() {
        return entityData.get(OWNER).orElse(null);
    }

    /** What they had on when they died. Only to look at. */
    public CompoundTag worn() {
        return entityData.get(WORN);
    }

    public boolean upper() {
        return entityData.get(UPPER);
    }

    /** Where it is now: the way it was dropped, turning over in the air until it lies on its back. */
    public Tearing.Frame frame(float partial) {
        Quaternionf start = entityData.get(FELL);
        Vector3f along = start.transform(new Vector3f(0, 1, 0));
        along.y = 0;
        if (along.lengthSquared() < 0.01f) along.set(0, 0, 1);
        along.normalize();
        Vector3f front = new Vector3f(0, 1, 0), left = along.cross(front, new Vector3f());
        Quaternionf flat = new Quaternionf().setFromNormalized(new Matrix3f(left, along, front));
        return new Tearing.Frame(getPosition(partial).add(0, THICK, 0), new Quaternionf(start).slerp(flat, Tearing.ramp(tickCount - 1 + partial, 0, 9)));
    }

    @Override
    public void tick() {
        super.tick();
        boolean was = onGround();
        double fall = getDeltaMovement().y;
        if (!level().isClientSide) {
            setDeltaMovement(getDeltaMovement().multiply(was ? 0.5 : 0.98, 1, was ? 0.5 : 0.98).add(0, isInWater() ? -0.01 : -0.06, 0));
            move(MoverType.SELF, getDeltaMovement());
        }
        if (!(level() instanceof ServerLevel server)) return;
        if (onGround() && !was) {
            if (landed == 0) {
                playSound(ModSounds.GORE_DROP.get(), 1.2f, upper() ? 0.95f : 1.1f);
                Blood.burst(server, position().add(0, 0.15, 0), new Vec3(0, 0.5, 0), (float) Math.min(16, 5 - fall * 18), Blood.Kind.RED);
            }
            landed = 1;
        }
        if (landed > 0 && ++landed < 90 && landed % 12 == 0) Blood.burst(server, position().add(0, 0.12, 0), new Vec3(0, 0.1, 0), 3, Blood.Kind.RED);
        cover();
        if (++age > LASTS && (corpse == null || Corpses.bones(corpse, this)) || age % 20 == 0 && replaced(server)) discard();
    }

    /** One body, and it lasts for as long as their things are in it. The upper half is the one they are under. */
    private void cover() {
        Vec3 at = null;
        float yaw = 0;
        if (corpse != null && upper()) {
            Vector3f along = frame(1).turn().transform(new Vector3f(0, 1, 0));
            along.y = 0;
            if (along.lengthSquared() > 0.01f) along.normalize();
            at = position().add(along.x * 0.5, 0, along.z * 0.5);
            yaw = (float) (Mth.atan2(along.z, along.x) * Mth.RAD_TO_DEG) - 90;
        }
        if (!Corpses.cover(corpse, this, at, yaw)) corpse = null;
        entityData.set(OPENS, corpse != null);
    }

    /** Only the last halves of someone are ever drawn, so any before them make way for what the Corpse mod shows. */
    private boolean replaced(ServerLevel server) {
        for (Entity e : server.getAllEntities()) if (e instanceof Remains r && r != this && !r.isRemoved() && r.age < age && r.upper() == upper() && r.owner() != null && r.owner().equals(owner())) return true;
        return false;
    }

    @Override
    public boolean isPickable() {
        return entityData.get(OPENS);
    }

    @Override
    public boolean skipAttackInteraction(Entity by) {
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!entityData.get(OPENS)) return InteractionResult.PASS;
        return level().isClientSide ? InteractionResult.SUCCESS : Corpses.open(corpse, this, player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.8, 1, 1.8);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        landed = 100;
        if (tag.hasUUID("Corpse")) corpse = tag.getUUID("Corpse");
        entityData.set(WORN, tag.getCompound("Worn"));
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        entityData.set(UPPER, tag.getBoolean("Upper"));
        if (tag.contains("Fell")) {
            var q = tag.getList("Fell", 5);
            entityData.set(FELL, new Quaternionf(q.getFloat(0), q.getFloat(1), q.getFloat(2), q.getFloat(3)));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        if (owner() != null) tag.putUUID("Owner", owner());
        if (corpse != null) tag.putUUID("Corpse", corpse);
        tag.put("Worn", worn());
        tag.putBoolean("Upper", upper());
        Quaternionf q = entityData.get(FELL);
        tag.put("Fell", newFloatList(q.x, q.y, q.z, q.w));
    }
}
