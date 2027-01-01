package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.compat.GunMotion;
import com.halcyon.hunt.Barrel;
import com.halcyon.network.BarrelPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.client.animation.screen.RefitTransform;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A gun has length and weight in the hands of whoever looks: its barrel goes up when there is no room for it in front, and swings with the turning of the head.
 * Its bullets go where it points, not where the player looks: the server is told, see hunt/Barrel.java. Down the sights the two are the same, until there is no room.
 */
public final class GunWeight {
    /** Where the hand holds it, in the space of the eye: what it turns around. TaCZ holds its guns far out and draws them long. */
    private static final float GRIP_X = 0.16f, GRIP_Y = -0.35f, GRIP_Z = -0.85f;
    /** How much of that length counts against a wall, and how much of it is behind the hand, in blocks. */
    private static final float REAL = 0.47f, HELD = 0.3f;
    private static final float STEEPEST = 62 * Mth.DEG_TO_RAD, ROOM = 0.12f;
    private static final float SWING_YAW = 9 * Mth.DEG_TO_RAD, SWING_PITCH = 6 * Mth.DEG_TO_RAD, SWING_ROLL = 5 * Mth.DEG_TO_RAD;
    /** Degrees a second at which it swings about three quarters of the way out. */
    private static final float FAST = 260;

    private static final Map<BedrockGunModel, Float> reaches = new WeakHashMap<>();
    private static final Spring lift = new Spring(), yaw = new Spring(), pitch = new Spring();
    private static float lastYaw, lastPitch, turning, nodding, aimed;
    private static long last;
    /** Which way it points, seen from the eye, and what the server knows of that. */
    private static final Vector3f points = new Vector3f(0, 0, -1), told = new Vector3f(0, 0, -1);
    private static double fov = 70;
    private static boolean shifted;

    private static final boolean LOG = Boolean.getBoolean("halcyon.barrel.log");

    private GunWeight() {}

    /** Just before TaCZ draws the gun. The stack is the space of the eye. */
    public static void apply(LocalPlayer player, BedrockGunModel model, PoseStack poses, float partial) {
        move(player, model, partial);
        float free = 1 - RefitTransform.getOpeningProgress();
        points.set(0, 0, -1);
        if (free <= 0) return;
        float up = lift.at * free, swing = GunMotion.turns() ? 0 : (float) (ClientConfig.GUN_SWING.get() * free), hip = 1 - aimed;
        float share = up / STEEPEST, size = Mth.clamp(reach(model) / 1.06f, 0.4f, 1.2f);

        // Pressed against something it also comes back to the chest, and to the right, so that what is aimed at stays in sight.
        poses.translate((0.13f + 0.10f * aimed) * share * size, -(0.10f + 0.15f * aimed) * share * size * size, 0.35f * share * size);
        poses.translate(GRIP_X * hip, GRIP_Y, GRIP_Z);
        Quaternionf turn = new Quaternionf().rotateZ(0.16f * share).rotateX(up).rotateY(-yaw.at * SWING_YAW * swing * hip).rotateX(pitch.at * SWING_PITCH * swing * hip);
        poses.mulPose(turn);
        turn.transform(points);
        poses.translate(-GRIP_X * hip, -GRIP_Y, -GRIP_Z);
        // Behind the sights it only leans, around the very line that is aimed along: what they point at stays what is hit.
        poses.mulPose(Axis.ZP.rotation(-yaw.at * SWING_ROLL * swing));
    }

    /** Straight ahead when the gun was not drawn just now: seen from outside, put away, or in a scene. */
    private static Vector3f pointing() {
        if (Util.getNanos() - last > 400_000_000L || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) points.set(0, 0, -1);
        return points;
    }

