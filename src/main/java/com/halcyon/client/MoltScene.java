package com.halcyon.client;

import com.halcyon.entity.Husk;
import com.halcyon.entity.Molt;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The skins turn round. And in the end, what the Molt was in the beginning is dragged out of its belly. */
final class MoltScene extends BossScene {
    /** The skins that stand there, and the one that is looked at. */
    private List<Husk> skins = List.of();
    @Nullable private Husk star;
    private Vector3f[] all;

    @Override
    void begins(Minecraft mc) {
        if (kind() != Kind.MOLT_WAKES) return;
        Vec3 base = ShowingView.now().base();
        skins = new ArrayList<>(mc.level.getEntitiesOfClass(Husk.class, new net.minecraft.world.phys.AABB(base, base).inflate(34, 8, 34), Husk::isAlive));
        skins.sort(Comparator.comparingInt(Entity::getId));
        star = skins.stream().filter(Husk::full).findFirst().orElse(skins.isEmpty() ? null : skins.get(0));
        all = survey(skins.stream().map(Entity::position).toList());
    }

    @Override
    Vector3f[] shot(float t) {
        switch (kind()) {
            case MOLT_WAKES -> {
                if (star == null || t < 30) return new Vector3f[] {mix(v(-2.6, 1.5, 2.8), v(-1.0, 1.45, 2.2), t, 6, 30), v(all[1].x, 1.25, all[1].z)};
                if (t < Showing.TURNS + 4) {
                    Vec3 face = Vec3.directionFromRotation(0, star.getYRot()), side = face.yRot(Mth.HALF_PI);
                    float s = star.size();
                    Vector3f at = local(star.position().add(0, 1.56 * s, 0));
                    return new Vector3f[] {mix(local(star.position().add(face.scale(1.5 * s)).add(side.scale(0.45)).add(0, 1.5 * s, 0)), local(star.position().add(face.scale(0.72 * s)).add(side.scale(0.12)).add(0, 1.55 * s, 0)), t, 30, Showing.TURNS), at};
                }
                return new Vector3f[] {mix(new Vector3f(all[0]), new Vector3f(all[0]).lerp(v(all[1].x, all[0].y, all[1].z), 0.12f), t, Showing.TURNS + 4, kind().gone()), v(all[1].x, 1.25, all[1].z)};
            }
            case MOLT_ENDS -> {
                if (t < Showing.OPEN + 3) return new Vector3f[] {mix(v(-2.7, 2.0, 3.6), v(-2.1, 1.9, 3.1), t, 6, Showing.OPEN), v(0, 1.9, 1.0)};
                if (t < Showing.OUT + 3) return new Vector3f[] {mix(v(2.5, 1.3, 3.5), v(2.3, 1.1, 3.9), t, Showing.OPEN, Showing.OUT), v(0, 1.3, 1.7)};
                if (t < kind().falls + 3) return new Vector3f[] {mix(v(-1.7, 0.6, 3.5), v(-1.5, 0.5, 3.3), t, Showing.OUT, kind().falls), v(0, 0.7, 2.6)};
                return new Vector3f[] {mix(v(4.0, 1.3, 6.6), v(4.4, 1.5, 7.2), t, kind().falls, kind().length), v(0, 1.9, 1.6).lerp(v(0, 0.9, 2.8), ramp(t, kind().falls + 6, kind().falls + 34))};
            }
        }
        return new Vector3f[] {v(0, 2, 6), v(0, 1.5, 0)};
    }

    /** One of the empty skins, which is not so empty just now. */
    static void skin(Husk h, HoundPose pose, float partial) {
        if (ShowingView.now() != null && ShowingView.scene() instanceof MoltScene s && kind() == Kind.MOLT_WAKES) s.turn(h, pose, ShowingView.time(partial));
    }

