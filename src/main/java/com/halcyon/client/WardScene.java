package com.halcyon.client;

import com.halcyon.deco.WardBed;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.halcyon.entity.Ward;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Everybody in the beds sits up. In the end the thread is pulled out of the front of it, and then nothing holds it together. */
final class WardScene extends BossScene {
    /** What the seam has in it, from the bottom up, and where that is on the body as it was made. */
    private static final int STITCHES = 8;
    private static final float LOW = 2.22f, HIGH = 2.98f;
    private static float[] deep;
    /** Where the one lies that is looked at, and from where. */
    @Nullable private Vector3f[] star;
    private Vector3f[] all;

    @Override
    void begins(Minecraft mc) {
        if (kind() != Kind.WARD_WAKES) return;
        Vec3 base = ShowingView.now().base();
        List<BlockPos> beds = Ward.beds(mc.level, BlockPos.containing(base));
        all = survey(beds.stream().map(Vec3::atBottomCenterOf).toList());
        double least = 1e9;
        for (BlockPos b : beds) {
            Direction feet = mc.level.getBlockState(b).getValue(WardBed.FACING).getOpposite();
            Vec3 way = Vec3.atLowerCornerOf(feet.getNormal()), head = Vec3.atBottomCenterOf(b).add(0, 1.15, 0), eye = head.add(way.scale(2.5)).add(0, 0.35, 0);
            double d = b.distToCenterSqr(mc.player.position());
            if (d > least || mc.level.clip(new ClipContext(head, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;
            least = d;
            star = new Vector3f[] {local(head), local(eye), local(head.add(way.scale(1.55)).add(0, 0.10, 0)), local(head.add(way.scale(0.5)).subtract(0, 0.02, 0))};
        }
    }

    // ------------------------------------------------------------------ for its renderer

    /** How far they have sat up, before any of them goes anywhere: 0 to 1. */
    static float sits(Ward w, float partial) {
        if (!(ShowingView.with(w) instanceof WardScene) || kind() != Kind.WARD_WAKES) return 0;
        return ramp(ShowingView.time(partial), Showing.SIT, Showing.SIT + 9);
    }

    /** It is on its knees, and gives with every pull. */
    static void pose(Ward w, HoundPose pose, float partial) {
        if (!(ShowingView.with(w) instanceof WardScene) || kind() != Kind.WARD_ENDS) return;
        float t = ShowingView.time(partial), jerk = 0;
        for (int h : Showing.HEAVES) jerk += ramp(t, h - 5, h) * (1 - ramp(t, h + 1, h + 9));
        pose.turn("spine", 3 * jerk, 4 * jerk * Mth.sin(t * 0.8f), 0);
        pose.turn("chest", 2 * jerk, 0, 3 * jerk * Mth.sin(t * 1.1f));
        pose.turn("neck", -14 * ramp(t, 8, 20) - 8 * jerk, 0, 0); // it has to see that
        pose.turn("head", -8 * ramp(t, 8, 20) - 10 * jerk, 10 * jerk * Mth.sin(t * 1.3f), 0);
        pose.turn("jaw", 24 * jerk, 0, 0);
    }

    // ------------------------------------------------------------------ the seam

    @Nullable
    private static Mover mover() { return ShowingView.boss() instanceof Ward w && w.clientAnimation instanceof Mover m ? m : null; }

    /** A place on the seam: u from 0 at the bottom to 1, x to its left, out from the skin. */
    private static Vector3f seam(float u, float x, float out) {
        Mover m = mover();
        if (m == null) return v(x, 1.5 + 0.7 * u, 0.7 + out);
        if (deep == null) {
            float[] made = m.mesh.made(), d = new float[STITCHES];
            for (int k = 0; k < STITCHES; k++) {
                float y = Mth.lerp(k / (STITCHES - 1f), LOW, HIGH);
                for (int i = 0; i < made.length; i += 8) if (Math.abs(made[i]) < 0.08f && Math.abs(made[i + 1] - y) < 0.06f) d[k] = Math.max(d[k], made[i + 2]);
            }
            deep = d;
        }
        float at = Mth.clamp(u, 0, 1) * (STITCHES - 1), y = Mth.lerp(u, LOW, HIGH);
        int k = Math.min(STITCHES - 2, (int) at);
        return m.place(y < 2.72f ? "spine" : "chest", x, y, Mth.lerp(at - k, deep[k], deep[k + 1]) + out);
    }

    /** How much of the thread is out: 0 to 1. */
    private static float out(float t) { return Showing.steps(Showing.HEAVES, t) / Showing.HEAVES.length; }

    @Override
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {
        if (kind() != Kind.WARD_ENDS) return;
        Mover m = mover();
        if (m == null) return;
        float out = out(t), falls = kind().falls;
        Vector3f mid = seam(0.5f, 0, 0);
        int light = ShowingView.light(mid.x, mid.y, mid.z + 0.8);
        Quaternionf turn = m.pose.globalRotation[m.mesh.bone.get("spine")];
        for (int i = 0; i < 3; i++) { // it comes open from below
            float open = Mth.clamp(out * 3.4f - i * 0.9f, 0, 1);
            hole(seam(0.16f + 0.34f * i, 0, -0.03f + 0.09f * open), turn, 0.16f + 1.0f * open * (i == 1 ? 1.15f : 0.9f), 0.66f, stack, buffers, light);
        }
        for (int way = -1; way <= 1; way += 2) for (int i = 0; i < 3; i++) {
            float open = Mth.clamp(out * 3.4f - i * 0.9f, 0, 1);
            hole(seam(0.16f + 0.34f * i, way * (0.06f + 0.38f * open), 0.03f + 0.05f * open), new Quaternionf(turn).rotateY(way * 1.1f * open), 0.28f, 0.60f, stack, buffers, light);
        }
        int gone = (int) (out * STITCHES + 0.01f);
        for (int i = gone; i < STITCHES; i++) {
            float u = i / (STITCHES - 1f), wide = 0.12f + 0.10f * out;
            cord(List.of(seam(u, -wide, -0.02f), seam(u, -wide * 0.6f, 0.05f), seam(u + 0.03f, wide * 0.6f, 0.05f), seam(u + 0.05f, wide, -0.02f)), 0.016f, 0.016f, 0, 0xFF2A211C, stack, buffers, light);
        }
        if (t < Showing.THREAD - 4) return;
        // what is out of it already
        float drop = ramp(t, falls + 1, falls + 8);
        Vec3 f = Showing.feet(kind(), Math.min(t, falls));
        Vector3f from = seam(Math.min(1, gone / (STITCHES - 1f)), 0, 0.02f), right = hand(Math.min(t, falls), 1), left = hand(Math.min(t, falls), -1);
        List<Vector3f> line = new ArrayList<>();
        float loose = ramp(t, Showing.HEAVES[2] - 1, Showing.HEAVES[2] + 5);
        line.add(from.lerp(v(0.12, Mth.lerp(loose, from.y, 0.03f), Mth.lerp(loose, from.z, right.z - 0.55f)), loose));
        line.add(new Vector3f(line.get(0)).lerp(right, 0.5f).sub(0, 0.10f * (1 - grip(Showing.HEAVES, t)) + 0.12f * loose, 0));
        line.add(right);
        line.add(left);
        for (int i = 0; i < 2; i++) line.get(3 - i).y = Mth.lerp(drop, line.get(3 - i).y, 0.03f);
        float hang = Mth.clamp(out * 2, 0.1f, 1);
        line.add(v(-0.24, Mth.lerp(hang, left.y - 0.12f, 0.03f), f.z - 0.42));
        if (out > 0.34f) for (int i = 0; i < 5; i++) { // rings of it at their feet
            float a = i * 1.5f, r = 0.24f * Math.min(1, (out - 0.34f) * 3);
            line.add(v(-0.18 + r * Mth.sin(a) + 0.03 * i, 0.03, f.z - 0.62 + r * Mth.cos(a)));
        }
        cord(line, 0.018f, 0.018f, 0.06f, 0xFF2A211C, stack, buffers, light);
    }

    // ------------------------------------------------------------------ whoever does it

    @Override float apart() { return 0.54f; }

    @Override
    float lean(float t) {
        return 0.7f * ramp(t, Showing.THREAD - 6, Showing.THREAD) * (1 - grip(Showing.HEAVES, t)) * (1 - ramp(t, Showing.HEAVES[2] - 5, Showing.HEAVES[2]));
    }

    @Override
    Vector3f hand(float t, int way) {
        Vector3f rest = rest(t, way);
        if (kind() != Kind.WARD_ENDS) return rest;
        Vec3 f = Showing.feet(kind(), t);
        float out = out(t);
        Vector3f reach = v(f.x + 0.06 * way, 1.55 + 0.05 * way, f.z - (way > 0 ? 0.80 : 0.62)), on = seam(0.05f, 0.05f * way, 0.10f);
        if (reach.distance(on) < 0.5f || out < 0.1f) reach.set(on);
        Vector3f chest = v(f.x + 0.12 * way, 1.12 + 0.05 * way, f.z - (way > 0 ? 0.36 : 0.26));
        Vector3f hand = new Vector3f(rest).lerp(v(f.x + 0.2 * way, 1.5, f.z - 0.35), ramp(t, 9, Showing.THREAD - 6)).lerp(reach.lerp(chest, grip(Showing.HEAVES, t)), ramp(t, Showing.THREAD - 5, Showing.THREAD));
        if (t > Showing.HEAVES[2]) hand.set(chest); // there is no more to come
        return hand.lerp(rest, ramp(t, kind().falls + 1, kind().falls + 8));
    }

    @Override
    Vector3f look(float t) {
        if (kind() != Kind.WARD_ENDS) return super.look(t);
        return v(0, 3.0, 0.9).lerp(seam(0.1f, 0, 0), ramp(t, 10, Showing.THREAD - 3)).lerp(seam(0.45f, 0, 0), ramp(t, Showing.HEAVES[0], Showing.HEAVES[1])).lerp(v(0, 1.9, 1.0), ramp(t, kind().falls, kind().falls + 8));
    }

    // ------------------------------------------------------------------ the pictures

    @Override
    Vector3f[] shot(float t) {
        if (kind() == Kind.WARD_WAKES) {
            if (star != null && t < Showing.SIT + 12) return new Vector3f[] {mix(new Vector3f(star[1]), new Vector3f(star[2]), t, 6, Showing.SIT + 12), new Vector3f(star[0]).sub(0, 0.35f, 0).lerp(star[3], ramp(t, Showing.SIT, Showing.SIT + 8))};
            if (t < Showing.RISES + 26) return new Vector3f[] {mix(new Vector3f(all[0]), new Vector3f(all[0]).add(0, 0.5f, 0), t, Showing.SIT, Showing.RISES + 26), v(all[1].x, 0.9, all[1].z).lerp(v(0, 1.1, 0), ramp(t, Showing.RISES, Showing.RISES + 20))};
            return new Vector3f[] {mix(v(1.3, 1.1, 7.4), v(0.4, 1.2, 5.4), t, Showing.RISES + 26, kind().gone()), v(0, 2.3, 0).lerp(v(0, 3.2, 0.4), ramp(t, Showing.RISES + 40, Showing.RISES + 74))};
        }
        int falls = kind().falls;
        if (t < Showing.HEAVES[1] + 3) return new Vector3f[] {mix(v(-2.7, 1.9, 3.2), v(-2.2, 1.7, 3.4), t, 6, Showing.HEAVES[1]), v(0, 1.75, 1.1)};
        if (t < falls + 3) return new Vector3f[] {mix(v(2.6, 1.0, 4.2), v(2.7, 1.0, 4.6), t, Showing.HEAVES[1], falls), v(0, 1.8, 1.0)};
        return new Vector3f[] {mix(v(4.0, 1.7, 7.0), v(4.4, 1.9, 7.6), t, falls, kind().length), v(0, 2.2, 1.0).lerp(v(0, 0.9, 1.6), ramp(t, falls + 12, falls + 50))};
    }

    @Override
    float nod(float t) {
        if (kind() == Kind.WARD_WAKES) return 3 * hit(t, Showing.RISES + 34, 9) * Mth.sin(t * 1.9f) + 2.4f * hit(t, Showing.RISES + 74, 16) * Mth.sin(t * 2.3f);
        float n = 0;
        for (int h : Showing.HEAVES) n -= 4 * hit(t, h - 2, 7);
        return n;
    }

    @Override
    float roll(float t) {
        return kind() != Kind.WARD_ENDS ? 0 : 5 * hit(t, Showing.HEAVES[2], 9) * Mth.sin(t * 1.3f);
    }

    @Override float lands() { return kind().falls > 0 ? kind().falls + 46 : 0; }

    @Override
    void gobs(int t) {
        if (kind() != Kind.WARD_ENDS) return;
        Vec3 out = world(v(0, 0, 1)).subtract(ShowingView.now().base());
        for (int i = 0; i < 3; i++) if (t == Showing.HEAVES[i]) for (int n = 0; n <= 2 * i + 1; n++) Gobbets.spit(world(seam(0.2f + 0.3f * i, 0, 0.1f)), out.scale(0.07 + 0.02 * n).add((n % 3 - 1) * 0.05, 0.06, 0), 5 * n + 3 * i);
    }
}
