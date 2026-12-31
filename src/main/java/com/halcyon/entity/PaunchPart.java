package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** One of the four things that hang on the Paunch. */
public class PaunchPart extends PartEntity<Paunch> {
    private final int which;

    public PaunchPart(Paunch parent, int which) {
        super(parent);
        this.which = which;
        refreshDimensions();
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive() && !getParent().open(which);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().struck(which, source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float wide = (float) Paunch.SIZE[which] * 1.85f;
        return EntityDimensions.fixed(wide, wide);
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
