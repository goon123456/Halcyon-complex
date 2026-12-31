package com.halcyon.entity;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import java.util.EnumSet;

/** One of those that somebody bigger is made of, when it is not. */
public abstract class Stray extends Prowler {
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Stray.class, EntityDataSerializers.INT);
    protected int stateTicks;
    @Nullable protected UUID owner;
    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientStateAge = 1000, clientFlinchAge = 1000;

    protected Stray(EntityType<? extends Stray> type, Level level) {
        super(type, level);
        xpReward = 3;
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    public int stateIndex() {
        return entityData.get(STATE);
    }

    protected void enter(Enum<?> state) {
        if (stateIndex() == state.ordinal() && stateTicks < 2) return;
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    /** Whom it came off. */
    @Nullable
    protected Titan from() {
        return owner != null && level() instanceof ServerLevel server && server.getEntity(owner) instanceof Titan t && t.isAlive() ? t : null;
    }

    public void belongs(Titan to) {
        owner = to.getUUID();
    }

    protected abstract void mind();

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Goal() {
            { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }
            @Override public boolean canUse() { return true; }
            @Override public boolean requiresUpdateEveryTick() { return true; }
            @Override public void tick() {
                stateTicks++;
                mind();
            }
        });
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        clientStateAge++;
        clientFlinchAge++;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == Titan.EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Titan || source.getEntity() instanceof Stray) return false;
        return bitten(source, amount);
    }

    /** Hurt, whoever did it. */
    protected boolean bitten(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && isAlive()) level().broadcastEntityEvent(this, Titan.EVENT_FLINCH);
        return hit;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Owner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
        if (tag.contains("Pose", 3)) entityData.set(STATE, tag.getInt("Pose"));
    }

    @Override protected void doPush(Entity entity) {
        if (!(entity instanceof Titan) && !(entity instanceof TitanPart)) super.doPush(entity);
    }

    /** It lies there for a while. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (!level().isClientSide && deathTime > 20 * 40 && !isRemoved()) remove(RemovalReason.KILLED);
    }
}
