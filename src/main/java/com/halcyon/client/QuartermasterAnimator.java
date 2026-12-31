package com.halcyon.client;

import com.halcyon.entity.Quartermaster;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Which clip it is in, and that its head follows whoever is nearest. */
final class QuartermasterAnimator {
    private final HoundMesh mesh;
    final HoundPose pose;
    private final HoundPose from, target;
    private String playing;
    private float fade = 1, lastTime = -1, yaw, pitch, gape;

    /** Where everything it sells is, which way that lies, and where its mouth is, as last drawn: from its feet, before it is turned. */
    final org.joml.Vector3f[] at = new org.joml.Vector3f[2 + com.halcyon.trade.Goods.THINGS], along = new org.joml.Vector3f[at.length];
    final org.joml.Vector3f mouth = new org.joml.Vector3f();
    boolean placed;

    private QuartermasterAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        target = new HoundPose(mesh);
        for (int i = 0; i < at.length; i++) {
            at[i] = new org.joml.Vector3f();
            along[i] = new org.joml.Vector3f(1, 0, 0);
        }
    }

    static QuartermasterAnimator of(Quartermaster q, HoundMesh mesh) {
        if (q.clientAnimation instanceof QuartermasterAnimator a && a.mesh == mesh) return a;
        QuartermasterAnimator made = new QuartermasterAnimator(mesh);
        q.clientAnimation = made;
        return made;
    }

    /** From its own space to the world. */
    Vec3 world(Quartermaster q, org.joml.Vector3f v) {
        org.joml.Vector3f r = new org.joml.Vector3f(v).rotateY(-q.yBodyRot * Mth.DEG_TO_RAD);
        return q.position().add(r.x, r.y, r.z);
    }

    /** How far through eating something it is, or refusing, or -1. */
    static float acting(Quartermaster q, byte what, int ticks, float partial) {
        float t = Math.max(0, q.clientActAge - 1 + partial);
        return q.clientAct == what && t < ticks ? t / ticks : -1;
    }

    void update(Quartermaster q, float partial) {
        float time = q.tickCount + partial, dt = lastTime < 0 ? 0 : Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float eat = acting(q, Quartermaster.EVENT_EAT, Quartermaster.EAT, partial), no = acting(q, Quartermaster.EVENT_NO, Quartermaster.NO, partial);
        boolean dead = q.isDeadOrDying();
        String clip = q.cowers() || dead ? "cower" : eat >= 0 ? "eat" : no >= 0 ? "no" : q.opened() ? "show" : "shut";
        if (!clip.equals(playing)) {
            from.set(pose);
            fade = playing == null ? 1 : 0;
            playing = clip;
        }
        float seconds = mesh.clips.get(clip).seconds();
        pose.clip(clip, clip.equals("eat") ? eat : clip.equals("no") ? no : dead ? 0.5f : time / 20f / seconds, 1);
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (clip.equals("cower") ? 4 : clip.equals("show") || clip.equals("shut") ? 16 : 6));
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        float toYaw = 0, toPitch = 0;
        Player who = clip.equals("shut") || clip.equals("cower") ? null : q.level().getNearestPlayer(q, 8);
        if (who != null) {
            Vec3 to = who.getEyePosition(partial).subtract(q.position().add(0, 1.8, 0));
            toYaw = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - q.yBodyRot), -55, 55);
            toPitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -25, 30);
        }
        if (dead) toPitch = 40; // its head hangs
        float ease = 1 - (float) Math.exp(-dt * 0.14f), how = clip.equals("eat") ? 0.3f : 1;
        yaw += (toYaw - yaw) * ease;
        pitch += (toPitch - pitch) * ease;
        pose.turn("neck", pitch * 0.3f * how, -yaw * 0.35f * how, 0);
        pose.turn("head", pitch * 0.6f * how, -yaw * 0.6f * how, 0);
        gape += ((dead ? 0.6f : Stall.feeds(q) && !clip.equals("eat") ? 1 : 0) - gape) * ease * 1.6f;
        pose.turn("jaw", 44 * gape, 0, 0);
        pose.solve();
    }
}
