package com.halcyon.client;

import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Inkhound.State;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** Picks, blends and disturbs the clips for one hound. */
public final class HoundAnimator {
    private static final String[] LEGS = {"arm_l", "arm_r", "thigh_l", "thigh_r"};
    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from;
    private final RandomSource random = RandomSource.create();

    private float lastTime = -1;
    private double lastX, lastZ;
    private float speed, run, stalkPhase, runPhase, idlePhase, lag;
    private State state;
    private float stateStart;
    private float fade = 1;
    private boolean dying;
    // sudden jerks
    private float nextTwitch, twitchEnd;
    private final float[] twitch = new float[7];
    private float freezeUntil;

    public HoundAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
    }

    public static HoundAnimator of(Inkhound hound, HoundMesh mesh) {
        if (hound.clientAnimation instanceof HoundAnimator a && a.mesh == mesh) return a;
        HoundAnimator made = new HoundAnimator(mesh);
        hound.clientAnimation = made;
        return made;
    }

    public void update(Inkhound hound, float partial) {
        float time = hound.tickCount + partial;
        double x = Mth.lerp(partial, hound.xo, hound.getX()), z = Mth.lerp(partial, hound.zo, hound.getZ());
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = hound.state();
            stateStart = time - 100;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 2);
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * (1 - (float) Math.exp(-dt * 0.45f));

        State now = hound.state();
        boolean dead = hound.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            stateStart = time;
            dying = dead;
        }
        boolean calm = !dead && (state == State.ROAM || state == State.SEARCH || state == State.STALK || state == State.STARE);

        // Broken film: now and then it holds a frame, then catches up.
        if (calm && time > freezeUntil + 30 && random.nextInt(260) == 0) freezeUntil = time + 2 + random.nextInt(4);
        if (time < freezeUntil) {
            lag += dt;
            return;
        }
        float step = dt + lag;
        lag = 0;

        float t = time - stateStart;
        float wantRun = state == State.CHASE || state == State.POUNCE || state == State.BITE ? 1 : speed > 0.24f ? 1 : 0;
        run += (wantRun - run) * (1 - (float) Math.exp(-step * 0.3f));
        stalkPhase += moved / mesh.clips.get("stalk").distance();
        runPhase += moved / mesh.clips.get("run").distance();
        idlePhase += step / 20f / mesh.clips.get("idle").seconds();

        if (dead) pose.clip("death", (hound.deathTime + partial) / 20f / mesh.clips.get("death").seconds(), 1);
        else if (state == State.SCREAM) pose.clip("scream", t / 20f / mesh.clips.get("scream").seconds(), 1);
        else if (state == State.POUNCE) pose.clip("pounce", t / 20f / mesh.clips.get("pounce").seconds(), 1);
        else if (state == State.MAUL) pose.clip("maul", t / 20f / mesh.clips.get("maul").seconds(), 1);
        else {
            pose.clip("idle", idlePhase, 1);
            float moving = Mth.clamp(speed / 0.05f, 0, 1);
            pose.clip("stalk", stalkPhase, moving);
            pose.clip("run", runPhase, run * Mth.clamp((speed - 0.08f) / 0.1f, 0, 1));
            if (state == State.BITE) pose.clip("bite", t / 20f / mesh.clips.get("bite").seconds(), Mth.clamp(t / 1.5f, 0, 1));
        }
        if (fade < 1) {
            fade = Math.min(1, fade + step / (dead ? 2.5f : state == State.MAUL ? 2f : 4f));
            float k = fade * fade * (3 - 2 * fade);
            HoundPose target = new HoundPose(mesh);
            target.set(pose);
            pose.set(from);
            pose.blend(target, k);
        }

        if (!dead) {
            float flinch = hound.clientFlinchAge + partial;
            float length = mesh.clips.get("flinch").seconds() * 20f;
            if (flinch < length && state != State.POUNCE) {
                float k = Mth.sin((float) Math.PI * Math.min(1, flinch / length + 0.12f));
                pose.clip("flinch", flinch / length, 0.85f * k);
            }
            if (state != State.MAUL && state != State.SCREAM) {
                float yaw = Mth.wrapDegrees(Mth.rotLerp(partial, hound.yHeadRotO, hound.yHeadRot) - Mth.rotLerp(partial, hound.yBodyRotO, hound.yBodyRot));
                yaw = -Mth.clamp(yaw, -70, 70);
                float pitch = Mth.clamp(Mth.lerp(partial, hound.xRotO, hound.getXRot()), -40, 40);
                pose.turn("neck1", pitch * 0.2f, yaw * 0.25f, 0);
                pose.turn("neck2", pitch * 0.3f, yaw * 0.35f, 0);
                pose.turn("head", pitch * 0.4f, yaw * 0.4f, 0);
            }
            if (state == State.STARE) { // the head slowly tips over while it looks at you
                float tilt = Mth.clamp((t - 8) / 40f, 0, 1);
                pose.turn("head", 0, 0, 62 * tilt * tilt);
                pose.turn("neck2", 0, 0, 24 * tilt);
            }
            if (calm) twitch(time);
        }
        if (hound.clientSpeakTicks > 0) {
            float open = Math.abs(Mth.sin(time * 0.9f)) * (0.5f + 0.5f * Mth.sin(time * 0.37f + 1));
            pose.turn("facejaw", 30 * open, 0, 0);
            pose.turn("jaw", 3 * open, 0, 0);
        }
        limp(hound, time);
        pose.solve();
    }

    private void twitch(float time) {
        if (time > nextTwitch) {
            twitchEnd = time + 1.5f + random.nextFloat() * 5;
            nextTwitch = twitchEnd + (random.nextInt(3) == 0 ? 2 : 25 + random.nextInt(150));
            for (int i = 0; i < 6; i++) twitch[i] = (random.nextFloat() - 0.5f) * 2;
            twitch[6] = random.nextInt(4);
        }
        if (time < twitchEnd) {
            float shake = Mth.sin(time * 9) * 5;
            pose.turn("head", twitch[0] * 22 + shake, twitch[1] * 30, twitch[2] * 55);
            pose.turn("neck2", twitch[3] * 12, twitch[4] * 28, 0);
            pose.turn("jaw", 14 * Math.abs(twitch[5]), 0, 0);
            pose.turn(LEGS[(int) twitch[6]], twitch[5] * 9 + shake, 0, 0);
            pose.turn("ear_l", shake * 3, 0, 0);
        }
    }

    /** Missing legs: the body drops towards the gap and lurches. */
    private void limp(Inkhound hound, float time) {
        if (hound.legsLost() == 0 || hound.deathTime > 0) return;
        float lurch = Math.abs(Mth.sin((float) Math.PI * 2 * (run > 0.5f ? runPhase : stalkPhase)));
        for (int leg = 0; leg < 4; leg++) {
            if (!hound.isSevered(leg)) continue;
            float side = leg % 2 == 0 ? 1 : -1;
            pose.turn("root", (leg < 2 ? 5 : -5) + lurch * (leg < 2 ? 4 : -4), 0, -side * (3 + 4 * lurch));
            pose.root.y -= 0.05f + 0.04f * lurch;
            pose.turn(LEGS[leg], -12 + 10 * Mth.sin(time * 1.3f + leg), 0, 0);
        }
    }
}
