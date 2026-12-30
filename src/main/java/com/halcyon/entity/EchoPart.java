package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** More of the Echo to hit than its own box: its elbows and folded wings, or the wings when they are open. */
public class EchoPart extends PartEntity<Echo> {
    private final EntityDimensions size;
    private final boolean wings;
    final double up;

    public EchoPart(Echo parent, boolean wings, float width, float height, double up) {
        super(parent);
        this.wings = wings;
        this.up = up;
        size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive() && getParent().isSpread() == wings;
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
        return size == null ? EntityDimensions.scalable(1, 1) : size;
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
