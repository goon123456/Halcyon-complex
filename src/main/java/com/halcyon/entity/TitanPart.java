package com.halcyon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** Some of a Titan. It is wherever that puts it, and as big as it is told. */
public class TitanPart extends PartEntity<Titan> {
    public final int which;
    private boolean there;

    public TitanPart(Titan parent, int which) {
        super(parent);
        this.which = which;
        refreshDimensions();
    }

    /** Null if it is not there now. */
    void put(@javax.annotation.Nullable AABB box) {
        there = box != null;
        Vec3 old = position();
        if (there) {
            setPosRaw(box.getCenter().x, box.minY, box.getCenter().z);
            setBoundingBox(box);
        } else {
            setPosRaw(getParent().getX(), getParent().getY(), getParent().getZ());
            setBoundingBox(new AABB(position(), position()));
        }
        xo = xOld = old.x;
        yo = yOld = old.y;
        zo = zOld = old.z;
    }

    @Override public boolean isPickable() { return there && getParent().isAlive(); }
    @Override public boolean hurt(DamageSource source, float amount) { return !isInvulnerableTo(source) && getParent().struck(which, source, amount); }
    /** What is behind it is what was meant: nobody is to be kept from a wheel by an arm that is in the way. */
    @Override
    public net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) return net.minecraft.world.InteractionResult.PASS;
        net.minecraft.world.phys.HitResult hit = player.pick(player.blockInteractionRange() + 0.5, 1, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return net.minecraft.world.InteractionResult.PASS;
        var state = level().getBlockState(block.getBlockPos());
        if (!(state.getBlock() instanceof com.halcyon.deco.Mains.Sluice || state.getBlock() instanceof com.halcyon.deco.Mains.Wheel)) return net.minecraft.world.InteractionResult.PASS;
        return state.useWithoutItem(level(), player, block);
    }

    @Override public boolean is(Entity entity) { return this == entity || getParent() == entity; }
    @Override public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.fixed(0.8f, 0.8f); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
