package com.halcyon.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Where the two halves of someone are while they are being pulled or bitten apart. art/creatures/tear.py has the same curves,
 * and the creatures' hands and heads were posed to those. Times are in ticks from the start of the kill.
 * Each half turns around the waist: unturned, the upper one stands on it and the lower one hangs from it, facing +Z.
 */
public enum Tearing {
    /** Pulls: across its chest, a long strain, and then very fast. */
    PULL(76, 14, 34, 62, new Vec3(0, 1.62, 0.66), 0.46f, false),
    /** Bites: across its mouth, twice, and shakes. */
    BITE(70, 12, 40, 46, new Vec3(0, 2.02, 0.84), 0.10f, true);

    /** The waist of someone held up in front of it, in its own space: left, up, forward. */
    public static final Vec3 HOLD = new Vec3(0, 1.42, 0.74);
    /** From the soles to the waist. */
    public static final double LEGS = 0.9375;

    public final int length, turn, tear, drop;
    private final Vec3 where;
    private final float gap;
    private final boolean bite;

    Tearing(int length, int turn, int tear, int drop, Vec3 where, float gap, boolean bite) {
        this.length = length;
        this.turn = turn;
        this.tear = tear;
        this.drop = drop;
        this.where = where;
        this.gap = gap;
        this.bite = bite;
    }

    /** A place and a direction to be facing. */
    public record Frame(Vec3 at, Quaternionf turn) {
        /** From the creature's space to the world. */
        public Frame in(Vec3 feet, float bodyYaw) {
            Quaternionf q = new Quaternionf().rotationY(-bodyYaw * Mth.DEG_TO_RAD);
            return new Frame(feet.add(at.yRot(-bodyYaw * Mth.DEG_TO_RAD)), q.mul(turn));
        }

        public Vec3 out(double x, double y, double z) {
            var v = turn.transform(new org.joml.Vector3f((float) x, (float) y, (float) z));
            return at.add(v.x, v.y, v.z);
        }

        public Frame lerp(Frame to, float t) {
            return new Frame(at.lerp(to.at, t), new Quaternionf(turn).slerp(to.turn, t));
        }
    }

    public static float ramp(float t, float a, float b) {
        t = Mth.clamp((t - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public Frame half(boolean upper, float t) {
        float k = ramp(t, 0, turn), strain = ramp(t, turn + 2, tear), far = 0.035f * strain + gap * ramp(t, tear, tear + 5), sag = ramp(t, tear, tear + 7);
        float shake = bite ? 26 * Mth.sin((t - tear + 14) * 0.85f) * ramp(t, tear - 14, tear - 11) * (1 - ramp(t, drop, drop + 3)) : 0;
        Quaternionf q = new Quaternionf().rotationY(shake * Mth.DEG_TO_RAD);
        double pivot = bite ? 0.42 : 0;
        Vec3 at = HOLD.lerp(where, k).add(new Vec3(upper ? far : -far, -0.05 * sag, pivot).yRot(shake * Mth.DEG_TO_RAD)).add(0, 0, -pivot);
        q.rotateZ((-90 * k + (upper ? -24 : 30) * sag) * Mth.DEG_TO_RAD).rotateY(Mth.PI);
        return new Frame(at, q);
    }
}
