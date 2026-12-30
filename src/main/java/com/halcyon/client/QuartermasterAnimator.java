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
    private float fade = 1, lastTime = -1, yaw, pitch;

    private QuartermasterAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        target = new HoundPose(mesh);
    }

    static QuartermasterAnimator of(Quartermaster q, HoundMesh mesh) {
        if (q.clientAnimation instanceof QuartermasterAnimator a && a.mesh == mesh) return a;
        QuartermasterAnimator made = new QuartermasterAnimator(mesh);
        q.clientAnimation = made;
        return made;
    }

    /** How far through handing something over it is, or eating something, or -1. */
    static float acting(Quartermaster q, byte what, int ticks, float partial) {
        float t = Math.max(0, q.clientActAge - 1 + partial);
        return q.clientAct == what && t < ticks ? t / ticks : -1;
    }

    void update(Quartermaster q, float partial) {
        float time = q.tickCount + partial, dt = lastTime < 0 ? 0 : Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float give = acting(q, Quartermaster.EVENT_GIVE, Quartermaster.GIVE, partial), eat = acting(q, Quartermaster.EVENT_EAT, Quartermaster.EAT, partial), no = acting(q, Quartermaster.EVENT_NO, Quartermaster.NO, partial);
        String clip = q.cowers() ? "cower" : give >= 0 ? "give" : eat >= 0 ? "eat" : no >= 0 ? "no" : q.opened() ? "show" : "shut";
        if (!clip.equals(playing)) {
            from.set(pose);
            fade = playing == null ? 1 : 0;
            playing = clip;
        }
        float seconds = mesh.clips.get(clip).seconds();
        pose.clip(clip, give >= 0 && clip.equals("give") ? give : clip.equals("eat") ? eat : clip.equals("no") ? no : time / 20f / seconds, 1);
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
        float ease = 1 - (float) Math.exp(-dt * 0.14f), how = clip.equals("eat") ? 0.3f : 1;
        yaw += (toYaw - yaw) * ease;
        pitch += (toPitch - pitch) * ease;
        pose.turn("neck", pitch * 0.3f * how, -yaw * 0.35f * how, 0);
        pose.turn("head", pitch * 0.6f * how, -yaw * 0.6f * how, 0);
        pose.solve();
    }
}
