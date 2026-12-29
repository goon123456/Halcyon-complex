package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** One more piece of something long, to be hit. */
public class SwallowerPart extends PartEntity<Serpent> {
    private final EntityDimensions size;
    boolean out = true;

    SwallowerPart(Serpent parent, float width, float height) {
        super(parent);
        size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    /** middle: of the piece, not its lowest point. */
    void put(Vec3 middle) {
        Vec3 old = position();
        setPos(middle.x, middle.y - size.height() / 2, middle.z);
        xo = xOld = old.x;
        yo = yOld = old.y;
        zo = zOld = old.z;
    }

    @Override
    public boolean isPickable() {
        return out && getParent().isAlive();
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
