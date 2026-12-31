package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Hollow;
import com.halcyon.entity.Hollow.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the Hollow: on the floor, on its way up somebody, and as somebody. */
public class HollowRenderer extends EntityRenderer<Hollow> {
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    /** The hole they look out of. As in art/creatures/hollow.py. */
    private static final Vector3f EYE = new Vector3f(0.082f, 0.7238f, 0.175f);
    private final Sheet.Weave near, far;
    private final Mover.Skin skin = Mover.Skin.of("hollow");
    private final Sheet sheet = new Sheet();
    /** How it lies when it does nothing, which is most of the time. */
    private final float[][] still = new float[2][];
    private HoundPose body;

    public HollowRenderer(EntityRendererProvider.Context context) {
        super(context);
        near = new Sheet.Weave(Mover.load(context, "hollow"));
        far = new Sheet.Weave(Mover.load(context, "hollow_far"));
        for (HoundMesh mesh : new HoundMesh[] {near.mesh, far.mesh}) { // what is in its eyes and its mouth, without what is in the slit: that has somebody in it once it is open
            float[] made = mesh.made();
            int[] all = mesh.groups.get("hole");
            mesh.groups.put("face", java.util.stream.IntStream.range(0, all.length).filter(i -> made[all[i / 3 * 3] * 8 + 2] > 0).map(i -> all[i]).toArray());
        }
    }

