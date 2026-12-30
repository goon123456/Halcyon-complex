package com.halcyon.client;

import com.halcyon.entity.Viper;
import com.halcyon.entity.Viper.State;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lays one Viper out along a curve every frame. There are no clips. The front is lifted off the ground to where the state
 * wants the neck, and the rest follows the very track the front has gone along, or gathers into a coil when it stops,
 * or winds around someone. All of it is in blocks from where the Viper stands, along the world's axes.
 */
public final class ViperAnimator {
    // The same as viper_rig.py
    private static final int SPINES = 44;
    private static final float STEP = 0.15f;
    private static final float[] AT = {0, .10f, .25f, .50f, .80f, 1.05f, 1.30f, 1.60f, 1.95f, 2.25f, 2.60f, 3.30f, 4.30f, 5.40f, 6.20f, 6.60f};
    private static final float[] THICK = {.058f, .064f, .100f, .132f, .118f, .094f, .128f, .130f, .116f, .104f, .108f, .126f, .112f, .076f, .038f, .010f};
    private static final int TRACK = 220, LIFTED = 28, GROUND = 110;
    private static final float GRAIN = 0.08f;

    private final HoundMesh mesh;
    public final HoundPose pose;
    private final int[] parent;

    /** Where it has been: x, y, z in the world, newest first, and how far it had come by then. */
    private final double[][] track = new double[TRACK][4];
    private int tracked;
    private double come;
    private float lastTime = -1;
    private double lastX, lastY, lastZ;

    private State state;
    private float stateStart, clock, up, ahead, tilt, hood, gape, coil, coilYaw, wrap, bitten, death, tongue, speed, rest;
    private float look, lookDown;
    /** How far into crushing someone it is, in ticks, and 0 to 1 for being round all of them. */
    private float crush, throttle;

    // One curve from the neck to the tail: position, which way its back is, and how far along
    private final Vector3f[] line = vectors(LIFTED + GROUND + 1), back = vectors(LIFTED + GROUND + 1);
    private final Vector3f[] ground = vectors(GROUND + 1);
    private final Vector3f[] at = vectors(SPINES), spineBack = vectors(SPINES);

