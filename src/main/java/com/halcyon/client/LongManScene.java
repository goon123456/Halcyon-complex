package com.halcyon.client;

import com.halcyon.entity.LongMan;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** He comes along behind the glass, and looks out of it. In the end somebody takes him by the head and pulls, until he is as long as he gets. */
final class LongManScene extends BossScene {
    /** Those who have lost theirs. */
    static final Set<Integer> HEADLESS = new HashSet<>();
    /** Where his head was when the hands came to it, and how it was turned. */
    private final Vector3f was = v(0, 0.40, 0.08);
    private final Quaternionf turned = new Quaternionf();
    private Vector3f stub = v(0, 0.34, -0.05);

    // ------------------------------------------------------------------ for his renderer

    /** Whether his head is drawn here, or nowhere any more. */
    static boolean taken(LongMan m, float partial) {
        return HEADLESS.contains(m.getId()) || ShowingView.with(m) instanceof LongManScene && kind() == Kind.LONGMAN_ENDS && ShowingView.time(partial) >= Showing.HEAD;
    }

    /** He looks at whoever is looking. */
    static boolean stares(LongMan m, float partial) {
        return ShowingView.with(m) instanceof LongManScene && kind() == Kind.LONGMAN_WAKES && ShowingView.time(partial) >= Showing.THERE - 6;
    }

    /** Where it has just drawn his head, or the end of his neck, in the world. */
    static void at(LongMan m, Vec3 head, Quaternionf turn, Vec3 neck) {
        if (!(ShowingView.with(m) instanceof LongManScene s) || kind() != Kind.LONGMAN_ENDS) return;
        s.stub = local(neck);
        if (ShowingView.age() >= Showing.HEAD) return;
        s.was.set(local(head));
        s.turned.set(new Quaternionf().rotationY(ShowingView.now().yaw() * Mth.DEG_TO_RAD).mul(turn));
    }

    // ------------------------------------------------------------------ his head

    private static float out(float t) { return Showing.steps(Showing.TUGS, t) / Showing.TUGS.length; }

    private Vector3f head(float t) {
        Vec3 f = Showing.feet(kind(), Math.min(t, Showing.DROPS));
        float out = out(t), off = ramp(t, Showing.OFF - 2, Showing.OFF + 6);
        Vector3f at = new Vector3f(was).lerp(v(0, 0.50, 0.34), ramp(t, Showing.HEAD, Showing.HEAD + 6)).lerp(v(0.02 * Mth.sin(t * 1.7f), 0.98, f.z - 0.66), out).lerp(v(0, 1.30, f.z - 0.55), off);
        float falls = t - Showing.DROPS;
        if (falls > 0) at.lerp(v(0.10, 0.17, f.z - 0.75), Math.min(1, falls * falls / 49)).add(0, 0.09f * Math.max(0, Mth.sin((falls - 7) * 0.7f)) * hit(t, Showing.DROPS + 7, 8), 0);
        return at;
    }

    private Quaternionf facing(float t) {
        float off = ramp(t, Showing.OFF, Showing.OFF + 8), jerk = grip(Showing.TUGS, t);
        Quaternionf q = new Quaternionf(turned).slerp(new Quaternionf().rotationXYZ((-22 - 14 * jerk + 26 * off) * Mth.DEG_TO_RAD, 7 * Mth.sin(t * 0.8f) * (1 - off) * Mth.DEG_TO_RAD, (9 * Mth.sin(t * 1.1f) * (1 - off) + 7 * off) * Mth.DEG_TO_RAD), ramp(t, Showing.HEAD, Showing.HEAD + 6));
        return q.slerp(new Quaternionf().rotationXYZ(-0.2f, 0.5f, 1.35f), ramp(t, Showing.DROPS + 1, Showing.DROPS + 8));
    }

