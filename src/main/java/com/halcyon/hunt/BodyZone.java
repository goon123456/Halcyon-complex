package com.halcyon.hunt;

import com.halcyon.entity.Inkhound;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Where on the hound a bullet lands. Points are in its own space: left, up, forward. */
public enum BodyZone {
    HEAD(1.0f, 0.17, new Vec3(0, 1.32, 0.86), new Vec3(0, 1.22, 1.25)),
    NECK(1.1f, 0.14, new Vec3(0, 1.10, 0.45), new Vec3(0, 1.28, 0.80)),
    CHEST(1.0f, 0.26, new Vec3(0, 0.95, 0.35), new Vec3(0, 0.95, -0.05)),
    BELLY(0.85f, 0.18, new Vec3(0, 0.96, -0.10), new Vec3(0, 0.98, -0.60)),
    FORE_L(0.6f, 0.11, new Vec3(0.18, 0.62, 0.28), new Vec3(0.18, 0.05, 0.42)),
    FORE_R(0.6f, 0.11, new Vec3(-0.18, 0.62, 0.28), new Vec3(-0.18, 0.05, 0.42)),
    SHIN_L(0.6f, 0.12, new Vec3(0.17, 0.62, -0.42), new Vec3(0.17, 0.05, -0.66)),
    SHIN_R(0.6f, 0.12, new Vec3(-0.17, 0.62, -0.42), new Vec3(-0.17, 0.05, -0.66));

    public final float damage;
    private final double radius;
    private final Vec3 a, b;

    BodyZone(float damage, double radius, Vec3 a, Vec3 b) {
        this.damage = damage;
        this.radius = radius;
        this.a = a;
        this.b = b;
    }

    /** 0 to 3 for a leg that can come off, otherwise -1. */
    public int limb() {
        return ordinal() - FORE_L.ordinal();
    }

    public Vec3 center(Inkhound hound) {
        return toWorld(hound, a.lerp(b, 0.4));
    }

    public static Vec3 toWorld(Inkhound hound, Vec3 v) {
        return hound.position().add(v.yRot(-hound.yBodyRot * Mth.DEG_TO_RAD));
    }

    public static BodyZone along(Inkhound hound, Vec3 from, Vec3 dir) {
        BodyZone best = CHEST;
        double score = Double.MAX_VALUE;
        for (BodyZone zone : values()) {
            if (zone.limb() >= 0 && hound.isSevered(zone.limb())) continue;
            for (int i = 0; i <= 6; i++) {
                Vec3 p = toWorld(hound, zone.a.lerp(zone.b, i / 6.0)).subtract(from);
                double s = p.subtract(dir.scale(p.dot(dir))).length() / zone.radius;
                if (s < score) {
                    score = s;
                    best = zone;
                }
            }
        }
        return best;
    }
}