    private static void tell() {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().getConnection() == null) {
            told.set(0, 0, -1);
            return;
        }
        Vector3f now = pointing();
        boolean straight = now.z < -0.99999f;
        if (now.equals(told) || !straight && now.distanceSquared(told) < 4e-6f) return;
        if (straight && told.z < -0.99999f) return;
        told.set(now);
        PacketDistributor.sendToServer(new BarrelPayload(now.x, now.y, now.z));
    }

    static void onTick(ClientTickEvent.Post event) {
        tell();
    }

    /** Before TaCZ tells the server about the shot. */
    static void onShoot(GunShootEvent event) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (!event.getLogicalSide().isClient() || event.getShooter() != me) return;
        tell();
        if (LOG) { // for tools/checks/shots.sh
            Vec3 to = Barrel.turned(points, me.getXRot(), me.getYRot());
            Halcyon.LOGGER.info("CHECK shot barrel {} {} {} {} {} look {} {} {}", me.getScoreboardName(), System.currentTimeMillis(), to.x, to.y, to.z, me.getYRot(), me.getXRot(), report());
        }
    }

    static void onFov(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) fov = event.getFOV();
    }

    /** TaCZ's crosshair, and its mark of a hit, stand where the gun points. */
    static void beforeCrosshair(RenderGuiLayerEvent.Pre event) {
        shifted = false;
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        Vector3f to = pointing();
        if (to.z < -0.99999f) return;
        float scale = event.getGuiGraphics().guiHeight() / 2f / (float) Math.tan(Math.toRadians(fov / 2)) / Math.max(-to.z, 0.05f);
        event.getGuiGraphics().pose().pushPose();
        event.getGuiGraphics().pose().translate(to.x * scale, -to.y * scale, 0);
        shifted = true;
    }

    static void afterCrosshair(RenderGuiLayerEvent.Pre event) {
        if (!shifted) return;
        event.getGuiGraphics().pose().popPose();
        shifted = false;
    }

    /** For the checks. */
    static Vector3f barrel() {
        return points;
    }

    private static void move(LocalPlayer player, BedrockGunModel model, float partial) {
        long now = Util.getNanos();
        float seconds = (now - last) / 1e9f, toYaw = player.getViewYRot(partial), toPitch = player.getViewXRot(partial);
        if (seconds < 0.0005f && seconds >= 0) return; // the same picture once more
        boolean fresh = seconds > 0.5f || seconds < 0; // it was not in the hand
        float turned = fresh ? 0 : Mth.wrapDegrees(toYaw - lastYaw), nodded = fresh ? 0 : lastPitch - toPitch;
        last = now;
        lastYaw = toYaw;
        lastPitch = toPitch;
        if (fresh) {
            turning = nodding = 0;
            lift.stop();
            yaw.stop();
            pitch.stop();
        }
        aimed = Mth.clamp(IClientPlayerGunOperator.fromLocalPlayer(player).getClientAimingProgress(partial), 0, 1);
        float reach = reach(model);
        boolean still = Goop.playing(); // the hand that wipes it looks for it where it always is
        float up = ClientConfig.GUN_LIFT.get() && !still && !GunMotion.lifts() ? angle(room(player, reach + ROOM, partial), reach) : 0;
        if (fresh) {
            lift.at = up;
            return;
        }
        // A turn comes in jerks, as many as there are movements of the mouse.
        float soon = 1 - (float) Math.exp(-seconds / 0.035f);
        turning += (turned / seconds - turning) * soon;
        nodding += (nodded / seconds - nodding) * soon;
        float quick = Mth.clamp(16 - 6 * reach, 7, 13); // long ones are slower
        lift.to(up, 16, 0.85f, seconds);
        lift.at = Mth.clamp(lift.at, 0, STEEPEST);
        yaw.to(still ? 0 : (float) Math.tanh(turning / FAST), quick, 0.6f, seconds);
        pitch.to(still ? 0 : (float) Math.tanh(nodding / FAST), quick, 0.6f, seconds);
    }

    /** How far up the barrel has to go for its end to fit in that much room. */
    private static float angle(float room, float reach) {
        float barrel = reach + ROOM - HELD, left = room - HELD;
        if (left >= barrel) return 0;
        return Math.min(STEEPEST * Mth.clamp(0.5f + 0.5f * reach, 0.5f, 1), (float) Math.acos(Mth.clamp(left / barrel, 0, 1)));
    }

    /** How far it is to a wall or somebody, along the eye and along the gun beside it. */
    private static float room(LocalPlayer player, float far, float partial) {
        Vec3 eye = player.getEyePosition(partial), ahead = player.getViewVector(partial);
        Vec3 above = player.getUpVector(partial), right = ahead.cross(above);
        Vec3 beside = eye.add(right.scale(0.16 * (1 - aimed))).add(above.scale(-0.14));
        return (float) Math.min(room(player, eye, ahead, far), room(player, beside, ahead, far));
    }

    private static double room(LocalPlayer player, Vec3 from, Vec3 ahead, double far) {
        Vec3 to = from.add(ahead.scale(far));
        HitResult wall = player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) far = wall.getLocation().distanceTo(from);
        AABB near = new AABB(from, to).inflate(0.3);
        for (var e : player.level().getEntities(player, near, e -> e instanceof LivingEntity && e.isAlive() && e.isPickable() && !e.isSpectator() && !e.isInvisibleTo(player) && !player.isPassengerOfSameVehicle(e))) {
            AABB body = e.getBoundingBox();
            if (body.contains(from)) return 0;
            var at = body.clip(from, to);
            if (at.isPresent()) far = Math.min(far, at.get().distanceTo(from));
        }
        return far;
    }

    /** From the eye to the end of the barrel, held at the hip and not moving. Every gun has its own, those of other packs too. */
    private static float reach(BedrockGunModel model) {
        return reaches.computeIfAbsent(model, m -> {
            List<BedrockPart> muzzle = m.getMuzzleFlashPosPath(), eye = m.getIdleSightPath();
            if (muzzle == null || eye == null) return 0.9f;
            Matrix4f at = place(eye).invert().mul(place(muzzle));
            return Mth.clamp(-at.getTranslation(new Vector3f()).z, 0.9f, 3f) * REAL;
        });
    }

    /** Where a part of the model is while nothing moves. */
    private static Matrix4f place(List<BedrockPart> path) {
        Matrix4f at = new Matrix4f();
        for (BedrockPart part : path) at.translate(part.x / 16, part.y / 16, part.z / 16).rotateZ(part.zRot).rotateY(part.yRot).rotateX(part.xRot);
        return at;
    }

    /** For the checks. */
    static String report() {
        return String.format(java.util.Locale.ROOT, "lift %.1f yaw %.2f pitch %.2f aimed %.2f reach %s", lift.at * Mth.RAD_TO_DEG, yaw.at, pitch.at, aimed, reaches.values());
    }

    private static final class Spring {
        float at, speed;

        void to(float goal, float quick, float damping, float seconds) {
            seconds = Math.min(seconds, 0.25f);
            int steps = Mth.ceil(seconds * 200);
            float step = seconds / steps;
            for (int i = 0; i < steps; i++) {
                speed += (quick * quick * (goal - at) - 2 * damping * quick * speed) * step;
                at += speed * step;
            }
        }

        void stop() {
            at = speed = 0;
        }
    }
}