    @Override
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {
        if (kind() == Kind.LONGMAN_WAKES) {
            float slap = ramp(t, Showing.SLAPS - 3, Showing.SLAPS);
            if (slap <= 0) return;
            Vector3f from = v(0.10, 1.38, -0.05), at = v(0.27, 1.50, 0.02).lerp(v(0.30, 1.50, 0.37), slap).sub(0, 0.10f * ramp(t, Showing.SLAPS + 5, kind().gone()), 0);
            int light = ShowingView.light(0, 1.6, 1.0);
            LongManRenderer.neck(from, at, 0.06f, 0.05f, 0, stack, buffers, light);
            LongManRenderer.hand(at, v(0.18, 1, 0.05), v(0, 0, 1), 0.95f, -0.05f + 0.2f * ramp(t, Showing.SLAPS + 5, kind().gone()), true, light, stack, buffers);
            return;
        }
        if (t < Showing.HEAD) return;
        Vector3f at = head(t);
        Quaternionf q = facing(t);
        int light = ShowingView.light(at.x, at.y + 0.3, at.z + 0.2);
        boolean off = t >= Showing.OFF;
        LongManRenderer.skull(at, q, off ? 0.8f : 0.65f + 0.35f * Math.max(0, Mth.sin(t * 0.7f)), stack, buffers, light);
        Vector3f nape = v(0, -0.03, -0.05).rotate(q).add(at), back = v(0, 0, -1).rotate(q);
        if (!off) {
            float out = out(t), thin = 0.155f - 0.085f * out;
            LongManRenderer.neck(stub, nape, Mth.lerp(out, 0.16f, 0.12f), Mth.lerp(out, 0.15f, 0.11f), 0.16f - thin, stack, buffers, light);
            if (out > 0.36f) PartingView.scrap(new Vector3f(stub).lerp(nape, 0.52f), new Vector3f(nape).sub(stub), 0.03f + 0.07f * out, stack, buffers, light); // it begins to go
            return;
        }
        PartingView.scrap(nape, back, 0.15f, stack, buffers, light);
        // what still hangs on it
        float lies = ramp(t, Showing.DROPS, Showing.DROPS + 7), swing = 0.08f * Mth.sin(t * 0.35f) * (1 - lies);
        for (int i = 0; i < 4; i++) {
            float x = (i - 1.5f) * 0.05f, far = 0.34f + 0.17f * (i * 7 % 4);
            Vector3f end = new Vector3f(nape).add(x * 2 + swing, -far, -0.10f).lerp(new Vector3f(nape).add(x * 5, 0, -far), lies);
            end.y = Math.max(0.03f, end.y);
            cord(List.of(new Vector3f(nape).add(x, 0, 0), new Vector3f(nape).lerp(end, 0.35f).add(x * 0.4f, 0, -0.05f * (1 - lies)), new Vector3f(nape).lerp(end, 0.7f).add(swing * 0.5f, 0, 0), end), i == 1 ? 0.034f : 0.013f, i == 1 ? 0.018f : 0.005f, i == 1 ? 0.35f : 0, i == 1 ? 0xFFE6D2B8 : 0xFFA8302A, stack, buffers, light);
        }
    }

    // ------------------------------------------------------------------ whoever does it

    /** How long he gets can only be seen from beside him. */
    @Override boolean own(float t) { return t < Showing.TUGS[1] - 5; }

    @Override
    float knees(float t) {
        return kind() != Kind.LONGMAN_ENDS ? 0 : ramp(t, 8, Showing.HEAD - 4) * (1 - ramp(t, Showing.TUGS[0], Showing.TUGS[2] - 2));
    }

    @Override
    float lean(float t) {
        return ramp(t, Showing.HEAD - 8, Showing.HEAD) * (0.9f - 0.55f * out(t)) * (1 - ramp(t, Showing.OFF, Showing.OFF + 6));
    }

