package com.halcyon.client;

import com.halcyon.entity.Echo;
import com.halcyon.entity.Echo.State;
import net.minecraft.util.Mth;

/** Blends the clips for one Echo, turns its ears, and stretches the wing skin between its fingers. */
public final class EchoAnimator {
    // The same layout as echo_rig.py: seven rays of points on each side, and five sheets of skin between them.
    private static final int NV = 16, NS = 8, RAYS = 7, SHEETS = 5, RAY_SIDE = RAYS * (NV + 1), SKIN_SIDE = SHEETS * (NS + 1) * (NV + 1);
    private static final int[][] BETWEEN = {{0, 1}, {2, 3}, {3, 4}, {4, 5}, {5, 6}};
    private static final float[] SCALLOP = {0, 0.17f, 0.17f, 0.10f, 0.08f};
    private static final float PULL = 0.18f;

    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from;
    private float lastTime = -1;
    private double lastX, lastZ;
    private float speed, stride, idle, beat, stateStart, fade = 1, clock, tremble;
    private State state;
    private boolean dying, grounded;

    private EchoAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
    }

    public static EchoAnimator of(Echo echo, HoundMesh mesh) {
        if (echo.clientAnimation instanceof EchoAnimator a && a.mesh == mesh) return a;
        EchoAnimator made = new EchoAnimator(mesh);
        echo.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private float seconds(String clip) {
        return mesh.clips.get(clip).seconds() * 20f;
    }

    public void update(Echo echo, float partial) {
        float time = echo.tickCount + partial;
        double x = Mth.lerp(partial, echo.xo, echo.getX()), z = Mth.lerp(partial, echo.zo, echo.getZ());
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = echo.state();
            stateStart = echo.isNoAi() ? time : time - 100;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 1.5);
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * ease(0.35f, dt);
        State now = echo.state();
        boolean dead = echo.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            stateStart = time;
            dying = dead;
        }
        float t = time - stateStart, run = Mth.clamp((speed - 0.15f) / 0.08f, 0, 1);
        stride += moved / Mth.lerp(run, mesh.clips.get("crawl").distance(), mesh.clips.get("gallop").distance());
        idle += dt / seconds("idle");
        beat += dt / seconds("fly");
        boolean air = !dead && (state == State.SWOOP || state == State.CARRY || state == State.DROP);
        grounded = dead || !air && state != State.ROOST;
        if (dead) pose.clip("death", (echo.deathTime + partial) / seconds("death"), 1);
        else switch (state) {
            case ROOST -> pose.clip("roost", t / seconds("roost"), 1);
            case DROP -> pose.clip("swoop", t / seconds("swoop"), 1);
            case SCREECH -> pose.clip("screech", echo.isNoAi() ? 0.5f + 0.1f * Mth.sin(t) : t / seconds("screech"), 1);
            case RAKE -> pose.clip("rake", echo.isNoAi() ? 0.36f : t / seconds("rake"), 1);
            case DEAF -> pose.clip("deaf", t / seconds("deaf"), 1);
            case CARRY -> pose.clip("carry", beat * seconds("fly") / seconds("carry"), 1);
            case SWOOP -> {
                pose.clip("fly", beat, 1);
                pose.clip("swoop", t / seconds("swoop"), SeeperAnimator.smooth((t - 12) / 6f));
            }
            default -> {
                pose.clip("idle", idle, 1);
                pose.clip("crawl", stride, Mth.clamp(speed / 0.035f, 0, 1));
                pose.clip("gallop", stride, run);
            }
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (state == State.RAKE || state == State.SCREECH ? 2.5f : 6f));
            HoundPose target = new HoundPose(mesh);
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        float flinch = echo.clientFlinchAge + partial, length = seconds("flinch");
        if (grounded && !dead && state != State.SCREECH && state != State.DEAF && flinch < length)
            pose.clip("flinch", flinch / length, 0.8f * Mth.sin((float) Math.PI * Math.min(1, flinch / length + 0.1f)));
        clock += dt;
        if (!dead && state != State.ROOST && state != State.DEAF && state != State.SCREECH) {
            float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, echo.yHeadRotO, echo.yHeadRot) - Mth.rotLerp(partial, echo.yBodyRotO, echo.yBodyRot)), -60, 60);
            pose.turn("neck", 0, yaw * 0.4f, 0);
            pose.turn("head", 0, yaw * 0.6f, 0);
        }
        if (state == State.LISTEN && !dead) { // perfectly still but for the ears, each on its own, in jerks
            float in = Mth.clamp(t / 8f, 0, 1);
            pose.turn("head", -10 * in, 0, 22 * in * Mth.sin((int) (clock / 23) * 2.4f));
            pose.turn("ear1_l", 0, 34 * in * Mth.sin((int) (clock / 5) * 1.9f), 0);
            pose.turn("ear1_r", 0, 34 * in * Mth.sin((int) (clock / 7) * 2.7f + 1), 0);
            if (t > 17 && t < 27) pose.turn("jaw", 9 + 9 * Mth.sin(t * 3.1f), 0, 0); // clicking
        }
        pose.solve();
        tremble += ((dead ? 0 : state == State.SCREECH ? 0.030f : air ? 0.022f : 0.003f + 0.02f * Math.min(speed, 0.4f)) - tremble) * ease(0.4f, dt);
    }

    private final float[][] ray = new float[RAYS * 2][(NV + 1) * 3];
    private static final float[] A = new float[3], B = new float[3];

    private void readRays(float[] v, int first) {
        for (int r = 0; r < RAYS * 2; r++)
            for (int j = 0; j <= NV; j++) System.arraycopy(v, (first + r * (NV + 1) + j) * 6, ray[r], j * 3, 3);
        for (int side = 0; side < 2; side++) { // the skin behind the elbow ends halfway between the last finger and the ankle
            float[] d5 = ray[side * RAYS + 4], elbow = ray[side * RAYS + 5], body = ray[side * RAYS + 6];
            for (int k = 0; k < 3; k++) {
                float e = elbow[k], mid = (d5[NV * 3 + k] + body[NV * 3 + k]) / 2, tip = mid + (e - mid) * PULL;
                for (int j = 0; j <= NV; j++) elbow[j * 3 + k] = Mth.lerp(j / (float) NV, e, tip);
            }
        }
    }

    private static void at(float[] ray, int j, float f, float[] out) {
        for (int k = 0; k < 3; k++) out[k] = Mth.lerp(f, ray[j * 3 + k], ray[j * 3 + 3 + k]);
    }

    /** How far apart the rays are with the wings wide open, from the mesh as it is at rest. */
    static float[] widths(HoundMesh mesh, float[] v) {
        EchoAnimator a = new EchoAnimator(mesh);
        a.readRays(v, mesh.groups.get("rays")[0]);
        float[] w = new float[SHEETS * NV];
        for (int s = 0; s < SHEETS; s++)
            for (int j = 0; j < NV; j++) {
                float[] p = a.ray[BETWEEN[s][0]], q = a.ray[BETWEEN[s][1]];
                w[s * NV + j] = Mth.sqrt(Mth.square(p[j * 3] - q[j * 3]) + Mth.square(p[j * 3 + 1] - q[j * 3 + 1]) + Mth.square(p[j * 3 + 2] - q[j * 3 + 2]));
            }
        return w;
    }

    /** Puts every point of the wing skin between the two rays it hangs from. Skin with nothing to stretch it sags in folds. */
    public void stretch(float[] v, float[] widths) {
        readRays(v, mesh.groups.get("rays")[0]);
        int first = Integer.MAX_VALUE;
        for (int i : mesh.groups.get("wing_l")) first = Math.min(first, i);
        for (int side = 0; side < 2; side++)
            for (int s = 0; s < SHEETS; s++) {
                float[] p = ray[side * RAYS + BETWEEN[s][0]], q = ray[side * RAYS + BETWEEN[s][1]];
                int sheet = first + side * SKIN_SIDE + s * (NS + 1) * (NV + 1);
                for (int i = 0; i <= NS; i++) {
                    float u = i / (float) NS, bow = Mth.sin((float) Math.PI * u), hang = bow * (1 + 0.35f * Mth.sin((float) Math.PI * u * 4 + s)), end = NV * (1 - SCALLOP[s] * bow);
                    for (int k = 0; k <= NV; k++) {
                        float along = k / (float) NV, w = along * end;
                        int j = Math.min((int) w, NV - 1), o = (sheet + i * (NV + 1) + k) * 6;
                        at(p, j, w - j, A);
                        at(q, j, w - j, B);
                        float dx = A[0] - B[0], dy = A[1] - B[1], dz = A[2] - B[2];
                        float loose = Math.max(0, widths[s * NV + j] - Mth.sqrt(dx * dx + dy * dy + dz * dz));
                        float wave = tremble * bow * (0.3f + along) * (Mth.sin(clock * 1.5f + along * 7 + s * 2 + side) + 0.5f * Mth.sin(clock * 2.7f + u * 9));
                        v[o] = Mth.lerp(u, A[0], B[0]);
                        v[o + 1] = Mth.lerp(u, A[1], B[1]) - Math.min(loose * 0.42f, 0.34f) * hang + wave;
                        v[o + 2] = Mth.lerp(u, A[2], B[2]);
                        if (grounded) v[o + 1] = Math.max(v[o + 1], 0.02f);
                    }
                }
                for (int i = 0; i <= NS; i++)
                    for (int k = 0; k <= NV; k++) {
                        int o = (sheet + i * (NV + 1) + k) * 6;
                        int i0 = (sheet + Math.max(i - 1, 0) * (NV + 1) + k) * 6, i1 = (sheet + Math.min(i + 1, NS) * (NV + 1) + k) * 6;
                        int k0 = (sheet + i * (NV + 1) + Math.max(k - 1, 0)) * 6, k1 = (sheet + i * (NV + 1) + Math.min(k + 1, NV)) * 6;
                        float ax = v[i1] - v[i0], ay = v[i1 + 1] - v[i0 + 1], az = v[i1 + 2] - v[i0 + 2], bx = v[k1] - v[k0], by = v[k1 + 1] - v[k0 + 1], bz = v[k1 + 2] - v[k0 + 2];
                        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                        if (len < 1e-7f) {
                            nx = nz = 0;
                            ny = len = 1;
                        }
                        v[o + 3] = nx / len;
                        v[o + 4] = ny / len;
                        v[o + 5] = nz / len;
                    }
            }
    }
}
