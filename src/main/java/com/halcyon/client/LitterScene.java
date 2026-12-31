package com.halcyon.client;

import com.halcyon.entity.Litter;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** He whistles in his sleep, and they get up. In the end the jaws of the big one are pulled apart, and then what is behind them is pulled out. */
final class LitterScene extends BossScene {
    private static final int SNAP = Showing.PRIES[2];
    /** The bosses whose jaw is broken. */
    static final java.util.Set<Integer> BROKEN = new java.util.HashSet<>();

    private static Vector3f place(String bone, float x, float y, float z, Vector3f or) {
        return ShowingView.boss() instanceof Litter l && l.clientAnimation instanceof Mover m ? m.place(bone, x, y, z) : or;
    }

    private static Vector3f mouth() {
        return ShowingView.boss() instanceof Litter l && l.clientAnimation instanceof Mover m ? LitterRenderer.teeth(m.pose, 0) : v(0, 1.5, 2.1);
    }

    /** How far apart they are, in degrees. */
    private static float gape(float t) {
        float n = 12 * ramp(t, Showing.JAWS - 8, Showing.JAWS) + 40 * heave(new int[] {Showing.PRIES[0], Showing.PRIES[1]}, t) * (t < Showing.PRIES[1] + 1 ? 1 : 0.9f);
        return Mth.lerp(ramp(t, SNAP - 3, SNAP), n + (t < SNAP ? 2 * Mth.sin(t * 2.7f) * ramp(t, Showing.JAWS, Showing.JAWS + 4) : 0), 98);
    }

    // ------------------------------------------------------------------ for its renderer

    /** Before the pose is solved. */
    static void before(Litter e, HoundPose pose, float partial) {
        if (BROKEN.contains(e.getId()) && !(ShowingView.with(e) instanceof LitterScene)) pose.turn("jaw0", 74, 0, 24);
        if (!(ShowingView.with(e) instanceof LitterScene)) return;
        float t = ShowingView.time(partial);
        if (kind() == Kind.LITTER_WAKES) {
            float k = ramp(t, 11, 17) * (1 - ramp(t, Showing.UP, Showing.UP + 10));
            pose.turn("man_head", -26 * k, 12 * k, -10 * k);
            pose.turn("man_chest", -8 * k, 0, 0);
            for (int i = 0; i < 5; i++) { // one after the other they have heard it
                float h = ramp(t, 16 + 2 * i, 20 + 2 * i) * (1 - ramp(t, Showing.UP, Showing.UP + 10));
                pose.turn("head" + i, -16 * h, 12 * h * (i % 2 * 2 - 1), 10 * h * Mth.sin(i * 2 + 1));
                pose.turn("jaw" + i, 14 * h, 0, 0);
            }
            return;
        }
        float broken = ramp(t, SNAP - 1, SNAP + 2);
        pose.turn("jaw0", gape(t) - 24 * ramp(t, SNAP + 2, SNAP + 12), 10 * broken, 24 * broken);
        pose.turn("chest", 12 * ramp(t, 7, Showing.JAWS - 3), 0, 0);
        for (int i = 1; i < 4; i++) { // the others would like to help
            float k = ramp(t, 8, 20) * (1 - ramp(t, SNAP, SNAP + 20));
            pose.turn("head" + i, 10 * k * Mth.sin(t * 0.55f + i), 18 * k * Mth.sin(t * 0.4f + 2 * i), 0);
            pose.turn("jaw" + i, 30 * k * Math.max(0, Mth.sin(t * 0.9f + 2 * i)), 0, 0);
        }
    }

    /** After it. */
    static void after(Litter e, HoundPose pose, float partial) {
        if (!(ShowingView.with(e) instanceof LitterScene) || kind() != Kind.LITTER_ENDS) return;
        float t = ShowingView.time(partial), k = ramp(t, 7, Showing.JAWS - 3) * (1 - ramp(t, kind().falls, kind().falls + 8)), fights = ramp(t, Showing.JAWS, Showing.JAWS + 5) * (1 - ramp(t, SNAP, SNAP + 5));
        Vector3f to = v(0.05 * fights * Mth.sin(t * 1.3f), 1.45 + 0.04 * fights * Mth.sin(t * 1.9f) - 0.06 * ramp(t, SNAP, SNAP + 8), 2.10 + 0.12 * grip(Showing.ROPE, t));
        LitterRenderer.hold(pose, 0, to, -20 + 5 * fights * Mth.sin(t * 1.6f) - 4 * ramp(t, SNAP, SNAP + 6), 6 * fights * Mth.sin(t * 0.9f), 8 * fights * Mth.sin(t * 1.2f), k);
    }