    private void turn(Husk h, HoundPose pose, float t) {
        if (t >= kind().gone() || !skins.contains(h)) return;
        float at = h == star ? Showing.TURNS - 9 : Showing.TURNS + 5 + Math.floorMod(skins.indexOf(h) * 3, Math.max(1, skins.size())) * 3, k = ramp(t, at, at + 4);
        if (k <= 0) return;
        Vec3 to = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(h.position());
        float off = Mth.clamp(-Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90 - h.getYRot()), -150, 150), shiver = 2 * Mth.sin(t * 2.3f + h.getId()) * (1 - ramp(t, at + 4, at + 16));
        pose.turn("chest", 0, off * 0.35f * k, 0);
        pose.turn("head", -8 * k, off * 0.65f * k + shiver, 14 * k * (h.getId() % 2 == 0 ? 1 : -1));
    }

    @Override
    float knees(float t) {
        return ramp(t, Showing.OUT - 9, Showing.OUT) * (1 - ramp(t, kind().falls + 2, kind().falls + 10));
    }

    @Override
    float lean(float t) {
        float hits = 0;
        for (int h : Showing.HITS) hits = Math.max(hits, ramp(t, h - 3, h) * (1 - ramp(t, h + 1, h + 5)));
        return ramp(t, Showing.IN - 5, Showing.IN) * (1 - 0.8f * ramp(t, Showing.IN + 4, Showing.OPEN)) * (1 - ramp(t, Showing.OPEN, Showing.OPEN + 3)) + 0.9f * ramp(t, Showing.GRIP - 6, Showing.GRIP) * (1 - ramp(t, Showing.GRIP + 3, Showing.GRIP + 12)) + 0.35f * ramp(t, Showing.OUT, Showing.OUT + 5) * (1 - ramp(t, kind().falls, kind().falls + 6)) + 0.6f * hits;
    }

    @Override
    Vector3f hand(float t, int way) {
        Vec3 f = Showing.feet(kind(), t);
        Vector3f rest = rest(t, way);
        float open = open(t), shake = 0.014f * Mth.sin(t * 2.1f + way) * ramp(t, Showing.IN, Showing.IN + 4);
        Vector3f belly = belly(null), hand = new Vector3f(rest).lerp(v(f.x + 0.20 * way, 1.62, f.z - 0.42), ramp(t, 9, Showing.IN - 5));
        hand.lerp(new Vector3f(belly).add(0.07f * way, 0, -0.08f), ramp(t, Showing.IN - 4, Showing.IN));
        hand.add(0.50f * open * way, 0, 0.10f * open).add(shake, shake * 0.6f, 0);
        hand.lerp(head(t).add(0.12f * way, 0.03f, 0.06f), ramp(t, Showing.GRIP - 7, Showing.GRIP));
        return hand.lerp(rest, ramp(t, kind().falls + 2, kind().falls + 9));
    }

    @Override
    Vector3f look(float t) {
        if (kind() != Kind.MOLT_ENDS) return v(0, 1.6, 0);
        return v(0, 3.0, 0.7).lerp(belly(null), ramp(t, 10, Showing.IN - 4)).lerp(head(t).mul(1, 0.8f, 1), ramp(t, Showing.OPEN - 2, Showing.GRIP)).lerp(v(0, 2.4, 1.2), ramp(t, kind().falls + 1, kind().falls + 8));
    }

    @Override
    void draw(float t, PoseStack stack, MultiBufferSource buffers) {
        if (kind() != Kind.MOLT_ENDS) return;
        wound(t, stack, buffers);
        young(t, stack, buffers);
    }

    @Override
    float nod(float t) {
        if (kind() != Kind.MOLT_ENDS) return 0;
        float n = 4 * hit(t, Showing.IN, 7) + (t < Showing.IN || t > Showing.OPEN ? 0 : 1.3f * Mth.sin(t * 1.9f));
        for (int h : Showing.HITS) n += 5 * hit(t, h, 6);
        return n;
    }

    @Override
    float roll(float t) {
        return kind() != Kind.MOLT_ENDS ? 0 : 4 * hit(t, Showing.OPEN, 10) * Mth.sin(t * 1.3f) + (t < Showing.IN || t > Showing.OPEN ? 0 : 1.5f * Mth.sin(t * 1.4f));
    }

    @Override float lands() { return kind().falls > 0 ? kind().falls + 34 : 0; }

    @Override
    void gobs(int age) {
        if (kind() != Kind.MOLT_ENDS ) return;
        Vec3 out = world(v(0, 0, 1)).subtract(ShowingView.now().base());
        if (age >= Showing.OPEN && age < Showing.OUT && age % 3 == 0) Gobbets.spit(world(belly(null)), out.scale(0.08), age / 3 * 5 + ShowingView.now().boss());
        for (int i = 0; i < 3; i++) if (age == Showing.HITS[i]) for (int n = 0; n < 1 + 3 * i; n++) Gobbets.spit(world(v(0, 0.3, 2.42)), new Vec3((n % 3 - 1) * 0.07, 0.16, (n % 2 - 0.5) * 0.10), n * 7 + i);
    }

    /** How far its belly is open. It takes three pulls. */
    private static float open(float t) {
        return (ramp(t, Showing.IN + 4, Showing.IN + 8) + ramp(t, Showing.IN + 11, Showing.IN + 15) + ramp(t, Showing.IN + 18, Showing.OPEN)) / 3;
    }

    private static float depth = -1;

    /** The middle of its belly, on the outside, and which way that looks. */
    private static Vector3f belly(@Nullable Quaternionf turn) {
        if (!(ShowingView.boss() instanceof Molt m) || !(m.clientAnimation instanceof Mover mover)) return v(0, 1.9, 0.9);
        if (depth < 0) {
            float[] made = mover.mesh.made();
            for (int i = 0; i < made.length; i += 8) if (Math.abs(made[i]) < 0.05f && Math.abs(made[i + 1] - 1.05f) < 0.05f) depth = Math.max(depth, made[i + 2]);
        }
        if (turn != null) turn.set(mover.pose.globalRotation[mover.mesh.bone.get("spine")]);
        return mover.place("spine", 0, 1.05f, depth).mul(m.size());
    }

    /** The head of what is in there, and its feet. */
    private static Vector3f head(float t) {
        Vector3f in = belly(null).add(0, 0, -0.75f + 0.40f * ramp(t, Showing.OPEN, Showing.GRIP));
        float up = 0;
        for (int h : Showing.HITS) up = Math.max(up, ramp(t, h - 7, h - 3) * (1 - Mth.square(Mth.clamp((t - h + 3) / 3, 0, 1))));
        return in.lerp(v(0, 1.42, 2.05), ramp(t, Showing.GRIP + 2, Showing.GRIP + 10)).lerp(v(0, 0.20, 2.42), ramp(t, Showing.GRIP + 9, Showing.OUT)).add(0, 0.62f * up, 0.10f * up);
    }

    private static Vector3f tail(float t) {
        return belly(null).add(0, 1.3f, -0.75f).lerp(v(0.05, 1.75, 0.65), ramp(t, Showing.GRIP + 5, Showing.GRIP + 13)).lerp(v(0.16, 0.16, 0.95), ramp(t, Showing.GRIP + 12, Showing.OUT + 3));
    }

    private static final float YOUNG = 0.82f;

    private static void young(float t, PoseStack stack, MultiBufferSource buffers) {
        HoundMesh mesh = MoltRenderer.young();
        if (mesh == null || t < Showing.OPEN - 3 || t > kind().falls + 36) return;
        HoundPose pose = new HoundPose(mesh);
        boolean dead = t >= Showing.HITS[2];
        float fights = dead ? 0.35f * hit(t, Showing.HITS[2], 26) : ramp(t, Showing.OPEN, Showing.GRIP);
        pose.clip("hold", t / 44 % 1, 1);
        pose.turn("jaw", 26 * fights, 0, 0);
        pose.turn("head", -10, 16 * fights * Mth.sin(t * 0.9f), 10 * fights * Mth.sin(t * 0.7f));
        for (String s : new String[] {"l", "r"}) {
            float x = s.equals("l") ? 1 : -1;
            pose.turn("arm_" + s, 40 * fights * Mth.sin(t * 0.8f + x), 0, x * (18 + 30 * ramp(t, Showing.OUT, Showing.OUT + 6)));
            pose.turn("fore_" + s, 24 * fights * Mth.sin(t * 1.1f + 2 * x), 0, 0);
            pose.turn("thigh_" + s, 26 * fights * Mth.sin(t * 0.75f + 3 * x), 0, 0);
        }
        pose.solve();
        Vector3f head = head(t), up = new Vector3f(head).sub(tail(t)).normalize(), out = v(0, 0.8, 0.6);
        out.sub(new Vector3f(up).mul(out.dot(up))).normalize();
        Vector3f side = new Vector3f(up).cross(out), at = new Vector3f(pose.globalPosition[mesh.bone.get("head")]);
        stack.pushPose();
        stack.translate(head.x, head.y, head.z);
        stack.mulPose(new Matrix4f(side.x, side.y, side.z, 0, up.x, up.y, up.z, 0, out.x, out.y, out.z, 0, 0, 0, 0, 1).getNormalizedRotation(new Quaternionf()));
        stack.scale(YOUNG, YOUNG, YOUNG);
        stack.translate(-at.x, -at.y, -at.z);
        mesh.detail(stack.last().pose());
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        int light = ShowingView.light(0, 0.8, 2.2);
        var skin = buffers.getBuffer(MoltRenderer.youngLook());
        if (dead) { // there is not much left above the neck
            mesh.draw(body(mesh), skin, light);
            Vector3f neck = new Vector3f(pose.globalPosition[mesh.bone.get("neck")]);
            EndingRenderer.scrap(neck.add(0, 0.05f, 0), new Quaternionf(), 0.12f, stack.last(), buffers, light);
        } else mesh.draw("all", skin, light);
        stack.popPose();
    }

    private static int[] body;

    /** Everything but the head. */
    private static int[] body(HoundMesh mesh) {
        if (body == null) {
            Set<Integer> rest = new java.util.HashSet<>();
            for (int b = 0; b < mesh.boneCount; b++) if (b != mesh.bone.get("head") && b != mesh.bone.get("jaw")) rest.add(b);
            body = mesh.of("all", rest);
        }
        return body;
    }

    private static void wound(float t, PoseStack stack, MultiBufferSource buffers) {
        float open = open(t), in = ramp(t, Showing.IN - 1, Showing.IN + 2);
        if (in <= 0 || t > kind().falls + 40 || EndingRenderer.bones == null) return;
        Quaternionf turn = new Quaternionf();
        Vector3f at = belly(turn), out = v(0, 0, 1).rotate(turn);
        int light = ShowingView.light(at.x, at.y, at.z + 0.6);
        stack.pushPose();
        stack.translate(at.x - 0.04f * out.x, at.y - 0.04f * out.y, at.z - 0.04f * out.z);
        stack.mulPose(turn);
        stack.scale(0.35f + 1.35f * open, 1.25f, 0.5f);
        EndingRenderer.scrap(new Vector3f(), new Quaternionf().rotationX(Mth.HALF_PI), 0.44f * in, stack.last(), buffers, light);
        stack.popPose();
        for (int way = -1; way <= 1; way += 2) { // what is folded back
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(turn);
            stack.translate(way * (0.10f + 0.46f * open), 0, 0.02f);
            stack.mulPose(Axis.YP.rotationDegrees(way * 70 * open));
            stack.scale(0.45f, 1, 0.5f);
            EndingRenderer.scrap(new Vector3f(), new Quaternionf().rotationX(Mth.HALF_PI), 0.36f * in, stack.last(), buffers, light);
            stack.popPose();
        }
    }
}
