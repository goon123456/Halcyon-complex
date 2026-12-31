package com.halcyon.client;

import com.halcyon.entity.Fallen;
import com.halcyon.hunt.Down;
import com.halcyon.entity.Bound;
import com.halcyon.limb.Arms;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Vector3f;

/** What it is to hold a friend: how somebody looks who walks backwards with a friend hanging in their arms, or has one over their shoulder. */
public final class Holding {
    private Holding() {}

    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        Fallen on = Down.held(who);
        if (on == null) return;
        if (on.lifted()) { // an arm round the backs of their knees
            model.leftArm.xRot = -1.15f;
            model.leftArm.yRot = 0.28f;
            model.leftArm.zRot = 0;
            model.body.xRot = 0.10f;
            return;
        }
        // bent over them, walking backwards, a hand under each arm
        model.body.xRot = 0.42f;
        model.body.y += 1.2f;
        model.head.y += 1.6f;
        model.head.xRot = Math.max(model.head.xRot, 0.35f);
        model.hat.copyFrom(model.head);
        for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) leg.z += 4.2f;
        for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
            float in = arm == model.rightArm ? 1 : -1;
            arm.y += 1.8f;
            arm.xRot = -0.72f + 0.03f * (float) Math.sin(who.tickCount * 0.55);
            arm.yRot = 0;
            arm.zRot = 0.06f * in;
        }
    }

    /** Which way they are from whoever pulls them, in degrees, or NaN right on top of them. */
    private static float way(Entity from, Entity to) {
        double x = to.getX() - from.getX(), z = to.getZ() - from.getZ();
        return x * x + z * z < 0.09 ? Float.NaN : (float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90;
    }

    /** With somebody hanging in both arms nobody looks over their shoulder. */
    static void onFrame(RenderFrameEvent.Pre event) {
        LocalPlayer me = Minecraft.getInstance().player;
        Fallen on = me == null ? null : Down.held(me);
        if (on == null || on.lifted()) return;
        float way = way(me, on);
        if (!Float.isNaN(way)) {
            float off = Mth.wrapDegrees(me.getYRot() - way), less = Mth.clamp(off, -SIDE, SIDE) - off;
            me.setYRot(me.getYRot() + less);
            me.yRotO += less;
        }
        float up = Math.max(0, TOP - me.getXRot());
        me.setXRot(me.getXRot() + up);
        me.xRotO = Math.max(me.xRotO, TOP);
    }

    private static final float SIDE = 38, TOP = 14;

    /** There is only back, and a little to the side. */
    static void onInput(MovementInputUpdateEvent event) {
        Fallen on = Down.held(event.getEntity());
        var in = event.getInput();
        if (CureRenderer.kneels(event.getEntity())) {
            in.forwardImpulse = in.leftImpulse = 0;
            in.jumping = false;
        } else if (on != null && !on.lifted()) {
            in.forwardImpulse = Math.min(0, in.forwardImpulse);
            in.leftImpulse *= 0.4f;
            in.jumping = false;
        }
    }

    /** Neither hand is there for anything else. */
    static void onHand(RenderHandEvent event) {
        Fallen on = Down.held(Minecraft.getInstance().player);
        if (on != null && !on.lifted()) event.setCanceled(true);
    }

    /** What the one who pulls sees of their own arms: from their shoulders to under the arms of whoever hangs in them. The stack is where that one is, with the feet at +Z. */
    static void arms(LocalPlayer me, Bound on, HoundPose body, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float turn = Mth.rotLerp(partial, on.yRotO, on.getYRot()) * Mth.DEG_TO_RAD;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(on.getPosition(partial)).yRot(turn);
        int chest = EndingRenderer.bones.bone.get("chest");
        Vector3f rest = EndingRenderer.bones.rest[chest];
        for (int s = 1; s >= -1; s -= 2) {
            boolean right = s < 0;
            if (Arms.lost(me) && (Arms.side(me) == HumanoidArm.RIGHT) == right) continue;
            // just in front of the armpit, in the units of the body as it was made
            Vector3f hand = new Vector3f(0.275f * s, HOOK[0], HOOK[1]).sub(0, rest.y, rest.z).rotate(body.globalRotation[chest]).add(body.globalPosition[chest]);
            Vector3f shoulder = new Vector3f((float) eye.x + 0.33f * s, (float) eye.y - 0.42f, (float) eye.z - 0.06f), along = new Vector3f(hand).sub(shoulder);
            new CureRenderer.Hands(me, stack, buffers, light, !right).wiping(hand, shoulder, new Vector3f(0, 0.4f, 1), 0.95f, Math.max(0.9f, along.length() / 0.68f), null, 0);
        }
    }

    private static final float[] HOOK = {0.17f, 0.13f};
}
