package com.halcyon.entity;

import com.halcyon.facility.Trials;
import java.util.function.IntFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * What stands about on the floor of the trials and is worked with bare hands: a body that was opened, the box that wants flesh, and the table with the
 * three spikes. It is not kept with the world: facility/Trials.java puts it there for as long as somebody is on the floor, and knows what it holds.
 */
public class Fixture extends Entity {
    public enum Kind {
        CADAVER(1.35f, 0.5f), TITHE(0.9f, 1.7f), SCALE(1.5f, 1.45f);

        final EntityDimensions size;

        Kind(float wide, float high) {
            size = EntityDimensions.fixed(wide, high);
        }
    }

    private static final IntFunction<Kind> KINDS = i -> Kind.values()[Math.floorMod(i, 3)];
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Fixture.class, EntityDataSerializers.INT);
    /** For the box how full it is, 0 to 1, for the table which of the three are on it, one bit each, and for a body how far somebody's arm is in it. */
    private static final EntityDataAccessor<Float> STATE = SynchedEntityData.defineId(Fixture.class, EntityDataSerializers.FLOAT);

    /** What is drawn, which follows. Only on the client. */
    public float shown, shownBefore;

    public Fixture(EntityType<? extends Fixture> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public Fixture is(Kind kind) {
        entityData.set(KIND, kind.ordinal());
        refreshDimensions();
        return this;
    }

    public Kind kind() {
        return KINDS.apply(entityData.get(KIND));
    }

    public float state() {
        return entityData.get(STATE);
    }

    public void state(float now) {
        if (now != state()) entityData.set(STATE, now);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(STATE, 0f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return kind().size;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        shownBefore = shown;
        shown += (state() - shown) * 0.15f;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || com.halcyon.facility.TrapKeyItem.turns(player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer who) Trials.touch(this, who);
        return InteractionResult.sidedSuccess(level().isClientSide); // and the arm goes with it
    }

    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
