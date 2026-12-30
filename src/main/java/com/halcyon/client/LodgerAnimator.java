package com.halcyon.client;

import com.halcyon.entity.Lodger;
import com.halcyon.entity.Lodger.State;
import net.minecraft.util.Mth;

/** Which clip it is in, and what is laid over that. */
final class LodgerAnimator {
    private final HoundMesh mesh;
    final HoundPose pose;
    private final HoundPose from, target;
    private State state;
    private boolean dying;
    private float fade = 1, lastTime = -1;

    private LodgerAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        target = new HoundPose(mesh);
    }

    static LodgerAnimator of(Lodger l, HoundMesh mesh) {
        if (l.clientAnimation instanceof LodgerAnimator a && a.mesh == mesh) return a;
        LodgerAnimator made = new LodgerAnimator(mesh);
        l.clientAnimation = made;
        return made;
    }

    private void play(String clip, float ticks) {
        pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), 1);
    }

    void update(Lodger l, float partial) {
        float time = l.tickCount + partial, t = Math.max(0, l.clientStateAge - 1 + partial);
        State now = l.state();
        boolean dead = l.deathTime > 0;
        if (state == null) {
            state = now;
            lastTime = time;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            dying = dead;
        }
        if (dead) play("death", l.deathTime - 1 + partial);
        else switch (state) {
            case SLEEP -> play("sleep", time);
            case GRAB -> play("grab", t);
            case HOLD -> pose.clip("hold", l.deep(partial), 1);
            case GULP -> play(t < Lodger.GULP ? "gulp" : "sleep", t < Lodger.GULP ? t : t - Lodger.GULP);
            case REEL -> play("reel", t);
            case HIDE -> play("hide", t);
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (dead ? 2.5f : state == State.GRAB ? 1 : 4f));
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        if (!dead) {
            float flinch = l.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20f;
            if (flinch < length && state != State.GULP) pose.clip("flinch", flinch / length, 0.55f * Mth.sin(Mth.PI * Math.min(1, flinch / length + 0.12f)));
            if (state == State.HOLD) { // it works them in, and does not like to be pulled at
                float pulled = Math.max(0, 1 - (l.clientPullAge + partial) / 7), chew = Mth.sin(time * 0.33f);
                pose.turn("spine", 3 * chew + 9 * pulled, 3 * Mth.sin(time * 0.21f), 0);
                pose.turn("head", 5 * Mth.sin(time * 0.41f) - 10 * pulled, 9 * Mth.sin(time * 0.17f), 5 * Mth.sin(time * 0.29f));
                pose.turn("jaw", 9 * Math.abs(Mth.sin(time * 0.5f)), 0, 0);
                pose.turn("flap_l", 0, -6 * chew, 0);
                pose.turn("flap_r", 0, 6 * chew, 0);
            }
        }
        pose.solve();
    }
}