    private ViperAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        parent = mesh.parent;
    }

    private static Vector3f[] vectors(int n) {
        Vector3f[] v = new Vector3f[n];
        for (int i = 0; i < n; i++) v[i] = new Vector3f();
        return v;
    }

    public static ViperAnimator of(Viper viper, HoundMesh mesh) {
        if (viper.clientAnimation instanceof ViperAnimator a && a.mesh == mesh) return a;
        ViperAnimator made = new ViperAnimator(mesh);
        viper.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float thick(float s) {
        for (int i = 1; i < AT.length; i++) if (s <= AT[i]) return Mth.lerp((s - AT[i - 1]) / (AT[i] - AT[i - 1]), THICK[i - 1], THICK[i]);
        return THICK[THICK.length - 1];
    }

    public void update(Viper viper, float partial) {
        float time = viper.tickCount + partial, yaw = Mth.rotLerp(partial, viper.yBodyRotO, viper.yBodyRot) * Mth.DEG_TO_RAD;
        double x = Mth.lerp(partial, viper.xOld, viper.getX()), y = Mth.lerp(partial, viper.yOld, viper.getY()), z = Mth.lerp(partial, viper.zOld, viper.getZ());
        State now = viper.state();
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw); // ahead
        boolean first = lastTime < 0, posed = viper.isNoAi();
        if (!first && Mth.square(x - lastX) + Mth.square(y - lastY) + Mth.square(z - lastZ) > 9) { // put somewhere else: bring all of it
            for (int i = 0; i < tracked; i++) {
                track[i][0] += x - lastX;
                track[i][1] += y - lastY;
                track[i][2] += z - lastZ;
            }
            lastX = x;
            lastY = y;
            lastZ = z;
        }
        if (first) {
            lastTime = time;
            lastX = x;
            lastY = y;
            lastZ = z;
            state = now;
            stateStart = time;
            come = 0;
            for (int i = 0; i < TRACK - 1; i++) track[i] = new double[] {x - fx * (i + 1) * 0.07, y, z - fz * (i + 1) * 0.07, -(i + 1) * 0.07};
            tracked = TRACK - 1;
            coil = now == State.STRIKE || now == State.STALK || now == State.ROAM ? 0 : 1;
            coilYaw = yaw;
            up = now.up;
            ahead = now.ahead;
            tilt = now.tilt;
            hood = now.hood;
            gape = now.gape;
            wrap = now == State.SQUEEZE ? 1 : 0;
        }
        float dt = Mth.clamp(time - lastTime, 0, 4);
        lastTime = time;
        clock += dt;
        float moved = (float) Math.sqrt(Mth.square(x - lastX) + Mth.square(z - lastZ));
        lastX = x;
        lastY = y;
        lastZ = z;
        come += moved;
        if (Math.hypot(x - track[0][0], z - track[0][2]) > 0.06) {
            double[] spare = track[TRACK - 1];
            System.arraycopy(track, 0, track, 1, TRACK - 1);
            track[0] = spare;
            spare[0] = x;
            spare[1] = y;
            spare[2] = z;
            spare[3] = come;
            tracked = Math.min(tracked + 1, TRACK);
        }
        if (dt > 0) {
            speed += (moved / dt - speed) * ease(0.3f, dt);
            Level level = viper.level();
            for (int i = 0; i < tracked; i++) { // what it leaves in the air comes down
                double[] p = track[i];
                if (come - p[3] > 7) break;
                p[1] = Math.max(floor(level, p[0], p[1], p[2]), p[1] - 0.45 * dt);
            }
        }
        if (now != state) {
            state = now;
            stateStart = time;
        }
        float t = time - stateStart;
        boolean dead = viper.deathTime > 0;

        // ---- how it holds itself
        float quick = state == State.STRIKE ? 1.1f : state == State.HOLD || state == State.STUNNED ? 0.6f : state == State.DRAW ? 0.22f : 0.16f, k = ease(quick, dt), room = viper.neckHeight();
        rest = moved / Math.max(dt, 0.001f) < 0.012f ? rest + dt : 0;
        death += ((dead ? 1 : 0) - death) * ease(0.10f, dt);
        up += ((dead ? 0.10f : room) - up) * k;
        ahead += ((dead ? 0.7f : state.ahead) - ahead) * k;
        tilt += ((dead ? -4 : state.tilt) - tilt) * k;
        hood += ((dead ? 0.55f : state.hood) - hood) * ease(state == State.REAR ? 0.28f : quick * 0.8f, dt);
        gape += ((dead ? 0.6f : state.gape) - gape) * ease(state == State.STRIKE ? 0.9f : 0.35f, dt);
        bitten += ((state == State.HOLD ? 1 : 0) - bitten) * ease(0.5f, dt);
        wrap += Mth.clamp((state == State.SQUEEZE && !dead ? 1 : 0) - wrap, -0.055f * dt, 0.055f * dt);
        LastMoments.Scene scene = LastMoments.with(viper);
        if (scene != null) crush = scene.time(partial);
        throttle += ((scene != null ? 1 : 0) - throttle) * ease(0.22f, dt);
        if (coil <= 0.001f) coilYaw = yaw;
        boolean gather = !dead && state != State.STRIKE && state != State.STUNNED && state != State.HOLD && state != State.SQUEEZE && rest > 8;
        coil = gather ? Math.min(1, coil + dt / 30f) : Math.max(0, coil - moved / 1.3f);
        lay(x, y, z, yaw, t);
        solve(viper, yaw, t, partial, dead);
    }

    /** The top of whatever is under this point. */
    private static double floor(Level level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 0.6, z).mutable();
        for (int i = 0; i < 3; i++, pos.move(0, -1, 0)) {
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double top = pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top <= y + 0.65) return top;
        }
        return y - 2.5;
    }

    private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f();

    /** Finds where every joint of the spine is and which way its back faces. */
    private void lay(double x, double y, double z, float yaw, float t) {
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        // ---- on the ground: along its own track, swinging from side to side, or in a coil
        double px = x, py = y, pz = z, along = 0;
        int i = 0;
        for (int j = 0; j <= GROUND; j++) {
            float s = j * GRAIN;
            while (i < tracked) {
                double seg = Math.sqrt(Mth.square(track[i][0] - px) + Mth.square(track[i][1] - py) + Mth.square(track[i][2] - pz));
                if (along + seg >= s) break;
                along += seg;
                px = track[i][0];
                py = track[i][1];
                pz = track[i][2];
                i++;
            }
            float gx, gy, gz, tx = fx, tz = fz;
            if (i < tracked) {
                double dx = px - track[i][0], dy = py - track[i][1], dz = pz - track[i][2], seg = Math.sqrt(dx * dx + dy * dy + dz * dz), u = seg < 1e-6 ? 0 : (s - along) / seg;
                gx = (float) (px - dx * u - x);
                gy = (float) (py - dy * u - y);
                gz = (float) (pz - dz * u - z);
                int far = Math.min(i + 5, tracked - 1), near = Math.max(i - 5, 0); // its heading here, without the jitter
                double hx = track[near][0] - track[far][0], hz = track[near][2] - track[far][2], h = Math.hypot(hx, hz);
                if (h > 1e-4) {
                    tx = (float) (hx / h);
                    tz = (float) (hz / h);
                }
            } else {
                gx = (float) (px - x) - fx * (float) (s - along);
                gy = (float) (py - y);
                gz = (float) (pz - z) - fz * (float) (s - along);
            }
            // The waves stay where they are on the ground, and the body slides through them.
            float swing = 0.21f * smooth(s / 0.9f) * smooth(1.6f - s / 7f) * Mth.sin((float) ((come - s) * 3.5));
            ground[j].set(gx + tz * swing, gy, gz - tx * swing);
            if (coil > 0) {
                float r = 0.27f; // a flat coil that starts under its front and widens
                float turn = (-r + Mth.sqrt(r * r + 2 * 0.0414f * s)) / 0.0414f;
                r += 0.0414f * turn;
                float cx = Mth.cos(coilYaw), cz = Mth.sin(coilYaw), bx = Mth.sin(coilYaw), bz = -Mth.cos(coilYaw); // to its left, and behind it
                float l = 0.27f - r * Mth.cos(turn), q = r * Mth.sin(turn), w = smooth(coil * 1.5f - s / 14f);
                ground[j].lerp(a.set(cx * l + bx * q, 0.0f, cz * l + bz * q), w);
            }
        }
        // ---- the lifted part, from the neck down
        float tip = tilt * Mth.DEG_TO_RAD, sway = hood * (1 - gape) * (1 - death);
        float side = (0.10f * Mth.sin(clock * 0.055f) + 0.03f * Mth.sin(clock * 0.13f)) * sway + 0.02f * Mth.sin(clock * 0.09f), bob = 0.018f * Mth.sin(clock * 0.10f);
        float lx = fz, lz = -fx; // to its left
        Vector3f neck = c.set(fx * ahead + lx * side, up + bob, fz * ahead + lz * side), aim = d.set(fx * Mth.cos(tip), Mth.sin(tip), fz * Mth.cos(tip));
        Vector3f heading = a.set(ground[0]).sub(ground[4]).normalize();
        float reach = neck.length(), baseUp = 0.10f, c0 = 0.20f + 0.18f * reach, c1 = 0.16f + 0.22f * reach;
        float tight = Math.max(0, -(neck.x * heading.x + neck.z * heading.z)) * 0.6f;
        c0 = Math.max(0.12f, c0 - tight);
        for (int j = 0; j <= LIFTED; j++) {
            float u = 1 - j / (float) LIFTED, v = 1 - u; // 1 at the neck
            float w0 = v * v * v, w1 = 3 * v * v * u, w2 = 3 * v * u * u, w3 = u * u * u;
            line[j].set(heading.x * c0 * w1 + (neck.x - aim.x * c1) * w2 + neck.x * w3,
                    baseUp * w0 + (baseUp + heading.y * c0) * w1 + (neck.y - aim.y * c1) * w2 + neck.y * w3,
                    heading.z * c0 * w1 + (neck.z - aim.z * c1) * w2 + neck.z * w3);
            float g = smooth(u * 1.5f);
            back[j].set(-fx * Mth.sin(tip) * g, Mth.lerp(g, 1, Mth.cos(tip)), -fz * Mth.sin(tip) * g);
            if (g > 0.2f && tip > 0.6f) back[j].add(-fx * 0.35f * g, 0, -fz * 0.35f * g);
        }
        float s = 0;
        for (int j = 1; j <= LIFTED; j++) s += line[j].distance(line[j - 1]);
        for (int j = 1; j <= GROUND; j++) {
            line[LIFTED + j].set(ground[j]);
            line[LIFTED + j].y += thick(Math.min(s + j * GRAIN, 6.6f)) * 0.88f;
            back[LIFTED + j].set(0, 1, 0);
        }
        // ---- a joint every STEP along all that
        int m = 0;
        float gone = 0, seg = line[1].distance(line[0]);
        for (int n = 0; n < SPINES; n++) {
            float want = n * STEP;
            while (gone + seg < want && m < line.length - 2) {
                gone += seg;
                m++;
                seg = line[m + 1].distance(line[m]);
            }
            float u = seg < 1e-6f ? 0 : Math.min(1.5f, (want - gone) / seg);
            line[m].lerp(line[m + 1], u, at[n]);
            back[m].lerp(back[m + 1], Math.min(u, 1), spineBack[n]);
        }
        if (wrap > 0) around(fx, fz);
        for (int n = 1; n < SPINES; n++) { // it never stretches, whatever it is in the middle of
            a.set(at[n]).sub(at[n - 1]);
            float len = a.length();
            if (len > 1e-4f && (wrap > 0 || coil > 0 && coil < 1)) at[n].set(at[n - 1]).add(a.mul(STEP / len));
        }
        if (death > 0.01f) for (int n = 1; n < SPINES; n++) { // the last of it goes on for a while
            float dying = death * (1 - smooth(t / 70f)) * 0.09f;
            at[n].x += dying * Mth.sin(clock * 0.45f + n * 0.5f);
            at[n].z += dying * Mth.sin(clock * 0.38f + n * 0.43f + 1);
        }
    }

    /** Twice around whoever stands in front of it, from their face to the ground. */
    private void around(float fx, float fz) {
        float lx = fz, lz = -fx, mid = (float) Viper.WRAPPED, start = 0.75f, breath = 0.02f * Mth.sin(clock * 0.22f);
        // killing someone, it is round all of them, and the tighter it gets the more often it goes round
        float neck = 1.36f + LastMoments.Scene.lifted(crush), ring = Mth.lerp(LastMoments.Scene.crush(crush), 0.45f, 0.33f) - 0.012f * LastMoments.Scene.squeeze(crush), falls = (neck - 0.50f) * ring / (SPINES * STEP - start);
        for (int n = 0; n < SPINES; n++) {
            float s = n * STEP, w = smooth(wrap * 2.2f - (1 - n / (float) SPINES) * 1.2f), h, f, l, bx, by, bz;
            if (s < start) { // down from the head, past their shoulder
                float u = s / start;
                f = Mth.lerp(u, -0.06f, mid - Mth.lerp(throttle, 0.44f, ring * 0.81f));
                l = 0.30f * Mth.sin(u * 1.5f) * u;
                h = Mth.lerp(u * u, 1.70f + (neck - 1.24f) * throttle, Mth.lerp(throttle, 1.20f, neck));
                bx = -fx;
                by = 0.4f;
                bz = -fz;
            } else {
                float turn = Math.min((s - start) / 0.445f, 10.6f), out = Math.max(0, s - start - 10.6f * 0.445f), r = 0.43f + breath + 0.02f * turn / 10;
                float ang = turn + 0.62f; // from in front of them round by their left
                f = mid - r * Mth.cos(ang) - out * 0.7f;
                l = r * Mth.sin(ang) + out * 0.7f;
                h = Math.max(thick(s) * 0.88f, 1.20f - 0.115f * turn);
                if (throttle > 0) {
                    float round = (s - start) / ring;
                    ang = Mth.lerp(throttle, turn, round) + 0.62f;
                    f = Mth.lerp(throttle, f, mid - ring * Mth.cos(ang));
                    l = Mth.lerp(throttle, l, ring * Mth.sin(ang));
                    h = Mth.lerp(throttle, h, neck - falls * round);
                }
                bx = (-fx * Mth.cos(ang) + lx * Mth.sin(ang));
                bz = (-fz * Mth.cos(ang) + lz * Mth.sin(ang));
                by = 0.35f;
            }
            at[n].lerp(a.set(fx * f + lx * l, h, fz * f + lz * l), w);
            spineBack[n].lerp(a.set(bx, by, bz), w);
        }
    }

    private final Matrix3f frame = new Matrix3f();
    private final Quaternionf q = new Quaternionf();

    private void turn(int bone, float pitch, float yaw, float roll) {
        pose.rotation[bone].rotationYXZ(yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    /** Laid back along the body first, then down around it. */
    private void rib(String bone, float back, float down) {
        pose.rotation[mesh.bone.get(bone)].rotationZ(down * Mth.DEG_TO_RAD).rotateY(back * Mth.DEG_TO_RAD);
    }

    private void solve(Viper viper, float yaw, float t, float partial, boolean dead) {
        for (int n = 0; n < SPINES; n++) {
            Vector3f ahead = a.set(at[Math.max(n - 1, 0)]).sub(at[Math.min(n + 1, SPINES - 1)]).normalize();
            Vector3f left = b.set(spineBack[n]).cross(ahead);
            if (left.lengthSquared() < 1e-6f) left.set(Mth.cos(yaw), 0, Mth.sin(yaw));
            left.normalize();
            Vector3f top = c.set(ahead).cross(left);
            frame.set(left, top, ahead);
            pose.globalRotation[n].setFromNormalized(frame);
            float roll = death * 150 * smooth(1 - Math.abs(n - 12) / 16f);
            if (roll > 0.5f) pose.globalRotation[n].rotateZ(roll * Mth.DEG_TO_RAD);
            pose.globalPosition[n].set(at[n]);
        }
        // ---- the head keeps level and on whoever it wants, whatever the neck does
        float turn = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, viper.yHeadRotO, viper.yHeadRot) - Mth.rotLerp(partial, viper.yBodyRotO, viper.yBodyRot)), -70, 70);
        look += (turn - look) * 0.3f;
        boolean limp = dead || state == State.STUNNED;
        float down = (state == State.SQUEEZE ? 6 : state == State.REAR ? 10 : state == State.DRAW ? 4 : state == State.STRIKE ? -24 : state == State.HOLD ? -8 : state == State.WAIT ? 4 : 2) + 2 * Mth.sin(clock * 0.08f);
        lookDown += (down - lookDown) * 0.25f;
        float jerk = Mth.sin(Mth.clamp((viper.clientFlinchAge + partial) / 9f, 0, 1) * Mth.PI) * (dead ? 0 : 1);
        int head = mesh.bone.get("head");
        Quaternionf held = pose.rotation[head].rotationYXZ(0, 0, 0);
        if (limp) held.rotateYXZ(0.35f, 0.1f, 1.1f * Math.min(1, t / 6));
        else {
            Quaternionf neckTurn = new Quaternionf(pose.globalRotation[0]).conjugate();
            q.rotationYXZ(-yaw - look * Mth.DEG_TO_RAD, (lookDown - 16 * jerk) * Mth.DEG_TO_RAD, (0.10f * Mth.sin(clock * 0.031f) * hood + 0.35f * jerk + 0.22f * bitten * Mth.sin(clock * 0.9f)));
            neckTurn.mul(q);
            held.slerp(neckTurn, 0.94f);
        }
        turn(mesh.bone.get("jaw"), -5 + 56 * gape + 1.5f * Mth.sin(clock * 0.1f), 0, 0);
        if (tongue <= 0 && !limp && gape < 0.3f && Mth.sin(clock * 0.21f) + Mth.sin(clock * 0.083f) > 1.55f) tongue = 1;
        tongue = Math.max(0, tongue - 0.02f);
        float lick = Mth.sin(tongue * Mth.PI);
        turn(mesh.bone.get("tongue1"), -8 * gape, 0, 0);
        turn(mesh.bone.get("tongue2"), 26 * lick * Mth.sin(clock * 1.7f), 6 * lick * Mth.sin(clock * 1.1f), 0);
        float flare = hood + 0.035f * hood * Mth.sin(clock * 0.16f);
        for (int m = -1; m <= 1; m += 2) {
            String s = m > 0 ? "_l" : "_r";
            turn(mesh.bone.get("jaw" + s), 0, 10 * gape * m, 5 * gape * m);
            turn(mesh.bone.get("fang" + s), 84 * (1 - smooth(gape * 2.6f)), 0, 0);
            for (int i = 0; i < 6; i++) {
                float shut = 1 - Mth.clamp(flare * 1.12f - 0.02f * i, 0, 1.05f), tremble = gape * hood * 2.5f * Mth.sin(clock * 2.6f + i);
                rib("hood" + i + "a" + s, 70 * shut * m, (-46 * shut + tremble) * m);
                rib("hood" + i + "b" + s, 9 * shut * m, (-22 * shut + tremble) * m);
            }
        }
        for (int i = SPINES; i < parent.length; i++) {
            int p = parent[i];
            pose.globalPosition[i].set(mesh.rest[i]).sub(mesh.rest[p]).rotate(pose.globalRotation[p]).add(pose.globalPosition[p]);
            pose.globalRotation[p].mul(pose.rotation[i], pose.globalRotation[i]);
        }
        int root = mesh.bone.get("tongue1"), end = mesh.bone.get("tongue2"); // kept in, but for when it tastes the air
        a.set(0, 0, -0.062f * (1 - lick)).rotate(pose.globalRotation[root]);
        pose.globalPosition[root].add(a);
        pose.globalPosition[end].add(a);
    }
}