    @Override
    Vector3f hand(float t, int way) {
        Vector3f rest = rest(t, way);
        if (kind() != Kind.LONGMAN_ENDS) return rest;
        Vector3f on = v(0.15 * way, 0.02, 0.10).rotate(facing(Math.min(t, Showing.DROPS))).add(head(Math.min(t, Showing.DROPS)));
        return new Vector3f(rest).lerp(on, ramp(t, 11, Showing.HEAD)).lerp(rest, ramp(t, Showing.DROPS, Showing.DROPS + 8));
    }

    @Override
    Vector3f look(float t) {
        if (kind() != Kind.LONGMAN_ENDS) return super.look(t);
        return v(0, 0.6, 0).lerp(head(t), ramp(t, 12, Showing.HEAD));
    }

    // ------------------------------------------------------------------ the pictures

    @Override float inside() { return kind() == Kind.LONGMAN_WAKES ? 0.9f : 0; }

    @Override
    Vector3f[] shot(float t) {
        if (kind() == Kind.LONGMAN_WAKES) {
            Vector3f head = ShowingView.boss() instanceof LongMan m && m.line() != null ? local(m.line().at(m.headAt(t - (int) t))) : v(0, 1.6, 0);
            if (t < Showing.THERE + 4) {
                float with = 1 - ramp(t, Showing.THERE - 10, Showing.THERE + 4);
                Vector3f at = head.lerp(v(0, 1.6, 0), 1 - with);
                return new Vector3f[] {mix(v(0.9, 1.75, 2.9), v(0.25, 1.65, 2.0), t, 6, Showing.THERE + 4).add(at.x * 0.55f, 0, 0), at};
            }
            float back = hit(t, Showing.SLAPS, 9); // that startles anybody
            return new Vector3f[] {mix(v(0.25, 1.65, 2.0), v(0.02, 1.62, 1.12), t, Showing.THERE + 4, Showing.SLAPS).add(0, 0, 0.35f * back), v(0.04, 1.58, 0)};
        }
        if (t < Showing.TUGS[1] - 5) return new Vector3f[] {mix(v(-2.3, 1.0, 2.0), v(-2.0, 0.9, 1.7), t, 6, Showing.TUGS[1] - 5), v(0, 0.75, 0.7)};
        if (t < Showing.OFF + 14) return new Vector3f[] {mix(v(1.9, 1.0, 0.5), v(2.3, 1.1, 0.8), t, Showing.TUGS[1] - 5, Showing.OFF + 10), v(0, 0.80, 0.6)};
        return new Vector3f[] {mix(v(-1.5, 1.35, 0.1), v(-1.9, 1.3, -0.4), t, Showing.OFF + 14, kind().length), v(0, 1.25, 1.4).lerp(v(0, 0.6, 1.0), ramp(t, Showing.DROPS, Showing.DROPS + 10))};
    }

    @Override
    float nod(float t) {
        if (kind() == Kind.LONGMAN_WAKES) return 5 * hit(t, Showing.SLAPS, 7) * Mth.sin(t * 2.2f);
        float n = 6 * hit(t, Showing.OFF, 8);
        for (int h : Showing.TUGS) n -= 3 * hit(t, h - 2, 7);
        return n + 0.9f * ramp(t, Showing.HEAD, Showing.HEAD + 4) * (1 - ramp(t, Showing.OFF, Showing.OFF + 2)) * Mth.sin(t * 1.8f);
    }

    @Override
    float roll(float t) {
        return kind() != Kind.LONGMAN_ENDS ? 0 : 5 * hit(t, Showing.OFF, 10) * Mth.sin(t * 1.2f);
    }

    @Override
    void gobs(int t) {
        if (kind() != Kind.LONGMAN_ENDS) return;
        if (t == Showing.OFF) {
            HEADLESS.add(ShowingView.now().boss());
            for (int n = 0; n < 6; n++) Gobbets.spit(world(new Vector3f(stub).add(0, 0.1f, 0.2f)), new Vec3((n % 3 - 1) * 0.08, 0.14 + 0.02 * n, (n % 2 - 0.5) * 0.10), 3 * n + 1);
        }
    }
}
