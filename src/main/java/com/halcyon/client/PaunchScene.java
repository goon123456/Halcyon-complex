package com.halcyon.client;

import com.halcyon.entity.Paunch;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One of the swellings opens, and it is an eye. In the end somebody tears the belly of it, and everything it ever ate comes out over them. */
final class PaunchScene extends BossScene {
    private static final int OUT = Showing.RIPS[2];

    // ------------------------------------------------------------------ for its renderer

    /** How far apart the lids are, or -1 if that is not up to the scene. */
    static float lids(Paunch p, float partial) {
        if (!(ShowingView.with(p) instanceof PaunchScene) || kind() != Kind.PAUNCH_WAKES) return -1;
        float t = ShowingView.time(partial);
        return 0.24f * ramp(t, Showing.OPENS - 5, Showing.OPENS) + 0.76f * ramp(t, Showing.OPENS + 4, Showing.OPENS + 11) - 0.5f * hit(t, Showing.FINDS - 6, 4);
    }

    /** What it looks at. */
    @Nullable
    static Vec3 seen(Paunch p, float partial) {
        if (!(ShowingView.with(p) instanceof PaunchScene) || kind() != Kind.PAUNCH_WAKES) return null;
        float t = ShowingView.time(partial);
        if (t < Showing.FINDS) return world(v(t < Showing.OPENS + 9 ? -7 : 6, t < Showing.OPENS + 9 ? 1 : 6, 7)); // where are they
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** A strand that goes to the wall in front would hang before every picture. */
    static boolean hides(Paunch p, Vector3f to) {
        if (!(ShowingView.with(p) instanceof PaunchScene) || ShowingView.age() < Showing.DARK) return false;
        Vector3f at = local(p.position().add(to.x, to.y, to.z));
        return at.z > 1 && Math.abs(at.x) < at.z * 1.3f;
    }

    static float rip(float partial) { return open(ShowingView.time(partial)); }

    // ------------------------------------------------------------------ the belly

    private static float open(float t) { return heave(Showing.RIPS, t); }

    private static Vector3f belly() {
        return ShowingView.boss() instanceof Paunch p ? PaunchRenderer.place(p, "b0", 0, 1.42f, 2.62f) : v(0, 1.42, 2.62);
    }

    @Override
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {
        if (kind() != Kind.PAUNCH_ENDS || t < Showing.DIGS - 1) return;
        float open = open(t), in = ramp(t, Showing.DIGS - 1, Showing.DIGS + 2), after = t - OUT;
        Vector3f at = belly();
        int light = ShowingView.light(0, 1.5, at.z + 0.6);
        Quaternionf straight = new Quaternionf();
        hole(new Vector3f(at).add(0, 0, 0.02f + 0.05f * open), straight, (0.4f + 1.9f * open) * in, (0.8f + 0.9f * open) * in, stack, buffers, light);
        for (int way = -1; way <= 1; way += 2) for (int i = -1; i <= 1; i++) // what is folded back
            hole(new Vector3f(at).add(way * (0.12f + (0.74f - 0.16f * i * i) * open), 0.44f * i, 0.03f + 0.07f * open), new Quaternionf().rotationY(way * 1.15f * open), 0.42f * in, 0.72f * in, stack, buffers, light);
        if (after < -10) return;
        Vec3 f = Showing.feet(kind(), t);
        for (int i = 0; i < 9; i++) { // yards of it
            float begins = i < 2 ? -10 + 4 * i : (i - 2) * 1.6f, k = ramp(after, begins, begins + 13), x = 0.17f * ((i * 5 % 9) - 4), side = 0.32f * ((i * 7 % 9) - 4);
            if (k <= 0) continue;
            float down = k * k, far = 0.7f + 1.5f * ((i * 4 % 9) / 8f), slide = ramp(after, begins + 10, begins + 60) * 0.35f, floor = 0.07f + 0.05f * (i % 3);
            List<Vector3f> line = new ArrayList<>();
            line.add(new Vector3f(at).add(x * 0.5f, 0.24f * ((i % 3) - 1), -0.25f));
            line.add(new Vector3f(at).add(x * 0.8f, 0.14f * ((i % 3) - 1) - 0.12f * down, 0.10f + 0.20f * k));
            line.add(v(x + side * 0.35f * k, Mth.lerp(down, at.y - 0.15f, 0.42f), at.z + 0.22f + 0.36f * k));
            line.add(v(side * k, Mth.lerp(down, at.y - 0.3f, floor), at.z + 0.25f + (0.55f + slide) * k));
            line.add(v(side + 0.35f * k * Mth.sin(i * 2.1f), Mth.lerp(down, at.y - 0.4f, floor), at.z + 0.25f + (far + slide) * k));
            line.add(v(side - 0.32f * k * Mth.cos(i * 1.3f), Mth.lerp(down, at.y - 0.45f, floor + 0.04f), at.z + 0.2f + (far + slide + 0.3f * Mth.sin(i * 1.7f)) * k));
            line.add(v(side + 0.5f * k * Mth.cos(i * 2.9f), Mth.lerp(down, at.y - 0.5f, floor), at.z + 0.2f + (far * 0.75f + slide) * k));
            float thick = 0.075f + 0.035f * (i % 3);
            cord(line, thick, thick * 0.8f, 0.26f, new int[] {0xFFD8857A, 0xFFB8605A, 0xFFCFA08A}[i % 3], stack, buffers, light);
        }
    }

    @Override
    void gobs(int t) {
        if (kind() != Kind.PAUNCH_ENDS) return;
        Vec3 out = world(v(0, 0, 1)).subtract(ShowingView.now().base());
        for (int i = 0; i < 2; i++) if (t == Showing.RIPS[i]) for (int n = 0; n < 2 + i; n++) Gobbets.spit(world(belly()), out.scale(0.08).add((n - 1) * 0.05, 0.05, 0), n * 5 + i);
        if (t >= OUT && t < OUT + 30) for (int n = 0; n < 2; n++) Gobbets.spit(world(belly().add(0.4f * Mth.sin(t * 2.3f + n), 0.3f * Mth.cos(t * 1.7f + n), 0.1f)), out.scale(0.09 + 0.10 * ((t * 7 + n * 3) % 10) / 10.0).add(0.12 * Mth.sin(t * 1.9f + n * 2), 0.05 + 0.02 * (t % 5), 0.12 * Mth.cos(t * 2.7f + n)), t * 3 + n * 11);
    }

    // ------------------------------------------------------------------ whoever does it

    @Override
    float knees(float t) {
        return kind() != Kind.PAUNCH_ENDS ? 0 : ramp(t, OUT + 4, OUT + 13) * (1 - ramp(t, 104, 116));
    }

    @Override
    float lean(float t) {
        return 0.8f * ramp(t, Showing.DIGS - 6, Showing.DIGS) * (1 - 0.6f * open(t)) * (1 - ramp(t, OUT - 1, OUT + 4)) + 0.7f * ramp(t, OUT + 12, OUT + 20) * (1 - ramp(t, 104, 114));
    }

    @Override float apart() { return 0.52f; }

    @Override
    Vector3f hand(float t, int way) {
        Vector3f rest = rest(t, way);
        if (kind() != Kind.PAUNCH_ENDS) return rest;
        Vec3 f = Showing.feet(kind(), t);
        float open = open(t), shake = 0.014f * Mth.sin(t * 2.1f + way) * ramp(t, Showing.DIGS, Showing.DIGS + 4);
        Vector3f at = belly(), hand = new Vector3f(rest).lerp(v(f.x + 0.2 * way, 1.5, f.z - 0.4), ramp(t, 9, Showing.DIGS - 5));
        hand.lerp(new Vector3f(at).add((0.08f + 0.46f * open) * way + shake, shake, 0.02f + 0.12f * open), ramp(t, Showing.DIGS - 4, Showing.DIGS));
        hand.lerp(v(f.x + 0.16 * way, 1.62 - 0.6 * knees(t), f.z - 0.42), ramp(t, OUT, OUT + 3)); // before their face
        hand.lerp(v(f.x + 0.34 * way, 0.12, f.z - 0.62), ramp(t, OUT + 14, OUT + 20)); // and then on the floor
        return hand.lerp(rest, ramp(t, 102, 112));
    }

    @Override
    Vector3f look(float t) {
        if (kind() != Kind.PAUNCH_ENDS) return super.look(t);
        return v(0, 4.2, 1.6).lerp(belly(), ramp(t, 10, Showing.DIGS - 3)).lerp(v(0, 0.3, 3.4), ramp(t, OUT + 12, OUT + 22)).lerp(v(0, 2.2, 1.5), ramp(t, 100, 114));
    }

    // ------------------------------------------------------------------ the pictures

    @Override
    Vector3f[] shot(float t) {
        if (kind() == Kind.PAUNCH_WAKES) {
            Vector3f eye = ShowingView.boss() instanceof Paunch p ? PaunchRenderer.place(p, "crown", 0, PaunchRenderer.HIGH, 1.2f) : v(0, 4.4, 1.3);
            if (t < Showing.HEAVES_UP) return new Vector3f[] {mix(v(-1.1, eye.y - 0.7, eye.z + 3.3), v(-0.25, eye.y - 0.15, eye.z + 1.65), t, 6, Showing.FINDS), eye};
            return new Vector3f[] {mix(v(1.6, 1.3, 8.6), v(0.9, 1.2, 7.0), t, Showing.HEAVES_UP, kind().gone()), v(0, 3.1, 1.0)};
        }
        int falls = kind().falls;
        if (t < Showing.RIPS[1] + 3) return new Vector3f[] {mix(v(-2.6, 2.0, 5.2), v(-2.1, 1.8, 4.8), t, 6, Showing.RIPS[1]), v(0, 1.45, 2.8)};
        if (t < falls + 3) return new Vector3f[] {mix(v(2.4, 1.4, 5.4), v(2.8, 1.4, 5.9), t, Showing.RIPS[1], falls), v(0, 1.35, 3.0)};
        return new Vector3f[] {mix(v(3.9, 1.6, 7.0), v(4.6, 2.0, 8.4), t, falls, kind().length), v(0, 1.2, 3.4).lerp(v(0, 1.9, 1.6), ramp(t, falls + 30, falls + 60))};
    }

    @Override
    float nod(float t) {
        if (kind() == Kind.PAUNCH_WAKES) return 2.6f * hit(t, Showing.HEAVES_UP + 24, 30) * Mth.sin(t * 2.3f);
        float n = 1.2f * ramp(t, Showing.DIGS, Showing.DIGS + 4) * (1 - ramp(t, OUT, OUT + 3)) * Mth.sin(t * 1.9f) + 6 * hit(t, OUT, 14) * Mth.sin(t * 1.3f);
        for (int r : Showing.RIPS) n -= 3 * hit(t, r - 2, 6);
        return n;
    }

    @Override
    float roll(float t) {
        return kind() != Kind.PAUNCH_ENDS ? 0 : 1.4f * ramp(t, Showing.DIGS, Showing.DIGS + 4) * (1 - ramp(t, OUT, OUT + 3)) * Mth.sin(t * 1.4f) + 6 * hit(t, OUT, 16) * Mth.sin(t * 0.9f);
    }
}
