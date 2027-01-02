package com.halcyon.client;

import com.halcyon.entity.Butcher.State;
import com.halcyon.entity.Surgeon;
import com.halcyon.limb.Arms;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the Surgeon, whoever is over its shoulder or under its saw, and the arm when it has it. */
public class SurgeonRenderer extends ButcherRenderer<Surgeon> {
    private static final RenderType STRAP = RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/block/white_wool.png"));
    private HoundPose body;

    public SurgeonRenderer(EntityRendererProvider.Context context) {
        super(context, "surgeon", 0.6f);
    }

    @Override
    public void render(Surgeon s, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(s, yaw, partial, stack, buffers, light);
        if (EndingRenderer.bones == null) return;
        State now = s.state();
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot)));
        if (s.getFirstPassenger() instanceof AbstractClientPlayer p && p.isAlive() && (now == State.DRAG || now == State.OPERATE)) victim(s, p, partial, stack, buffers, light);
        if (s.carrying() && s.victim() != null) arm(s, now, stack, buffers, light);
        if (!s.carrying()) Armor.forget(s);
        stack.popPose();
    }

    /** In its left hand, by the wrist. */
    private void arm(Surgeon s, State now, PoseStack stack, MultiBufferSource buffers, int light) {
        HoundPose pose = ButcherAnimator.of(s, mesh).pose;
        int hand = mesh.bone.get("fing_l");
        Quaternionf turn = new Quaternionf(pose.globalRotation[hand]).rotateZ(1.45f).rotateX(0.25f);
        Vector3f at = new Vector3f(0.02f, -0.07f, 0.03f).rotate(pose.globalRotation[hand]).add(pose.globalPosition[hand]);
        at.add(new Vector3f(0, 0.50f, 0).rotate(turn)); // it is held near the wrist, and what is drawn hangs from the shoulder
        EndingRenderer.wear(ArmRenderer.skin(s.victim()), Armor.kept(s, s.victim()), s.rightArm() ? "arm_r" : "arm_l", at, turn, 1, stack.last(), buffers, light);
    }

    private void victim(Surgeon s, AbstractClientPlayer p, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (body == null) body = new HoundPose(EndingRenderer.bones);
        for (Quaternionf q : body.rotation) q.identity();
        float age = s.tickCount + partial, t = Math.max(0, s.clientStateAge - 1 + partial);
        boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson(), right = s.rightArm(), off = s.state() == State.OPERATE && t >= Surgeon.OFF;
        if (s.state() == State.DRAG) carried(age);
        else lying(s, right ? -1 : 1, t, age);
        body.solve();
        EndingRenderer.missing = Arms.lost(p) || off ? right ? "arm_r" : "arm_l" : null;
        float wet = s.state() == State.OPERATE ? LastMoments.ramp(t, Surgeon.BEGIN, Surgeon.OFF + 30) * 0.55f : 0.1f;
        EndingRenderer.held(p.getSkin(), Armor.of(p), body, wet, stack.last(), buffers, light, own, v -> {});
        if (EndingRenderer.missing != null) stump(right, stack, buffers, light);
        if (s.state() == State.OPERATE && t > Surgeon.LAY) straps(s, right ? -1 : 1, age, stack.last(), buffers.getBuffer(STRAP), light);
        EndingRenderer.missing = null;
    }

    /** Over the chest, the thighs and the shins, as many as still hold. They go in that order. */
    private static void straps(Surgeon s, int side, float age, PoseStack.Pose at, VertexConsumer out, int light) {
        float pad = s.onFloor() ? (float) Surgeon.FLOOR : (float) Surgeon.PAD, z = (float) Surgeon.OUT;
        for (int i = s.loose(); i < 3; i++) {
            float x = side * (0.20f + 0.43f * i), half = 0.30f, top = pad + (i == 0 ? 0.35f : 0.325f) + 0.006f * Mth.sin(age * 0.9f + i), foot = pad - 0.03f;
            band(at, out, light, x, z - half - 0.05f, foot, z - half, top);
            band(at, out, light, x, z - half, top, z + half, top);
            band(at, out, light, x, z + half, top, z + half + 0.05f, foot);
        }
    }

    /** Over somebody who lies on a table with their feet to the south and their waist in the middle: chest, belly, thighs and shins. */
    static void straps(PoseStack.Pose at, MultiBufferSource buffers, int light, float age) {
        VertexConsumer out = buffers.getBuffer(STRAP);
        PoseStack turned = new PoseStack();
        turned.last().pose().set(at.pose());
        turned.last().normal().set(at.normal());
        turned.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90)); // a band goes across
        float[] along = {-0.46f, -0.08f, 0.30f, 0.62f};
        for (int i = 0; i < along.length; i++) {
            float half = i < 2 ? 0.45f : 0.28f, top = 0.285f + 0.006f * Mth.sin(age * 0.9f + i);
            band(turned.last(), out, light, -along[i], -half - 0.03f, 0, -half, top);
            band(turned.last(), out, light, -along[i], -half, top, half, top);
            band(turned.last(), out, light, -along[i], half, top, half + 0.03f, 0);
        }
    }

    private static void band(PoseStack.Pose at, VertexConsumer out, int light, float x, float z0, float y0, float z1, float y1) {
        float dy = y1 - y0, dz = z1 - z0, n = Mth.sqrt(dy * dy + dz * dz), w = 0.045f;
        for (int i = 0; i < 4; i++) {
            boolean far = i > 1, right = i == 1 || i == 2;
            out.addVertex(at, x + (right ? w : -w), far ? y1 : y0, far ? z1 : z0).setColor(0xFFD6C29C).setUv(right ? 0.25f : 0, far ? Math.min(1, n * 2) : 0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, 0, Math.abs(dz) / n, dz == 0 ? 1 : -dy / n * Math.signum(dz));
        }
    }

    /** What is left at the shoulder. */
    private void stump(boolean right, PoseStack stack, MultiBufferSource buffers, int light) {
        int chest = EndingRenderer.bones.bone.get("chest");
        Vector3f at = new Vector3f(right ? -0.265f : 0.265f, 0.345f, 0).sub(EndingRenderer.bones.rest[chest]).rotate(body.globalRotation[chest]).add(body.globalPosition[chest]);
        EndingRenderer.scrap(at, new Quaternionf(body.globalRotation[chest]).rotateZ(right ? -Mth.HALF_PI : Mth.HALF_PI), 0.28f, stack.last(), buffers, light);
    }

    /** Over its left shoulder, legs in front, and too numb to do much about it. */
    private void carried(float age) {
        float sway = Mth.sin(age * 0.29f), kick = Math.max(0, Mth.sin(age * 0.11f));
        body.root.set(0.29f, 2.02f + 0.02f * Mth.sin(age * 0.58f), 0.02f);
        body.turn("hips", 104 + 2 * sway, 180, 0);
        body.turn("chest", 22, 0, 3 * sway);
        body.turn("head", 6 + 5 * sway, 8 * Mth.sin(age * 0.13f), 0);
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_l" : "_r";
            body.turn("arm" + e, -126 + 7 * Mth.sin(age * 0.29f + s), 0, 8 * s);
            body.turn("fore" + e, -10 - 14 * kick, 0, 0);
            body.turn("leg" + e, -88 + 10 * kick * Mth.sin(age * 0.5f + s), 0, 3 * s);
            body.turn("shin" + e, 14 + 20 * kick, 0, 0);
        }
    }

    /** On their back, the arm that it wants out to the side of it. side: 1 for a left arm, with their head to its right. */
    private void lying(Surgeon s, int side, float t, float age) {
        float in = LastMoments.ramp(t, 0, Surgeon.LAY), pad = s.onFloor() ? (float) Surgeon.FLOOR + 0.02f : (float) Surgeon.PAD;
        float pain = LastMoments.ramp(t, Surgeon.BEGIN, Surgeon.BEGIN + 6) * (1 - LastMoments.ramp(t, Surgeon.OFF + 4, Surgeon.OFF + 40)), fight = (0.45f * LastMoments.ramp(t, 26, 40) + pain) * (1 - LastMoments.ramp(t, Surgeon.OFF + 4, Surgeon.OFF + 30));
        float jerk = fight * Mth.sin(age * 0.9f), slow = fight * Mth.sin(age * 0.37f);
        body.root.set((float) Surgeon.ASIDE * side, pad + 0.13f + 0.9f * (1 - in) + 0.05f * pain * Math.max(0, Mth.sin(age * 0.6f)), (float) Surgeon.OUT);
        // up is towards their head, front is up, and their left is towards or away from it
        Quaternionf lie = new Matrix3f(new Vector3f(0, 0, -side), new Vector3f(-side, 0, 0), new Vector3f(0, 1, 0)).getNormalizedRotation(new Quaternionf());
        body.rotation[EndingRenderer.bones.bone.get("hips")].set(lie);
        body.turn("hips", 0, 3 * jerk, 2 * slow);
        body.turn("chest", -7 * pain + 1.5f * Mth.sin(age * 0.16f), 4 * slow, 0);
        body.turn("head", (18 * in + 6 * jerk) * (1 - 0.6f * LastMoments.ramp(t, Surgeon.OFF + 10, Surgeon.OFF + 50)), 14 * slow + 10 * side * LastMoments.ramp(t, Surgeon.OFF, Surgeon.OFF + 50), 0);
        for (int e = 1; e >= -1; e -= 2) {
            String n = e > 0 ? "_l" : "_r";
            boolean wanted = e == side;
            body.turn("arm" + n, wanted ? 0 : -4 * jerk, 0, (wanted ? 38 * in : 6) * e + (wanted ? 1.5f : 3) * jerk);
            body.turn("fore" + n, wanted ? -3 * Math.abs(jerk) : -8 * Math.abs(slow), 0, 0);
            body.turn("leg" + n, -5 * Math.max(0, Mth.sin(age * 0.5f + e)) * fight * 2, 0, 4 * e);
            body.turn("shin" + n, 9 * Math.max(0, Mth.sin(age * 0.5f + e)) * fight * 2, 0, 0);
        }
    }
}
