package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** More of the Viper to hit than its own low box: the front of it when it stands up, its coils, and the length it drags behind. */
public class ViperPart extends PartEntity<Viper> {
    enum What { FRONT, COILS, LENGTH }

    final What what;
    private final EntityDimensions size;

    ViperPart(Viper parent, What what, float width, float height) {
        super(parent);
        this.what = what;
        size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive() && switch (what) {
            case FRONT -> getParent().isRaised();
            case COILS -> getParent().isSettled();
            case LENGTH -> !getParent().isSettled();
        };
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
