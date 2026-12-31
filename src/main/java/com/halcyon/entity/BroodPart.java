package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** What the Brood Mother drags behind her. Most of the shots that count are the ones that hit this. */
public class BroodPart extends PartEntity<BroodMother> {
    private static final EntityDimensions FULL = EntityDimensions.scalable(1.55f, 1.35f), BURST = EntityDimensions.scalable(0.9f, 1.1f);
    private boolean full = true;

    public BroodPart(BroodMother parent) {
        super(parent);
        refreshDimensions();
    }

    void full(boolean now) {
        if (now == full) return;
        full = now;
        refreshDimensions();
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurt(source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return full ? FULL : BURST;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