    // ------------------------------------------------------------------ whoever does it

    @Override float apart() { return 0.66f; }

    @Override
    float lean(float t) {
        return 0.5f * ramp(t, Showing.JAWS - 6, Showing.JAWS) * (1 - ramp(t, SNAP - 4, SNAP)) + 0.9f * ramp(t, Showing.THROAT - 6, Showing.THROAT) * (1 - ramp(t, Showing.ROPE[0] - 5, Showing.ROPE[0]))
                + 0.4f * ramp(t, Showing.ROPE[0], Showing.ROPE[0] + 3) * (1 - grip(Showing.ROPE, t)) * (1 - ramp(t, kind().falls - 2, kind().falls + 4));
    }

    @Override
    Vector3f hand(float t, int way) {
        Vector3f rest = rest(t, way), mouth = mouth();
        if (kind() != Kind.LITTER_ENDS) return rest;
        Vec3 f = Showing.feet(kind(), t);
        Vector3f upper = new Vector3f(mouth).add(0.17f, 0.02f, 0), lower = place("jaw0", 0, 2.84f, 2.32f, new Vector3f(mouth).add(0, -0.1f, 0)).add(-0.13f, -0.02f, 0);
        Vector3f hand = new Vector3f(rest).lerp(v(f.x + 0.2 * way, 1.55, f.z - 0.4), ramp(t, 9, Showing.JAWS - 5)).lerp(way > 0 ? upper : lower, ramp(t, Showing.JAWS - 5, Showing.JAWS));
        Vector3f in = new Vector3f(mouth).add(0.02f, -0.06f, way > 0 ? -0.26f : 0.02f); // one goes in, and the other keeps it open
        hand.lerp(in, ramp(t, SNAP + 3, Showing.THROAT));
        Vector3f near = new Vector3f(mouth).add(0.05f * way, -0.10f, way > 0 ? 0.02f : 0.16f), chest = v(f.x + 0.10 * way, 1.18 + 0.04 * way, f.z - (way > 0 ? 0.34 : 0.46));
        if (t > Showing.THROAT) hand.lerp(near.lerp(chest, grip(Showing.ROPE, t)), ramp(t, Showing.THROAT, Showing.ROPE[0] - 4));
        return hand.lerp(rest, ramp(t, kind().falls + 2, kind().falls + 9));
    }

    @Override
    Vector3f look(float t) {
        if (kind() != Kind.LITTER_ENDS) return super.look(t);
        return v(0, 2.7, 1.2).lerp(mouth().add(0, -0.04f, -0.1f), ramp(t, 9, Showing.JAWS - 4)).lerp(v(0, 1.0, 1.2), ramp(t, kind().falls + 1, kind().falls + 14));
    }

    // ------------------------------------------------------------------ the pictures

    @Override
    Vector3f[] shot(float t) {
        if (kind() == Kind.LITTER_WAKES) {
            Vector3f big = v(0.2, 0.9, 2.0);
            if (ShowingView.boss() instanceof Litter l && l.clientAnimation instanceof Mover m) big = new Vector3f(m.pose.globalPosition[m.mesh.bone.get("head0")]);
            if (t < Showing.UP - 2) return new Vector3f[] {mix(v(big.x * 0.5 - 1.5, 1.2, big.z + 2.4), v(big.x * 0.6 - 0.7, 0.8, big.z + 1.5), t, 6, Showing.UP), big};
            if (t < Showing.UP + 24) return new Vector3f[] {mix(v(3.4, 0.7, 3.6), v(3.0, 0.8, 4.2), t, Showing.UP, Showing.UP + 24), v(0, 1.2, 0.4).lerp(v(0, 1.9, 0.6), ramp(t, Showing.UP + 6, Showing.UP + 24))};
            return new Vector3f[] {mix(v(0.5, 0.9, 5.6), v(0.25, 1.1, 4.3), t, Showing.UP + 24, kind().gone()), v(0, 2.35, 1.8)};
        }
        int falls = kind().falls;
        if (t < SNAP + 4) return new Vector3f[] {mix(v(-2.3, 1.7, 3.7), v(-1.7, 1.6, 3.2), t, 6, SNAP), v(0, 1.45, 2.2)};
        if (t < falls + 3) return new Vector3f[] {mix(v(2.2, 1.2, 3.9), v(2.5, 1.2, 4.3), t, SNAP, falls), v(0, 1.2, 2.4)};
        return new Vector3f[] {mix(v(3.6, 1.6, 6.2), v(4.1, 1.8, 6.8), t, falls, kind().length), v(0, 1.8, 1.4).lerp(v(0, 0.7, 1.2), ramp(t, falls + 6, falls + 34))};
    }

