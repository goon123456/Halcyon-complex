package com.halcyon.entity;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A Titan on its feet. It is far too big for the doors, so all it needs is to turn, to go, and to know who is within reach of its arms. */
public abstract class Walker extends Titan {
    private int round, side = 1;
    private Vec3 stuckAt = Vec3.ZERO;

    protected Walker(EntityType<? extends Walker> type, Level level, int parts) {
        super(type, level, parts);
    }

    /** Left, up and forward of where it stands. */
    public Vec3 local(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    /** A box round a place given like that. */
    protected AABB box(double x, double y, double z, double wide, double high) {
        Vec3 at = local(x, y, z);
        return new AABB(at.x - wide / 2, at.y - high / 2, at.z - wide / 2, at.x + wide / 2, at.y + high / 2, at.z + wide / 2);
    }

    /** Whoever it goes for: the nearest it can see, or the one it had already. */
    @Nullable
    protected ServerPlayer quarry(double range) {
        ServerPlayer now = getTarget() instanceof ServerPlayer p && prey(p) && p.level() == level() && p.distanceTo(this) < range ? p : null;
        if (now != null && tickCount % 20 != 0) return now;
        ServerPlayer best = null;
        for (ServerPlayer p : about(range, true)) if (loose(p) && (best == null || p.distanceToSqr(this) * (p == now ? 0.6 : 1) < best.distanceToSqr(this) * (best == now ? 0.6 : 1))) best = p;
        if (best == null) best = now;
        setTarget(best);
        return best;
    }

    protected static float yaw(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
    }

    /** How far it still has to turn. */
    protected float face(Vec3 to, float most) {
        Vec3 d = to.subtract(position());
        if (d.horizontalDistanceSqr() < 0.01) return 0;
        setYRot(Mth.approachDegrees(getYRot(), yaw(d), most));
        yBodyRot = yHeadRot = getYRot();
        return Mth.degreesDifferenceAbs(getYRot(), yaw(d));
    }

    /** One tick of the way there, in blocks a second. It walks where it faces, and round what is in the way. */
    protected void go(Vec3 to, double speed, float turn) {
        Vec3 d = to.subtract(position()).multiply(1, 0, 1);
        if (tickCount % 12 == 0) {
            if (position().distanceTo(stuckAt) < speed * 0.6 * 0.35 && round == 0) {
                round = 24;
                side = -side;
            }
            stuckAt = position();
        }
        if (round > 0) {
            round--;
            d = d.yRot(side * 1.15f);
        }
        float left = face(position().add(d), turn);
        double k = speed / 20 * Mth.clamp(1.4 - left / 50, 0.15, 1);
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(k);
        setDeltaMovement(ahead.x, getDeltaMovement().y, ahead.z);
    }

    protected void halt() {
        setDeltaMovement(getDeltaMovement().multiply(0.4, 1, 0.4));
    }

    /** Friction is only for things that are pushed. */
    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide && isEffectiveAi() && !isNoGravity()) {
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x * 0.5, onGround() ? -0.08 : (v.y - 0.08) * 0.98, v.z * 0.5);
            calculateEntityAnimation(false);
        } else super.travel(input);
    }

    /** Hits everybody who is in reach of that place, away from it. */
    protected List<ServerPlayer> beat(Vec3 at, double reach, float damage, double push, double up) {
        List<ServerPlayer> hit = new ArrayList<>();
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (!prey(p) || p == held || p.getBoundingBox().distanceToSqr(at) > reach * reach || !clear(position().add(0, 1.4, 0), p.getEyePosition())) continue;
            p.invulnerableTime = 0;
            if (!p.hurt(damageSources().mobAttack(this), damage)) continue;
            fling(p, p.position().subtract(position()).multiply(1, 0, 1).normalize().scale(push).add(0, up, 0));
            hit.add(p);
        }
        return hit;
    }

    /** Somebody near enough to be taken hold of, in front of it. */
    @Nullable
    protected ServerPlayer catching(Vec3 at, double reach) {
        for (ServerPlayer p : ((ServerLevel) level()).players()) if (prey(p) && loose(p) && p.getBoundingBox().distanceToSqr(at) < reach * reach && clear(position().add(0, 1.4, 0), p.getEyePosition())) return p;
        return null;
    }

    /** Keeps whoever it holds at that place. */
    protected void carry(Vec3 at) {
        if (held == null) return;
        Vec3 d = at.subtract(held.position());
        held.fallDistance = 0;
        held.teleportTo(((ServerLevel) level()), held.getX() + d.x * 0.5, held.getY() + d.y * 0.5, held.getZ() + d.z * 0.5, java.util.Set.of(), held.getYRot(), held.getXRot());
    }

    /** What is hit first along that line, of balls given as x, y, z, radius: which one, or -1. */
    protected static int first(Vec3 from, Vec3 dir, List<Vec3> at, double r) {
        int best = -1;
        double least = 1e9;
        for (int i = 0; i < at.size(); i++) {
            if (at.get(i) == null) continue;
            Vec3 o = at.get(i).subtract(from);
            double t = o.dot(dir), off = o.lengthSqr() - t * t;
            if (t < 0 || off > r * r || t - Math.sqrt(r * r - off) >= least) continue;
            least = t - Math.sqrt(r * r - off);
            best = i;
        }
        return best;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        yBodyRot = yHeadRot = getYRot();
    }

    @Override public boolean isInWall() { return false; }
    @Override protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() { return MovementEmission.NONE; }

    /** Somebody near it, for a test that has no other way to be sure. */
    @Nullable
    protected static LivingEntity living(@Nullable net.minecraft.world.entity.Entity e) {
        return e instanceof LivingEntity l && l.isAlive() ? l : null;
    }
}
