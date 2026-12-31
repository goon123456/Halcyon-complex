package com.halcyon.entity;

import com.halcyon.hunt.Noise;
import com.halcyon.item.FlareItem;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A burning flare that has left the hand. It bounces, rolls and lies there until it has burnt out, under water too.
 * client/Lights.java lights the room by it. The Moth comes to the light, the Echo to the hiss.
 */
public class Flare extends Projectile {
    private static final EntityDataAccessor<Long> END = SynchedEntityData.defineId(Flare.class, EntityDataSerializers.LONG);
    /** How long the burnt stick lies there afterwards. */
    private static final int COLD = 400;
    /** How far its hiss is heard, by those who listen for such things. */
    private static final double HISS = 12;

    private boolean landed;
    private int lastKnock = -10;
    /** How it lies: 90 is flat. Only used to draw it. */
    public float tilt = 20, tiltO = 20, heading;

    public Flare(EntityType<? extends Flare> type, Level level) {
        super(type, level);
        heading = random.nextFloat() * 360;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(END, 0L);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("End", end());
        tag.putBoolean("Landed", landed);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setEnd(tag.contains("End") ? tag.getLong("End") : level().getGameTime() + FlareItem.burnTicks());
        landed = tag.getBoolean("Landed");
    }

    /** The game time at which it goes out. */
    public long end() {
        return entityData.get(END);
    }

    public void setEnd(long end) {
        entityData.set(END, end);
    }

    public boolean burning() {
        return level().getGameTime() < end();
    }

    /** The nearest burning flare on the loose that something at this place could see. */
    @Nullable
    public static Flare nearest(LivingEntity seer, double range) {
        Flare best = null;
        double near = range * range;
        for (Flare f : seer.level().getEntitiesOfClass(Flare.class, seer.getBoundingBox().inflate(range), Flare::burning)) {
            double d = f.distanceToSqr(seer);
            if (d < near && seer.hasLineOfSight(f)) {
                near = d;
                best = f;
            }
        }
        return best;
    }

    /** Whether this place is lit by one. */
    public static boolean lights(Level level, Vec3 at, double range) {
        return !level.getEntitiesOfClass(Flare.class, AABB.ofSize(at, range * 2, range * 2, range * 2), f -> f.burning() && f.position().distanceToSqr(at) < range * range).isEmpty();
    }

    @Override
    protected double getDefaultGravity() {
        return isInWater() ? 0.012 : 0.045;
    }

    @Override
    public void tick() {
        super.tick();
        if (isInLava() || !level().isClientSide && level().getGameTime() > end() + COLD) {
            if (!level().isClientSide) discard();
            return;
        }
        applyGravity();
        Vec3 v = getDeltaMovement();
        if (v.horizontalDistanceSqr() > 0.01) {
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(level(), this, position(), position().add(v), getBoundingBox().expandTowards(v).inflate(0.3), this::canHitEntity);
            if (hit != null) { // off a body, and down in front of it
                v = new Vec3(-v.x * 0.15, Math.min(v.y, 0.08), -v.z * 0.15);
                setDeltaMovement(v);
                knock(0.5f);
            }
        }
        move(MoverType.SELF, v);
        Vec3 after = getDeltaMovement();
        double x = after.x, y = after.y, z = after.z;
        double into = 0;
        if (horizontalCollision) {
            if (Math.abs(after.x) < 1e-7 && Math.abs(v.x) > 1e-3) { x = -v.x * 0.35; into = Math.abs(v.x); }
            if (Math.abs(after.z) < 1e-7 && Math.abs(v.z) > 1e-3) { z = -v.z * 0.35; into = Math.max(into, Math.abs(v.z)); }
        }
        if (verticalCollision) {
            into = Math.max(into, Math.abs(v.y));
            y = Math.abs(v.y) > 0.16 ? -v.y * 0.34 : 0;
        }
        if (into > 0.14) knock((float) Math.min(1, into * 1.4));
        double drag = isInWater() ? 0.86 : onGround() ? 0.74 : 0.985;
        setDeltaMovement(x * drag, isInWater() ? y * 0.9 : y, z * drag);

        if (level().isClientSide) turn(v);
        else if (burning()) {
            if ((tickCount + getId()) % 40 == 0) Noise.hiss((ServerLevel) level(), position(), HISS, null);
        } else if (level().getGameTime() == end()) playSound(ModSounds.FLARE_OUT.get(), 0.7f, 0.95f + random.nextFloat() * 0.1f);
    }

    private void turn(Vec3 v) {
        tiltO = tilt;
        double speed = v.horizontalDistance();
        if (speed > 0.04) heading = Mth.rotLerp(0.5f, heading, (float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG));
        if (!onGround()) tilt += isInWater() ? 3 : (float) Math.min(38, 6 + 45 * speed);
        else { // over onto its side, whichever way is nearer
            float flat = Math.round((tilt - 90) / 180) * 180 + 90;
            tilt += Mth.clamp(flat - tilt, -24, 24);
        }
    }

    private void knock(float force) {
        if (level().isClientSide || tickCount - lastKnock < 3) return;
        lastKnock = tickCount;
        playSound(ModSounds.FLARE_LAND.get(), 0.25f + 0.55f * force, 0.92f + random.nextFloat() * 0.16f);
        if (!landed) {
            landed = true;
            gameEvent(GameEvent.PROJECTILE_LAND, this);
        }
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && e instanceof LivingEntity;
    }

    /** Which way the burning end points. */
    public Vec3 way(float partial) {
        float t = Mth.lerp(partial, tiltO, tilt) * Mth.DEG_TO_RAD, h = heading * Mth.DEG_TO_RAD;
        return new Vec3(Mth.sin(t) * Mth.sin(h), Mth.cos(t), Mth.sin(t) * Mth.cos(h));
    }

    /** The burning end itself. */
    public Vec3 tip(float partial) {
        return getPosition(partial).add(0, 0.07, 0).add(way(partial).scale(0.21));
    }

    @Override
    public boolean isPickable() {
        return burning();
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    /** Taken up again with an empty hand. It has not stopped burning. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!burning() || !player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            player.setItemInHand(hand, FlareItem.burning(end()));
            player.getCooldowns().addCooldown(FlareItem.item(), 8);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(FlareItem.item());
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }
}
