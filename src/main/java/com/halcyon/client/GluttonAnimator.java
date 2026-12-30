package com.halcyon.client;

import com.halcyon.entity.Ending;
import com.halcyon.entity.Glutton;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Swallower.State;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Picks and blends the Glutton's clips, and moves whoever is in its belly about. */
final class GluttonAnimator {
    private final HoundMesh mesh;
    final HoundPose pose;
    private final HoundPose from, target;
    private float lastTime = -1, fade = 1, speed, run, walkPhase, runPhase, idlePhase, digestPhase, full, clock;
    private double lastX, lastZ;
    private State state;
    private boolean dying;
    /** The last one it had, and how far their face is through its skin. */
    PlayerSkin worn;
    float kept;

    private GluttonAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        target = new HoundPose(mesh);
    }

    static GluttonAnimator of(Glutton g, HoundMesh mesh) {
        if (g.clientAnimation instanceof GluttonAnimator a && a.mesh == mesh) return a;
        GluttonAnimator made = new GluttonAnimator(mesh);
        g.clientAnimation = made;
        return made;
    }

    private void play(String clip, float ticks, float blend) {
        pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), blend);
    }

    float time() {
        return clock;
    }

    void update(Glutton g, float partial) {
        float time = g.tickCount + partial;
        double x = Mth.lerp(partial, g.xo, g.getX()), z = Mth.lerp(partial, g.zo, g.getZ());
        State now = g.state();
        boolean first = lastTime < 0;
        if (first) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = now;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5), moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 2);
        lastTime = time;
        lastX = x;
        lastZ = z;
        clock += dt;
        if (dt > 0) speed += (moved / dt - speed) * (1 - (float) Math.exp(-dt * 0.45f));
        boolean dead = g.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            dying = dead;
        }
        float t = Math.max(0, g.clientStateAge - 1 + partial);
        run += ((speed > 0.15f ? 1 : 0) - run) * (1 - (float) Math.exp(-dt * 0.3f));
        walkPhase += moved / mesh.clips.get("walk").distance();
        runPhase += moved / mesh.clips.get("run").distance();
        idlePhase += dt / 20f / mesh.clips.get("idle").seconds();
        digestPhase += dt / 20f / mesh.clips.get("digest").seconds();

        LastMoments.Scene scene = LastMoments.with(g);
        if (scene != null && scene.ending.owner() != null) {
            float since = scene.time(partial);
            if (since > 100) worn = EndingRenderer.skin(scene.ending);
            kept = LastMoments.ramp(since, 118, 176);
        }
        if (dead) play("death", g.deathTime - 1 + partial, 1);
        else switch (state) {
            case LUNGE -> play("strike", t, 1);
            case REEL -> {
                pose.clip("strike", 0.62f, 1);
                pose.turn("head", 0, 5 * Mth.sin(time * 1.1f), 0);
            }
            case JAWS -> {
                play("gulp", 14, 1); // head back, and both hands on them
                pose.turn("head", 5 * Mth.sin(time * 0.9f), 9 * Mth.sin(time * 0.6f), 0);
                pose.turn("jaw", 4 * Mth.sin(time * 1.3f), 0, 0);
            }
            case GULP -> play("gulp", Math.max(t, 14), 1);
            case DIGEST -> pose.clip("digest", digestPhase, 1);
            case SPIT -> play("spit", t, 1);
            case STUNNED -> pose.clip("stun", idlePhase, 1);
            default -> {
                pose.clip("idle", idlePhase, 1);
                if (state == State.WIND) play("watch", t, Math.min(1, t / 8));
                pose.clip("walk", walkPhase, Mth.clamp(speed / 0.05f, 0, 1));
                pose.clip("run", runPhase, run);
                if (state == State.WIND) pose.turn("jaw", 16 * Math.min(1, t / 10), 0, 0);
            }
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (dead ? 2.5f : state == State.LUNGE || state == State.JAWS ? 2 : 4));
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        if (!dead) {
            float flinch = g.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20f;
            if (flinch < length && !state.holding()) pose.clip("flinch", flinch / length, 0.8f * Mth.sin(Mth.PI * Math.min(1, flinch / length + 0.12f)));
            if (state.ordinal() <= State.WIND.ordinal()) {
                float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, g.yHeadRotO, g.yHeadRot) - Mth.rotLerp(partial, g.yBodyRotO, g.yBodyRot)), -55, 55);
                pose.turn("chest", 0, yaw * 0.25f, 0);
                pose.turn("head", Mth.clamp(Mth.lerp(partial, g.xRotO, g.getXRot()), -30, 30) * 0.6f, yaw * 0.6f, 0);
            }
        }
        pose.solve();
        float want = dead ? 0 : switch (state) {
            case GULP -> Mth.clamp((t - 26) / 28, 0, 1);
            case DIGEST -> 1;
            case SPIT -> t < Swallower.RETCH ? 1 - t / Swallower.RETCH : 0;
            default -> 0;
        };
        if (scene != null) want *= 1 - 0.7f * LastMoments.ramp(scene.time(partial), Ending.UNDER, Ending.UNDER + 40);
        full = first ? want : full + (want - full) * (1 - (float) Math.exp(-dt * 0.3f));
    }

    /** From rest, in the space of the mesh: its belly fills, and what is in it does not keep still. */
    void swell(float[] v) {
        if (full < 0.01f) return;
        float[] rest = mesh.made();
        for (int i = 0; i < v.length / 6; i++) {
            float x = rest[i * 8] / 0.690f, y = (rest[i * 8 + 1] - 0.960f) / 0.590f, z = (rest[i * 8 + 2] - 0.200f) / 0.600f, q = Mth.sqrt(x * x + y * y + z * z);
            if (q > 1.22f || Math.abs(x) > 0.98f || z < -0.75f) continue;
            float k = LastMoments.ramp(1.22f - q, 0, 0.18f) * LastMoments.ramp(0.98f - Math.abs(x), 0, 0.12f) * LastMoments.ramp(z + 0.75f, 0, 0.5f);
            float limb = Mth.sin(x * 5.5f + clock * 0.13f) * Mth.sin(y * 5 - clock * 0.21f + z * 2) * (0.6f + 0.4f * Mth.sin(clock * 0.8f + x * 2));
            float out = full * k * (0.07f + 0.15f * Math.max(0, limb));
            v[i * 6] += v[i * 6 + 3] * out;
            v[i * 6 + 1] += v[i * 6 + 4] * out;
            v[i * 6 + 2] += v[i * 6 + 5] * out;
        }
    }

    /** Where the tongue comes out, and which way is down its throat, in its own space. */
    Vector3f root() {
        int b = mesh.bone.get("tongue2");
        return new Vector3f(pose.globalPosition[b]);
    }

    /** 0 to 1: how far out it is when it has nobody on it. */
    static float out(State s, float t) {
        return s != State.LUNGE ? 0 : Mth.sin(Mth.PI * Mth.clamp((t - Glutton.LICK) / (Glutton.BACK - Glutton.LICK), 0, 1));
    }
}
