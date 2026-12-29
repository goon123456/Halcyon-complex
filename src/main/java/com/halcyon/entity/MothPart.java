package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** The reach of the Moth's open wings, for hitting them. Folded, they are inside its own box. */
public class MothPart extends PartEntity<Moth> {
    private static final EntityDimensions SIZE = EntityDimensions.scalable(1.9f, 1.4f);
    /** How far above its feet the wings begin. */
    static final double UP = 0.65;

    public MothPart(Moth parent) {
        super(parent);
        refreshDimensions();
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive() && getParent().isSpread();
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
        return SIZE;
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
