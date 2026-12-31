package com.halcyon.client;

import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What is particular to the scenes of one boss: where it is looked at from, and what whoever finishes it does with their hands. {@link ShowingView}
 * does everything that is the same for all of them. Times are ticks since it began, places those of {@link Showing}.
 */
abstract class BossScene {
    private static final Tube CORD = new Tube(28, 9);

    void begins(Minecraft mc) {}

    /** From where, and at what. */
    abstract Vector3f[] shot(float t);

    /** How much there is round what is looked at that can be looked through. */
    float inside() { return 0; }

    // ---- whoever does it

    /** How far off their shoulders are when seen from in between: the more, the less there is in the way of what the hands do. */
    float apart() { return 0.40f; }

    /** Whether they see this part of it from behind their own eyes. */
    boolean own(float t) { return true; }

    /** How far they are down on their knees. */
    float knees(float t) { return 0; }

    /** How far they lean towards it. */
    float lean(float t) { return 0; }

    /** Their hands. way: 1 for the right one, which is on its left, and -1. */
    Vector3f hand(float t, int way) { return rest(t, way); }

    Vector3f look(float t) { return v(0, 1.6, 0); }

    final Vector3f rest(float t, int way) {
        Vec3 f = Showing.feet(kind(), t);
        return v(f.x + 0.36 * way, 0.85 - 0.45 * knees(t), f.z - 0.05);
    }

    // ---- what it does to the picture, in degrees

    float nod(float t) { return 0; }

    float roll(float t) { return 0; }

    /** When all of its weight comes down on the floor, or 0. */
    float lands() { return 0; }

    // ---- what is there besides

    /** In the space of the scene. */
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {}

    /** Once a tick. */
    void gobs(int t) {}

    // ------------------------------------------------------------------ for all of them

    static Kind kind() { return ShowingView.kind(); }

    static Vector3f v(double x, double y, double z) { return ShowingView.v(x, y, z); }

    static float ramp(float t, float a, float b) { return Showing.ramp(t, a, b); }

    /** 1 as something hits, and gone some ticks later. */
    static float hit(float t, float at, float lasts) { return ShowingView.hit(t, at, lasts); }

    static Vector3f mix(Vector3f a, Vector3f b, float t, float from, float to) { return a.lerp(b, Mth.clamp((t - from) / (to - from), 0, 1)); }

    static Vector3f local(Vec3 at) { return ShowingView.local(at); }

    static Vec3 world(Vector3f at) { return ShowingView.world(at); }

    /** Pulls that get harder: up with each of them, and a little back in between. */
    static float heave(int[] at, float t) {
        float n = 0;
        for (int a : at) n = Math.max(n * (1 - 0.18f * ramp(t, a - 8, a - 5)), 0) + ramp(t, a - 5, a);
        return n / at.length;
    }

    /** A hand that takes a new hold for each pull: 0 out in front, 1 all the way back. */
    static float grip(int[] at, float t) {
        float n = 0;
        for (int a : at) n = Math.max(n, ramp(t, a - 5, a) * (1 - ramp(t, a + 1, a + 4)));
        return n;
    }

    /** Gut, sinew or thread, through all of these points. */
    static void cord(List<Vector3f> through, float from, float to, float knots, int colour, PoseStack stack, MultiBufferSource buffers, int light) {
        int n = CORD.rings, last = through.size() - 1;
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), x = u * last;
            int k = Math.min(last - 1, (int) x);
            float f = x - k;
            Vector3f a = through.get(Math.max(0, k - 1)), b = through.get(k), c = through.get(k + 1), d = through.get(Math.min(last, k + 2));
            for (int axis = 0; axis < 3; axis++) {
                float p = a.get(axis), q = b.get(axis), r = c.get(axis), s = d.get(axis);
                CORD.line[i].setComponent(axis, 0.5f * (2 * q + (r - p) * f + (2 * p - 5 * q + 4 * r - s) * f * f + (3 * q - p - 3 * r + s) * f * f * f));
            }
            CORD.thick[i] = Mth.lerp(u, from, to) * (1 + knots * Mth.sin(i * 1.9f) * Mth.sin(i * 0.83f + 1)) * (i == 0 || i == n - 1 ? 0.3f : 1);
            CORD.light[i] = light;
        }
        CORD.draw(n, 2.5f, 0, colour, stack.last(), buffers.getBuffer(GraftRenderer.sinew()));
    }

    /** What is under the skin, seen through a hole in it that is this wide and this high. */
    static void hole(Vector3f at, Quaternionf turn, float wide, float high, PoseStack stack, MultiBufferSource buffers, int light) {
        if (EndingRenderer.bones == null) return;
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(turn);
        stack.scale(wide, high, 0.5f);
        EndingRenderer.scrap(new Vector3f(), new Quaternionf().rotationX(Mth.HALF_PI), 0.44f, stack.last(), buffers, light);
        stack.popPose();
    }

    /** Where most of these can be seen at once. Gives back from where, and the middle of them. */
    static Vector3f[] survey(List<Vec3> all) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 base = ShowingView.now().base();
        Vector3f from = v(0, 1.9, 4), middle = v(0, 1, 0);
        float best = -1;
        for (int i = 0; i < 24; i++) for (int far = 1; far <= 9; far += 2) {
            Vector3f way = v(Mth.sin(i * Mth.TWO_PI / 24), 0, Mth.cos(i * Mth.TWO_PI / 24)), at = new Vector3f(way).mul(far).add(0, 1.9f, 0), sum = new Vector3f();
            if (mc.level.clip(new ClipContext(base.add(0, 1.6, 0), world(new Vector3f(way).mul(far + 0.6f).add(0, 1.9f, 0)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;
            float much = 0;
            int n = 0;
            for (Vec3 h : all) {
                Vector3f to = local(h).sub(at).mul(1, 0, 1);
                float d = to.length();
                if (d < 1.8f && way.dot(to) < 0) much -= 0.5f; // right in front of it
                if (-way.dot(to) / d < 0.80f) continue;
                much += 1 / (3 + d);
                sum.add(local(h));
                n++;
            }
            if (much <= best || n == 0) continue;
            best = much;
            from = at;
            middle = sum.div(n);
        }
        return new Vector3f[] {from, middle};
    }
}
