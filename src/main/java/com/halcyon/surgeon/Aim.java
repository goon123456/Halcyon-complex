package com.halcyon.surgeon;

import com.halcyon.entity.Bound;
import com.halcyon.limb.Body;
import com.halcyon.limb.Limb;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Whom somebody has in front of them, which arm or leg they look at, and where that is. */
public record Aim(Player who, Limb limb, Vec3 at) {
    private static final double REACH = 3.6, WIDE = 0.55;

    /** missing: only where there is nothing, or only where there is something. Null if nobody has such a place. */
    @Nullable
    public static Aim at(Player by, boolean missing) {
        Player who = whom(by);
        if (who == null) return null;
        Body body = Body.of(who);
        Aim best = null;
        double least = Double.MAX_VALUE;
        for (Limb l : Limb.values()) {
            if (body.gone(l) != missing) continue;
            Vec3 a = joint(who, l), b = end(who, l);
            for (int i = 0; i <= 6; i++) {
                Vec3 p = a.lerp(b, i / 6.0);
                double d = off(by, p);
                if (d >= least) continue;
                least = d;
                best = new Aim(who, l, p);
            }
        }
        return best;
    }

    /** The nearest one that they look at, whichever part of them. */
    @Nullable
    public static Player whom(Player by) {
        Player best = null;
        double least = WIDE;
        for (Player p : by.level().players()) {
            if (p == by || !p.isAlive() || p.isSpectator() || p.distanceToSqr(by) > 36) continue;
            double d = Double.MAX_VALUE;
            for (int i = 0; i <= 8; i++) d = Math.min(d, off(by, place(p, 0, 0.1 + 1.6 * i / 8 * (p.getScale()))));
            if (d < least && by.hasLineOfSight(p)) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    /** How far from the middle of what they see, in blocks. Far too much for what is out of reach. */
    private static double off(Player by, Vec3 p) {
        Vec3 to = p.subtract(by.getEyePosition()), look = by.getViewVector(1);
        double along = to.dot(look);
        return along < 0 || to.length() > REACH ? 99 : to.subtract(look.scale(along)).length();
    }

    /** Where it begins. */
    public static Vec3 joint(Player p, Limb l) {
        double s = (l.right() ? -1 : 1) * p.getScale();
        return l.leg() ? place(p, 0.13 * s, 0.68 * p.getScale()) : place(p, 0.34 * s, 1.36 * p.getScale());
    }

    private static Vec3 end(Player p, Limb l) {
        double s = (l.right() ? -1 : 1) * p.getScale();
        return l.leg() ? place(p, 0.13 * s, 0.08 * p.getScale()) : place(p, 0.38 * s, 0.76 * p.getScale());
    }

    /** So far to their left, and so far up from their feet, if they stood. */
    private static Vec3 place(Player p, double left, double up) {
        Bound b = Bound.of(p);
        if (b != null && b.lying()) return b.out(left, 0.2, 0.72 - up);
        float yaw = -p.yBodyRot * Mth.DEG_TO_RAD;
        if (p.getPose() == Pose.SWIMMING || p.getPose() == Pose.SLEEPING) return p.position().add(new Vec3(left, 0.2, up - 0.9).yRot(yaw));
        if (p.isCrouching()) up *= 0.85;
        return p.position().add(new Vec3(left, up, 0).yRot(yaw));
    }
}
