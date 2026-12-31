package com.halcyon.client;

import com.halcyon.lift.Boarding;
import com.halcyon.lift.Parting;
import com.halcyon.limb.Arms;
import com.halcyon.network.BoardingPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/** {@link Boarding} through the eyes of whoever does it: a finger on the button, the doors part, in, and round to the panel. Others just see them walk. */
public final class BoardingView {
    @Nullable private static BoardingPayload now;
    private static int age;
    private static boolean begun;

    private BoardingView() {}

    public static void on(BoardingPayload payload) {
        now = payload.pass() < 0 ? null : payload;
        age = 0;
        START = new Object[] {null, 0f, 0f};
        if (now != null) begun = true;
    }

    /** For scripted checks. */
    static int age() { return now != null ? age : begun ? Integer.MAX_VALUE : -1; }

    private static boolean mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return now != null && me != null && me.isAlive() && me.getId() == now.who();
    }

    private static float ramp(float t, float a, float b) { return Parting.ramp(t, a, b); }

    private static Vec3 world(Vec3 at) { return Parting.world(now.middle(), now.facing(), at); }

    private static Vec3 feet(float t) { return Boarding.feet(t, now.from(), now.to(), now.pass(), now.push()); }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (now == null || mc.isPaused()) return;
        if (!mine() || ++age > Boarding.ends(now.pass())) {
            now = null;
            return;
        }
        LocalPlayer me = mc.player;
        Vec3 at = world(feet(age));
        me.setPos(at.x, at.y, at.z);
        me.setDeltaMovement(Vec3.ZERO);
        Vec3 way = look(age).subtract(eye(age));
        me.setYRot(me.getYRot() + Mth.wrapDegrees(yaw(way) - me.getYRot()));
        me.setXRot(pitch(way));
        me.setYHeadRot(me.getYRot());
    }

    static void onInput(MovementInputUpdateEvent event) {
        if (!mine()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!mine()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onHand(RenderHandEvent event) {
        if (mine() && now.push() && age < Boarding.PUSHED + 5) event.setCanceled(true); // that one is on the button
    }

    private static Vec3 eye(float t) {
        Vec3 at = feet(t), step = at.subtract(feet(t - 1));
        double walks = Math.min(1, step.horizontalDistance() / 0.12);
        return world(at.add(0, 1.62 - 0.035 * walks * Mth.abs(Mth.sin(t * 0.34f)), 0));
    }

    /** What they look at. Turned round last, so that the button inside is right before them. */
    private static Vec3 look(float t) {
        int pass = now.pass();
        Vec3 seam = new Vec3(0, 1.5, 3), back = new Vec3(now.to().x, 1.45, -4), at = now.push() ? Boarding.BUTTON : seam;
        at = at.lerp(seam, ramp(t, Boarding.PUSHED, Math.min(pass, Boarding.PUSHED + 14))).lerp(back, ramp(t, pass - 10, pass + 6));
        float round = ramp(t, pass + Boarding.IN - 8, pass + Boarding.TURNED);
        if (round == 0) return world(at);
        Vec3 eye = feet(t).add(0, 1.62, 0), a = at.subtract(eye), b = new Vec3(-2, 1.5, 2.4).subtract(eye); // over their left shoulder, and not through themselves
        double from = Math.atan2(a.x, a.z), to = Math.atan2(b.x, b.z);
        while (to < from) to += Math.PI * 2;
        if (to - from > Math.PI) to -= Math.PI * 2;
        double angle = Mth.lerp(round, from, to), far = Mth.lerp(round, a.horizontalDistance(), b.horizontalDistance());
        return world(eye.add(Math.sin(angle) * far, Mth.lerp(round, a.y, b.y), Math.cos(angle) * far));
    }

    private static float yaw(Vec3 way) { return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90; }

    private static float pitch(Vec3 way) { return (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG); }

    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        if (entity != Minecraft.getInstance().player || !mine()) return;
        float t = Math.min(age + partial, Boarding.ends(now.pass())), in = ramp(t, 0, 7);
        Vec3 eye = eye(t), way = look(t).subtract(eye);
        if (START[0] == null || age == 0) START = new Object[] {camera.getPosition(), camera.getYRot(), camera.getXRot()};
        Vec3 from = (Vec3) START[0];
        float yaw = (float) START[1], pitch = (float) START[2];
        turn.to(from.lerp(eye, in), yaw + in * Mth.wrapDegrees(yaw(way) - yaw), Mth.lerp(in, pitch, pitch(way)), 0);
    }

    /** Where they were and looked as it began. */
    private static Object[] START = {null, 0f, 0f};

    static void onStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !mine() || !now.push() || !mc.options.getCameraType().isFirstPerson()) return;
        float t = age + event.getPartialTick().getGameTimeDeltaPartialTick(false), out = ramp(t, 1, Boarding.PUSH) * (1 - ramp(t, Boarding.PUSHED, Boarding.PUSHED + 6));
        if (out < 0.02f) return;
        LocalPlayer me = mc.player;
        boolean right = (Arms.lost(me) ? Arms.side(me).getOpposite() : me.getMainArm()) == HumanoidArm.RIGHT;
        Vec3 feet = feet(t), eye = feet.add(0, 1.62, 0), ahead = Boarding.BUTTON.subtract(eye).multiply(1, 0, 1).normalize(), side = new Vec3(-ahead.z, 0, ahead.x).scale(right ? 0.31 : -0.31);
        Vec3 shoulder = eye.add(side).add(0, -0.33, 0).subtract(ahead.scale(0.03));
        double push = 0.03 * ramp(t, Boarding.PUSH - 1, Boarding.PUSH + 1) * (1 - ramp(t, Boarding.PUSHED - 3, Boarding.PUSHED));
        Vec3 hand = shoulder.add(0, -0.62, 0).add(ahead.scale(0.15)).lerp(Boarding.BUTTON.subtract(ahead.scale(0.05 - push)), out);
        PoseStack stack = event.getPoseStack();
        Vec3 origin = world(Vec3.ZERO).subtract(event.getCamera().getPosition());
        stack.pushPose();
        stack.translate(origin.x, origin.y, origin.z);
        stack.mulPose(Axis.YP.rotationDegrees(-now.facing().toYRot()));
        var buffers = mc.renderBuffers().bufferSource();
        PartingView.limb(me, right, false, hand.toVector3f(), shoulder.toVector3f(), new Vector3f(0, 1, 0), 0.95f, 0, stack, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(world(eye))));
        stack.popPose();
        buffers.endBatch();
    }
}
