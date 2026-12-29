package com.halcyon.client;

import com.halcyon.entity.Moth;
import com.halcyon.entity.Moth.State;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Blends the clips for one Moth, and works out how much of it is there and which way up it is. */
public final class MothAnimator {
    private static final float HEIGHT = 2.0f;
    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from;
    private final int chest;
    private float lastTime = -1;
    private double lastX, lastZ;
    private float speed, beat, idle, stateStart, fade = 1, clock, tremble;
    private State state;
    private boolean dying;

    /** 1 all of it, 0 gone. */
    public float there = 1;
    /** 1 hanging by its feet. */
    public float over;

    private MothAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        chest = mesh.bone.get("chest");
    }

    public static MothAnimator of(Moth moth, HoundMesh mesh) {
        if (moth.clientAnimation instanceof MothAnimator a && a.mesh == mesh) return a;
        MothAnimator made = new MothAnimator(mesh);
        moth.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private float seconds(String clip) {
        return mesh.clips.get(clip).seconds() * 20f;
    }

    public void update(Moth moth, float partial) {
        float time = moth.tickCount + partial;
        double x = Mth.lerp(partial, moth.xo, moth.getX()), z = Mth.lerp(partial, moth.zo, moth.getZ());
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = moth.state();
            stateStart = time - 100;
            over = state == State.ROOST ? 1 : 0;
            there = state == State.GONE ? 0 : 1;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 1);
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * ease(0.3f, dt);

        State now = moth.state();
        boolean dead = moth.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            stateStart = time;
            dying = dead;
        }
        float t = time - stateStart, died = moth.deathTime + partial;
        idle += dt / seconds("idle");
        beat += dt / seconds("drift") * (0.75f + Math.min(speed, 0.4f) * 2.2f);
        if (dead) pose.clip("death", died / seconds("death"), 1);
        else switch (state) {
            case ROOST -> pose.clip("roost", idle, 1);
            case DROP -> pose.clip("drift", beat, 1);
            case HUG -> pose.clip("hug", t / seconds("hug"), 1);
            case HOLD -> pose.clip("hold", t / seconds("hold"), 1);
            case VEIL -> pose.clip("veil", t / seconds("veil"), 1);
            default -> {
                pose.clip("idle", idle, 1);
                pose.clip("drift", beat, Mth.clamp(speed / 0.06f, 0, 1));
            }
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (state == State.HUG ? 3f : 7f));
            HoundPose target = new HoundPose(mesh);
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        float flinch = moth.clientFlinchAge + partial, length = seconds("flinch");
        if (!dead && state != State.HOLD && flinch < length) pose.clip("flinch", flinch / length, 0.75f * Mth.sin((float) Math.PI * Math.min(1, flinch / length + 0.1f)));
        if (!dead && state != State.HOLD && state != State.HUG && state != State.ROOST) {
            float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, moth.yHeadRotO, moth.yHeadRot) - Mth.rotLerp(partial, moth.yBodyRotO, moth.yBodyRot)), -70, 70);
            float pitch = Mth.clamp(Mth.lerp(partial, moth.xRotO, moth.getXRot()), -35, 35);
            pose.turn("neck", pitch * 0.3f, yaw * 0.35f, 0);
            pose.turn("head", pitch * 0.6f, yaw * 0.6f, state == State.STILL ? 14 * Mth.clamp((t - 20) / 50f, 0, 1) : 0); // it wonders about you
        }
        pose.solve();

        clock += dt;
        float shake = dead ? 0 : state == State.VEIL ? 0.035f : state == State.HOLD ? 0.008f : 0.004f + Math.min(speed, 0.3f) * 0.07f;
        tremble += (shake - tremble) * ease(0.4f, dt);
        over += ((state == State.ROOST ? 1 : 0) - over) * ease(0.28f, dt);
        if (dead) there = 1 - SeeperAnimator.smooth((died - 70) / 46f);
        else if (state == State.VEIL) there = Math.min(there, 1 - SeeperAnimator.smooth((t - 6) / 13f));
        else if (state == State.GONE) there = 0;
        else there = Math.min(1, there + dt / 22f);
    }

    /** Lets the wings tremble towards their edges, then turns the whole of it over if it hangs. Still in its own space. */
    public void deform(float[] v, int[] wings, boolean[] done) {
        Vector3f c = pose.globalPosition[chest];
        for (int i : wings) {
            if (done[i]) continue;
            done[i] = true;
            int s = i * 6;
            float x = v[s], y = v[s + 1], z = v[s + 2], dx = x - c.x, dy = y - c.y, dz = z - c.z;
            float far = Mth.sqrt(dx * dx + dy * dy + dz * dz), k = tremble * Mth.clamp(far - 0.15f, 0, 1);
            float h = (Mth.sin(far * 11 - clock * 0.9f + (x > 0 ? 0 : 2)) + 0.5f * Mth.sin(y * 17 + clock * 1.7f)) * k;
            v[s] = x + v[s + 3] * h;
            v[s + 1] = y + v[s + 4] * h;
            v[s + 2] = z + v[s + 5] * h;
        }
        if (over < 0.004f) return;
        float turn = over * (float) Math.PI, sin = Mth.sin(turn), cos = Mth.cos(turn), mid = HEIGHT / 2;
        for (int s = 0; s < v.length; s += 6) {
            float y = v[s + 1] - mid, z = v[s + 2], ny = v[s + 4], nz = v[s + 5];
            v[s + 1] = mid + y * cos - z * sin;
            v[s + 2] = y * sin + z * cos;
            v[s + 4] = ny * cos - nz * sin;
            v[s + 5] = ny * sin + nz * cos;
        }
    }
}