    @Override
    public void render(Hollow h, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (EndingRenderer.bones == null) return;
        boolean empty = h.victim() == null && h.state() != State.FULL;
        if (empty && Goggles.thermal()) return; // as cold as the floor
        if (body == null) body = new HoundPose(EndingRenderer.bones);
        LastMoments.Scene scene = h.state() == State.FULL ? LastMoments.with(h) : null;
        float time = h.tickCount + partial, age = Math.max(0, h.clientStateAge - 1 + partial), on = h.on(partial) * 1.04f, seen = scene == null ? 0 : scene.time(partial);
        light = LastMoments.light(h, light);
        Minecraft mc = Minecraft.getInstance();
        boolean own = h.victim() == mc.player && mc.player != null && mc.options.getCameraType().isFirstPerson() || scene != null && LastMoments.ownEyes(scene, seen);
        Sheet.Weave weave = h.upright() || !Mover.beyond(h.position(), 13) ? near : far;
        HoundMesh mesh = weave.mesh;

        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, h.yBodyRotO, h.yBodyRot)));
        if (own && scene == null) stack.translate(0, 0, -0.24f * (1 - LastMoments.ramp(on, 1.7f, 2.0f))); // so that they can look down at it past themselves
        if (h.victim() instanceof AbstractClientPlayer p && p.isAlive()) {
            float cut = h.cut(partial) < 0.05f ? 0 : h.cut(partial);
            wearer(h, p, on, time, partial, own);
            EndingRenderer.patient(p.getSkin(), Armor.of(p), body, (x, y, z) -> Sheet.order(x, y) < on - 0.02f && (z > -0.05f || Math.abs(x) > 0.15f || y + LastMoments.WAIST < 1.86f - cut) ? 1 : 0, stack.last(), buffers, light, own, (rest, v) -> {});
        } else if (h.state() == State.FULL) {
            pose(body, scene == null ? 999 : seen);
            stride(h, partial, scene == null ? 1 : LastMoments.ramp(seen, Ending.WALKS, Ending.WALKS + 8));
        } else stand();

        stack.pushPose();
        if (!h.upright()) stack.translate(0, 0, Hollow.HALF);
        else if (h.state() == State.GRAB || h.state() == State.WEAR && age < 4) { // from where it lay to behind them
            float k = 1 - LastMoments.ramp(h.state() == State.WEAR ? 99 : age, 0, Hollow.GRAB);
            stack.translate(h.from().x * k, 0, h.from().z * k);
            stack.mulPose(Axis.YP.rotationDegrees(-h.from().y * k));
        }
        float[] v = mesh.skinned();
        int which = weave == near ? 0 : 1;
        if (h.state() == State.LIE && on < 0.01f && h.deathTime == 0 && age > 8 && still[which] != null) System.arraycopy(still[which], 0, v, 0, v.length);
        else {
            mesh.skin(body, HERE, UPRIGHT);
            if (own && on > 1.9f) look(h, partial, mesh);
            sheet.on = on;
            sheet.cut = h.cut(partial);
            sheet.time = time;
            sheet.room = h.upright() || h.state() == State.SHED ? h.clientRoom : 9;
            sheet.over = h.deathTime > 0 ? LastMoments.ramp(h.deathTime + partial, 2, 11) : 0;
            float flinch = Math.max(0, 1 - (h.clientFlinchAge + partial) / 9);
            sheet.crawl = h.deathTime > 0 ? Math.max(0, 1 - (h.deathTime + partial) / 16) * 0.7f : h.state() == State.CREEP || h.state() == State.FLEE ? Math.min(1, age / 5) : Math.max(h.state() == State.LIE ? Math.max(0, 1 - age / 8) : 0, 0.8f * flinch);
            sheet.full = h.state() == State.FULL ? 1 : 0;
            sheet.squeeze = squeezed(seen, scene != null) + (h.state() == State.WEAR ? 0.35f * flinch : 0);
            sheet.arms(body);
            sheet.lay(mesh.made(), v);
            weave.normals(v);
            if (h.state() == State.LIE && on < 0.01f && h.deathTime == 0 && age > 8 && flinch <= 0) still[which] = v.clone();
        }
        SeeperRenderer.place(v, stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(skin.type());
        mesh.draw("skin", out, light);
        if (!own) mesh.draw(h.cut(partial) < 0.05f ? "hole" : "face", out, light);
        stack.popPose();
        stack.popPose();
        int lit = light;
        Wounds.render(h, partial, light, 2, bare -> mesh.draw("skin", bare, lit));
        super.render(h, yaw, partial, stack, buffers, light);
    }

    /** From the inside: its head goes where they look, with one of its eyes in front of theirs. */
    private void look(Hollow h, float partial, HoundMesh mesh) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float yaw = Mth.rotLerp(partial, h.yBodyRotO, h.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 at = camera.getPosition().subtract(h.getPosition(partial)).yRot(yaw);
        Vector3f left = new Vector3f(camera.getLeftVector()).rotateY(yaw), up = new Vector3f(camera.getUpVector()).rotateY(yaw), ahead = new Vector3f(camera.getLookVector()).rotateY(yaw);
        float[] made = mesh.made(), v = mesh.skinned();
        for (int i = 0; i < v.length / 6; i++) {
            float k = Sheet.smooth((made[i * 8 + 1] - 0.46f) / 0.10f);
            if (k <= 0 || Math.abs(made[i * 8]) > 0.24f) continue;
            float x = made[i * 8] - EYE.x, y = made[i * 8 + 1] - EYE.y, z = made[i * 8 + 2] - EYE.z + 0.080f;
            v[i * 6] = Mth.lerp(k, v[i * 6], (float) at.x + left.x * x + up.x * y + ahead.x * z);
            v[i * 6 + 1] = Mth.lerp(k, v[i * 6 + 1], (float) at.y + left.y * x + up.y * y + ahead.y * z);
            v[i * 6 + 2] = Mth.lerp(k, v[i * 6 + 2], (float) at.z + left.z * x + up.z * y + ahead.z * z);
        }
    }

    // ------------------------------------------------------------------ whoever is in it

    private void stand() {
        for (Quaternionf q : body.rotation) q.identity();
        body.root.set(0, LastMoments.WAIST, 0);
        body.solve();
    }

    /** Alive, and with both hands against it for as long as they are theirs. */
    private void wearer(Hollow h, AbstractClientPlayer p, float on, float t, float partial, boolean own) {
        for (Quaternionf q : body.rotation) q.identity();
        body.root.set(0, LastMoments.WAIST, 0);
        float in = LastMoments.ramp(h.state() == State.GRAB ? h.clientStateAge - 1 + partial : 99, 0, Hollow.GRAB), jerk = Math.max(0, 1 - (h.clientFlinchAge + partial) / 9);
        float stoop = in * (1 - LastMoments.ramp(on, 0.45f, 1.0f)), dressed = LastMoments.ramp(on, 1.18f, 1.42f), hood = LastMoments.ramp(on, 1.98f, 2.12f), sway = Mth.sin(t * 0.31f), high = Sheet.front(on);
        body.turn("hips", 3 * sway * in, 5 * in * Mth.sin(t * 0.23f), 4 * in * Mth.sin(t * 0.27f + 1) + 6 * jerk);
        body.turn("chest", (own ? 0 : 34) * stoop + 4 * sway - 10 * dressed + 8 * jerk, 9 * Mth.sin(t * 0.37f) * in, 0);
        float turn = Mth.clamp(Mth.wrapDegrees(p.getViewYRot(partial) - Mth.rotLerp(partial, h.yBodyRotO, h.yBodyRot)), -65, 65), nod = Mth.clamp(p.getViewXRot(partial), -40, 45);
        body.turn("head", nod - 24 * hood + 5 * Mth.sin(t * 0.9f) * in, -turn, 7 * Mth.sin(t * 0.5f) * in);
        body.turn("jaw", 14 * in, 0, 0);
        float step = h.walkAnimation.position(partial) * 0.9f, go = Math.min(1, h.walkAnimation.speed(partial) * 2.2f);
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_l" : "_r";
            body.turn("leg" + e, -30 * go * Mth.sin(step) * s - 3 * sway * in, 0, 5 * in * s);
            body.turn("shin" + e, 10 * in + 26 * go * Math.max(0, Mth.cos(step) * s), 0, 0);
        }
        body.solve();
        for (int s = 1; s >= -1; s -= 2) { // at the edge of it, then with the arms held out for them, then at the face that is not theirs
            float beat = Mth.sin(t * 0.52f + (s > 0 ? 0 : 2.3f));
            Vector3f to = new Vector3f(s * (0.21f + 0.03f * beat), Math.max(0.50f, high + 0.02f) + 0.06f * beat, 0.24f);
            to.lerp(new Vector3f(s * (0.68f + 0.05f * beat), 1.28f + 0.14f * Mth.sin(t * 0.7f + s), 0.20f + 0.12f * beat), dressed);
            to.lerp(new Vector3f(s * (0.09f + 0.02f * beat), 1.58f + 0.05f * beat, 0.30f), hood);
            LastMoments.hand(body, s > 0, to.x, to.y, to.z, in);
        }
    }

    /** 0 to 1: how hard it presses, in the scene. */
    private static float squeezed(float t, boolean scene) {
        float k = 0;
        if (scene) for (int s : Ending.WRUNG) k = Math.max(k, LastMoments.ramp(t, s - 3, s) * (1 - LastMoments.ramp(t, s + 2, s + 14)));
        return k;
    }

    /** Somebody who is being emptied, and then something that is not used to standing up. t is the time in the Ending. */
    static void pose(HoundPose pose, float t) {
        for (Quaternionf q : pose.rotation) q.identity();
        pose.root.set(0, LastMoments.WAIST, 0);
        float hit = squeezed(t, true), alive = 1 - LastMoments.ramp(t, Ending.WRUNG[3], Ending.SLIPS), bent = LastMoments.ramp(t, Ending.SLIPS - 8, Ending.SLIPS + 10) * (1 - LastMoments.ramp(t, Ending.SLIPPED - 4, Ending.SLIPPED + 10)), tries = LastMoments.ramp(t, Ending.SLIPPED - 2, Ending.SLIPPED + 6);
        pose.root.y -= 0.02f * hit;
        pose.turn("hips", -3 * hit, 4 * alive * Mth.sin(t * 0.4f), 5 * alive * Mth.sin(t * 0.33f) + 2 * tries * Mth.sin(t * 0.11f));
        pose.turn("chest", -14 * hit * alive + 46 * bent + 3 * Mth.sin(t * 1.9f) * bent, 6 * alive * Mth.sin(t * 0.47f) - 4 * tries, 5 * tries);
        pose.turn("head", -26 * hit * alive - 12 * alive + 38 * bent + 9 * tries, 12 * alive * Mth.sin(t * 0.6f) + 6 * tries * Mth.sin(t * 0.09f), 24 * tries + 6 * Mth.sin(t * 0.7f) * alive);
        pose.turn("jaw", 26 * hit + 10 * alive + 16 * bent, 0, 0);
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_l" : "_r";
            pose.turn("leg" + e, 0, 0, (4 + 3 * hit) * s);
            pose.turn("arm" + e, (-16 - 20 * hit) * alive - 38 * bent + 5 * tries * s, 0, (24 + 34 * hit + 4 * Mth.sin(t * 1.3f + s)) * alive * s + 9 * tries * s);
            pose.turn("fore" + e, (-34 - 30 * hit) * alive - 16 * bent - 8 * tries, 0, 0);
        }
        pose.solve();
    }

    /** It has seen people do it. */
    private void stride(Hollow h, float partial, float k) {
        float step = h.walkAnimation.position(partial) * 0.9f, go = k * Math.min(1, h.walkAnimation.speed(partial) * 3);
        body.turn("chest", 7 * go, 10 * go * Mth.sin(step), 4 * go * Mth.sin(step));
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_l" : "_r";
            body.turn("leg" + e, -31 * go * Mth.sin(step) * s, 0, 0);
            body.turn("shin" + e, 8 * go + 34 * go * Math.max(0, Mth.cos(step) * s), 0, 0);
            body.turn("arm" + e, 9 * go * Mth.sin(step + 0.6f) * s, 0, 0); // hardly, and late
        }
        body.solve();
    }

    /** What is left of them, on its way out at the back. */
    private static final Sheet LEFT = new Sheet();

    private static float in(float t) {
        return Sheet.ALL * (1 - LastMoments.ramp(t, Ending.SLIPS, Ending.SLIPPED));
    }

    /** Whether that place on them is still in there. */
    static boolean within(float t, float x, float y) {
        return Sheet.order(x, y) < in(t);
    }

    static void left(Ending ending, float t, Hide hide, float[] rest, float[] v) {
        LEFT.on = in(t);
        LEFT.inner = true;
        LEFT.time = t < Ending.SLIPPED ? t : 0;
        if (ending.tickCount % 10 == 0 || LEFT.room > 8) LEFT.room = Hollow.room(ending, ending.getYRot());
        LEFT.arms = rest == hide.rest ? hide.arms : null; // what they had on goes by how far out it is
        LEFT.lay(rest, v);
    }

    @Override
    protected boolean shouldShowName(Hollow h) {
        return false;
    }

    @Override
    @Nullable
    public ResourceLocation getTextureLocation(Hollow h) {
        return Halcyon.id("textures/entity/hollow.png");
    }
}
