package com.halcyon.client;

import com.halcyon.client.blood.BloodSim;
import com.halcyon.entity.Cud;
import com.halcyon.entity.Gob;
import com.halcyon.entity.Paunch;
import com.halcyon.entity.Spit;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The drops that go with what the Paunch brings up. Only called where there is somebody to see it. */
public final class Spatter {
    private static final RandomSource RANDOM = RandomSource.create();

    private Spatter() {}

    private static boolean far(Vec3 at) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 48 * 48;
    }

    private static void spew(Vec3 at, Vec3 v, double spread, int count, float size, Spit kind) {
        BloodSim.spew(at, v, spread, count, size, kind == Spit.BLOOD);
    }

    /** What falls off one on its way. */
    public static void trail(Gob g) {
        if (far(g.position())) return;
        spew(g.position(), g.getDeltaMovement().scale(0.75), 0.03, 1 + Math.round(g.size() * 2), 0.022f + 0.02f * g.size(), g.kind());
    }

    public static void land(Vec3 at, Vec3 v, Spit kind, float size) {
        if (far(at)) return;
        spew(at.subtract(v.normalize().scale(0.12)), new Vec3(v.x * 0.22, 0.16 + 0.10 * size, v.z * 0.22), 0.10 + 0.07 * size, 4 + Math.round(size * 12), 0.030f + 0.03f * size, kind);
    }

    /** What runs out of it all the time, and out of the sacs that have been hit. */
    public static void paunch(Paunch p) {
        if (far(p.position()) || p.isNoAi() && !p.isAlive()) return;
        int t = p.clientStateAge;
        Vec3 mouth = p.mouthAt();
        if (p.isAlive() && RANDOM.nextInt(5) == 0) spew(mouth.add(p.toWorld(new Vec3(RANDOM.nextGaussian() * 0.35, -0.55, 0.15)).subtract(p.position())), Vec3.ZERO, 0.006, 1, 0.035f, Spit.BILE);
        if (p.isAlive() && p.state() == Paunch.State.SPEW && t >= Paunch.HEAVE && t < Paunch.HEAVE + p.lasts()) spew(mouth, p.jet().scale(0.85), 0.075, 7, 0.045f, p.bringing());
        if (p.isAlive() && p.state() == Paunch.State.RAIN && t >= Paunch.HEAVE && t < Paunch.HEAVE + 26) spew(mouth.add(0, 0.6, 0), new Vec3(0, 1.0, 0), 0.10, 8, 0.05f, p.bringing());
        for (int i = 0; i < Paunch.SACS.length; i++) {
            float left = p.left(i);
            if (left >= 0.999f || RANDOM.nextFloat() > (left <= 0 ? 0.10f : 0.12f + 0.55f * (1 - left))) continue;
            Vec3 out = p.sacAt(i).subtract(p.position()).multiply(1, 0, 1).normalize();
            spew(p.sacAt(i).add(out.scale(Paunch.SIZE[i] * (left <= 0 ? 0.1 : 0.7))).add(0, -Paunch.SIZE[i] * 0.55, 0), out.scale(left <= 0 ? 0.01 : 0.05 * RANDOM.nextFloat()), 0.02, left <= 0 ? 1 : 2, 0.03f, Spit.values()[i + 1]);
        }
    }

    /** The floor gives: a little at first, and then all of what was under it. */
    public static void root(com.halcyon.entity.Root r) {
        if (far(r.position())) return;
        int t = r.tickCount;
        Vec3 at = r.position().add(RANDOM.nextGaussian() * 0.3, 0.08, RANDOM.nextGaussian() * 0.3);
        if (t < com.halcyon.entity.Root.RISE - 2) spew(at, new Vec3(0, 0.10 + 0.006 * t, 0), 0.05, 2, 0.03f, t % 3 == 0 ? Spit.BLOOD : Spit.BILE);
        else if (t < com.halcyon.entity.Root.RISE + 3) spew(at, new Vec3(0, 0.42, 0), 0.16, 14, 0.05f, t % 2 == 0 ? Spit.BLOOD : Spit.BILE);
    }

    public static void cud(Cud c) {
        if (far(c.position()) || !c.isAlive()) return;
        boolean spits = c.state() == Cud.State.SPIT && c.clientStateAge >= 11 && c.clientStateAge < 17;
        if (!spits && RANDOM.nextInt(14) != 0) return;
        Vec3 ahead = Vec3.directionFromRotation(0, c.yBodyRot), lips = c.position().add(ahead.scale(0.72)).add(0, spits ? 0.62 : 0.42, 0);
        spew(lips, spits ? ahead.scale(0.30).add(0, 0.08, 0) : Vec3.ZERO, spits ? 0.04 : 0.005, spits ? 4 : 1, 0.022f, Spit.BILE);
    }

    static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static float ramp(float t, float a, float b) {
        return ease(Mth.clamp((t - a) / (b - a), 0, 1));
    }
}
