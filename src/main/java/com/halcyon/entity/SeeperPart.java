package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/** The whole width of the Seeper, for hitting it. Its own box is narrow so that it can pour through gaps. */
public class SeeperPart extends PartEntity<Seeper> {
    private static final EntityDimensions STANDING = EntityDimensions.scalable(1.5f, 1.6f), FLAT = EntityDimensions.scalable(1.8f, 0.3f);
    private boolean flat;

    public SeeperPart(Seeper parent) {
        super(parent);
        refreshDimensions();
    }

    void flat(boolean now) {
        if (now == flat) return;
        flat = now;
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
        return flat ? FLAT : STANDING;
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