    @Override
    float nod(float t) {
        if (kind() != Kind.LITTER_ENDS) return 2.2f * hit(t, Showing.UP + 30, 12) * Mth.sin(t * 2.1f);
        float n = 7 * hit(t, SNAP, 8) + 1.1f * ramp(t, Showing.JAWS, Showing.JAWS + 4) * (1 - ramp(t, SNAP, SNAP + 2)) * Mth.sin(t * 1.9f);
        for (int r : Showing.ROPE) n -= 3 * hit(t, r, 6);
        return n;
    }

    @Override
    float roll(float t) {
        return kind() != Kind.LITTER_ENDS ? 0 : 1.5f * ramp(t, Showing.JAWS, Showing.JAWS + 4) * (1 - ramp(t, SNAP, SNAP + 2)) * Mth.sin(t * 1.4f) + 5 * hit(t, SNAP, 10) * Mth.sin(t * 1.1f);
    }

    @Override float lands() { return kind().falls > 0 ? kind().falls + 26 : 0; }

    // ------------------------------------------------------------------ what comes out

    @Override
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {
        if (kind() != Kind.LITTER_ENDS || t < Showing.ROPE[0] - 6) return;
        int falls = kind().falls;
        Vec3 f = Showing.feet(kind(), Math.min(t, falls));
        Vector3f mouth = mouth(), left = hand(Math.min(t, falls), -1), right = hand(Math.min(t, falls), 1);
        float out = Showing.steps(Showing.ROPE, t), drops = ramp(t, falls, falls + 7) * ramp(t, falls, falls + 7), thick = 0.042f;
        int light = ShowingView.light(0, 1.2, f.z - 0.5);
        List<Vector3f> line = new ArrayList<>();
        line.add(new Vector3f(mouth).add(0, -0.05f, -0.30f));
        line.add(new Vector3f(mouth).add(0, -0.09f, 0.02f));
        line.add(right.add(0, -0.03f, 0.02f));
        line.add(left.add(0, -0.03f, 0.02f));
        if (drops > 0) for (int i = 2; i < 4; i++) line.get(i).y = Mth.lerp(drops, line.get(i).y, 0.05f);
        float floor = 0.05f, down = Mth.clamp(out * 1.3f, 0.15f, 1);
        line.add(v(-0.26, Mth.lerp(down, left.y - 0.10f, floor + 0.25f), f.z - 0.55));
        if (out > 0.6f) { // it lies in loops in front of them
            float n = Math.min(1, (out - 0.6f) / 0.8f), m = Math.min(1, Math.max(0, out - 1.4f));
            line.add(v(-0.30 + 0.12 * n, floor, f.z - 0.75));
            line.add(v(-0.30 + 0.62 * n, floor, f.z - 0.62));
            line.add(v(0.34 * n - 0.1, floor + 0.05 * m, f.z - 0.62 - 0.36 * n));
            line.add(v(0.1 - 0.46 * m, floor + 0.07 * m, f.z - 0.95 + 0.28 * m));
        }
        cord(line, thick, thick * 0.9f, 0.28f, 0xFFD8857A, stack, buffers, light);
        for (int i = 0; i < 2; i++) { // and what it was tied to
            List<Vector3f> thin = new ArrayList<>();
            float side = i * 2 - 1;
            for (int k = 0; k < 4; k++) thin.add(new Vector3f(line.get(k)).add(side * 0.035f * (k == 0 ? 0.4f : 1), 0.02f * Mth.sin(k * 2 + i), 0));
            cord(thin, 0.012f, 0.009f, 0.1f, 0xFF9A2A26, stack, buffers, light);
        }
    }

    @Override
    void gobs(int t) {
        if (t == Showing.PRIES[2] && kind() == Kind.LITTER_ENDS) BROKEN.add(ShowingView.now().boss());
        if (kind() != Kind.LITTER_ENDS) return;
        Vec3 out = world(v(0, 0, 1)).subtract(ShowingView.now().base());
        if (t == SNAP) for (int i = 0; i < 4; i++) Gobbets.spit(world(mouth()), out.scale(0.10).add((i % 2 - 0.5) * 0.12, 0.10, (i / 2 - 0.5) * 0.12), 4 + 7 * i); // teeth
        for (int i = 0; i < 3; i++) if (t == Showing.ROPE[i]) for (int n = 0; n <= 1 + i; n++) Gobbets.spit(world(mouth()), out.scale(0.09 + 0.03 * n).add((n - 1) * 0.05, 0.08, 0), i * 3 + n * 5 + 1);
    }
}
