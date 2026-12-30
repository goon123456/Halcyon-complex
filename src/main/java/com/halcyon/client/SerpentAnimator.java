package com.halcyon.client;

import com.halcyon.entity.Ending;
import com.halcyon.entity.Serpent;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Swallower.State;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Lays the Anaconda or the Gullet out along a curve every frame, the way ViperAnimator does. The neck is wherever Serpent has
 * it; the rest of the Anaconda goes along its own track or gathers in a heap, and the rest of the Gullet goes down its hole.
 * Whoever is inside is a swelling that moves along it. All of it is in blocks from where it stands, along the world's axes.
 */
public final class SerpentAnimator {
    private static final int SPINES = 48, TRACK = 260, LIFTED = 28, GROUND = 110;
    private static final float GRAIN = 0.12f;
    // The same as snake.py: how thick it is that far from the neck
    private static final float[] SNAKE_AT = {0, .3f, .8f, 1.6f, 3.0f, 4.6f, 6.2f, 7.8f, 9.2f, 10.4f, 11.3f, 11.8f, 12.0f}, SNAKE = {.205f, .180f, .205f, .275f, .360f, .420f, .420f, .360f, .270f, .180f, .100f, .050f, .014f};
    private static final float[] WORM_AT = {0, .4f, 1.0f, 2.0f, 3.4f, 5.0f, 6.6f, 8.0f, 9.0f, 9.6f}, WORM = {.430f, .400f, .405f, .430f, .450f, .430f, .350f, .230f, .120f, .040f};
    private static final float COIL = 0.50f, WIDEN = 0.134f;

    private final HoundMesh mesh;
    final HoundPose pose;
    private final boolean rooted;
    private final float step;
    private final float[] at0, thick0;

    /** Where it has been: x, y, z in the world, newest first, and how far it had come by then. */
    private final double[][] track = new double[TRACK][4];
    private int tracked;
    private double come;
    private float lastTime = -1, clock, coil, coilYaw, rest, death, look, tongue;
    private double lastX, lastY, lastZ;
    private float lump, full, sway;

    private final Vector3f[] line = vectors(LIFTED + GROUND + 1), back = vectors(LIFTED + GROUND + 1), ground = vectors(GROUND + 1);
    private final Vector3f[] at = vectors(SPINES), spineBack = vectors(SPINES);
    private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f();
    private final Matrix3f frame = new Matrix3f();

    private SerpentAnimator(HoundMesh mesh, boolean rooted) {
        this.mesh = mesh;
        this.rooted = rooted;
        pose = new HoundPose(mesh);
        step = rooted ? 0.20f : 0.25f;
        at0 = rooted ? WORM_AT : SNAKE_AT;
        thick0 = rooted ? WORM : SNAKE;
    }

    private static Vector3f[] vectors(int n) {
        Vector3f[] v = new Vector3f[n];
        for (int i = 0; i < n; i++) v[i] = new Vector3f();
        return v;
    }

    static SerpentAnimator of(Serpent s, HoundMesh mesh) {
        if (s.clientAnimation instanceof SerpentAnimator a && a.mesh == mesh) return a;
        SerpentAnimator made = new SerpentAnimator(mesh, s.rooted());
        s.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private float thick(float s) {
        for (int i = 1; i < at0.length; i++) if (s <= at0[i]) return Mth.lerp(Math.max(0, s - at0[i - 1]) / (at0[i] - at0[i - 1]), thick0[i - 1], thick0[i]);
        return thick0[thick0.length - 1];
    }

    void update(Serpent s, float partial) {
        float time = s.tickCount + partial, yaw = Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot) * Mth.DEG_TO_RAD;
        double x = Mth.lerp(partial, s.xOld, s.getX()), y = Mth.lerp(partial, s.yOld, s.getY()), z = Mth.lerp(partial, s.zOld, s.getZ());
        State now = s.state();
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        boolean first = lastTime < 0, dead = s.deathTime > 0;
        if (!first && Mth.square(x - lastX) + Mth.square(y - lastY) + Mth.square(z - lastZ) > 9) for (int i = 0; i < tracked; i++) { // put somewhere else: bring all of it
            track[i][0] += x - lastX;
            track[i][1] += y - lastY;
            track[i][2] += z - lastZ;
        }
        if (first) {
            lastTime = time;
            for (int i = 0; i < TRACK; i++) track[i] = new double[] {x - fx * (i + 1) * 0.07, y, z - fz * (i + 1) * 0.07, -(i + 1) * 0.07};
            tracked = TRACK;
            coil = now == State.LURK || now == State.DIGEST ? 1 : 0;
            coilYaw = yaw;
            rest = coil * 100;
        }
        if (first || Mth.square(x - lastX) + Mth.square(y - lastY) + Mth.square(z - lastZ) > 9) {
            lastX = x;
            lastY = y;
            lastZ = z;
        }
        float dt = Mth.clamp(time - lastTime, 0, 4), moved = (float) Math.sqrt(Mth.square(x - lastX) + Mth.square(z - lastZ));
        lastTime = time;
        clock += dt;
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
        }
        if (dt > 0 && !rooted) for (int i = 0; i < tracked; i++) { // what it leaves in the air comes down; in water it floats
            double[] p = track[i];
            if (come - p[3] > 13) break;
            if (s.level().getFluidState(BlockPos.containing(p[0], p[1], p[2])).isEmpty()) p[1] = Math.max(floor(s.level(), p[0], p[1], p[2]), p[1] - 0.45 * dt);
        }
        rest = moved / Math.max(dt, 0.001f) < 0.012f ? rest + dt : 0;
        death += ((dead ? 1 : 0) - death) * ease(0.10f, dt);
        if (coil <= 0.001f) coilYaw = yaw;
        coil = !rooted && !dead && (now == State.LURK || now == State.DIGEST) && rest > 8 ? Math.min(1, coil + dt / 45f) : Math.max(0, coil - moved / 2.2f - (now == State.SPIT || now == State.GULP ? 0 : dt / 60f));
        float up = Mth.lerp(partial, s.neckOld[0], s.neck[0]), ahead = Mth.lerp(partial, s.neckOld[1], s.neck[1]), tilt = Mth.lerp(partial, s.neckOld[2], s.neck[2]), gape = Mth.lerp(partial, s.neckOld[3], s.neck[3]);
        sway += ((now == State.WIND || now == State.HUNT || now == State.LURK ? 1 : 0) - sway) * ease(0.1f, dt);
        if (rooted) hole(up, ahead, tilt, fx, fz);
        else lay(x, y, z, fx, fz, up, ahead, tilt);
        joints(dead, s.deathTime + partial);
        solve(s, yaw, tilt, gape, partial, dead, now);

        // ---- whoever is in there
        float t = Math.max(0, s.clientStateAge - 1 + partial), bottom = rooted ? 1.5f : 4.9f, want = 0;
        LastMoments.Scene scene = LastMoments.with(s);
        switch (dead ? State.STUNNED : now) {
            case JAWS -> {
                lump = 0.5f;
                want = 0.9f;
            }
            case GULP -> {
                lump = Mth.lerp(smooth((t - 12) / (Swallower.GULP - 12)), 0.5f, bottom);
                want = 1;
            }
            case DIGEST -> {
                lump = bottom;
                want = 1;
            }
            case SPIT -> {
                lump = Mth.lerp(smooth(t / Swallower.RETCH), bottom, 0.1f);
                want = t < Swallower.RETCH ? 1 : 0;
            }
            default -> {}
        }
        if (scene != null && !rooted) want *= 1 - 0.35f * Digestion.tight(scene.time(partial), true);
        if (scene != null) want *= 1 - 0.55f * smooth((scene.time(partial) - Ending.UNDER) / 40);
        full = first ? want : full + (want - full) * ease(want < full && now == State.SPIT ? 0.5f : 0.16f, dt);
    }

    /** The top of whatever is under this point. */
    private static double floor(Level level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 0.6, z).mutable();
        for (int i = 0; i < 3; i++, pos.move(0, -1, 0)) {
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double top = pos.getY() + shape.max(Direction.Axis.Y);
            if (top <= y + 0.65) return top;
        }
        return y - 2.5;
    }

    /** From the neck to a point on the ground or under it. */
    private void lift(Vector3f heading, float up, float ahead, float tilt, float fx, float fz, float baseY) {
        float tip = tilt * Mth.DEG_TO_RAD, side = (0.13f * Mth.sin(clock * 0.05f) + 0.04f * Mth.sin(clock * 0.12f)) * sway * (1 - death), lx = fz, lz = -fx;
        Vector3f neck = c.set(fx * ahead + lx * side, up + 0.02f * Mth.sin(clock * 0.09f), fz * ahead + lz * side), aim = d.set(fx * Mth.cos(tip), Mth.sin(tip), fz * Mth.cos(tip));
        float reach = (float) Math.sqrt(neck.x * neck.x + neck.z * neck.z + Mth.square(neck.y - baseY)), c0 = 0.12f + 0.32f * reach, c1 = 0.10f + 0.32f * reach;
        for (int j = 0; j <= LIFTED; j++) {
            float u = 1 - j / (float) LIFTED, v = 1 - u, w0 = v * v * v, w1 = 3 * v * v * u, w2 = 3 * v * u * u, w3 = u * u * u;
            line[j].set(heading.x * c0 * w1 + (neck.x - aim.x * c1) * w2 + neck.x * w3,
                    baseY * w0 + (baseY + heading.y * c0) * w1 + (neck.y - aim.y * c1) * w2 + neck.y * w3,
                    heading.z * c0 * w1 + (neck.z - aim.z * c1) * w2 + neck.z * w3);
        }
    }

    /** The Gullet: up out of its hole, and everything else straight down it. */
    private void hole(float up, float ahead, float tilt, float fx, float fz) {
        float base = Math.min(-2.2f, up - 0.8f);
        lift(a.set(0, 1, 0), up, ahead, tilt, fx, fz, base);
        for (int j = 1; j <= GROUND; j++) line[LIFTED + j].set(0.10f * Mth.sin(clock * 0.05f + j * 0.12f) * Math.min(1, j / 20f), base - j * GRAIN, 0);
        for (Vector3f v : back) v.set(-fx, 0.02f, -fz);
        for (int j = 0; j < LIFTED; j++) { // away from the way it leans
            Vector3f along = b.set(line[j]).sub(line[j + 1]).normalize();
            float flat = along.x * fx + along.z * fz;
            back[j].set(-fx * along.y, flat, -fz * along.y);
        }
    }

    /** The Anaconda: along its own track, swinging from side to side, or in a heap. */
    private void lay(double x, double y, double z, float fx, float fz, float up, float ahead, float tilt) {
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
                int far = Math.min(i + 8, tracked - 1), near = Math.max(i - 8, 0); // its heading here, without the jitter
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
            float swing = 0.50f * smooth(s / 2.2f) * smooth(1.5f - s / 13f) * Mth.sin((float) ((come - s) * 1.55));
            ground[j].set(gx + tz * swing, gy, gz - tx * swing);
            if (coil > 0) {
                float turn = (-COIL + Mth.sqrt(COIL * COIL + 2 * WIDEN * s)) / WIDEN, r = COIL + WIDEN * turn;
                float cx = Mth.cos(coilYaw), cz = Mth.sin(coilYaw), bx = Mth.sin(coilYaw), bz = -Mth.cos(coilYaw); // to its left, and behind it
                float l = COIL - r * Mth.cos(turn), q = r * Mth.sin(turn), w = smooth(coil * 1.5f - s / 26f);
                ground[j].lerp(a.set(cx * l + bx * q, 0, cz * l + bz * q), w);
            }
        }
        lift(new Vector3f(ground[0]).sub(ground[4]).normalize(), up, ahead, tilt, fx, fz, 0.30f);
        float tip = tilt * Mth.DEG_TO_RAD, s = 0;
        for (int j = 0; j <= LIFTED; j++) {
            float g = smooth((1 - j / (float) LIFTED) * 1.5f);
            back[j].set(-fx * Mth.sin(tip) * g, Mth.lerp(g, 1, Mth.cos(tip)), -fz * Mth.sin(tip) * g);
            if (j > 0) s += line[j].distance(line[j - 1]);
        }
        for (int j = 1; j <= GROUND; j++) {
            line[LIFTED + j].set(ground[j]);
            line[LIFTED + j].y += thick(Math.min(s + j * GRAIN, 12)) * 0.88f;
            back[LIFTED + j].set(0, 1, 0);
        }
    }

    /** A joint every step along all that. */
    private void joints(boolean dead, float dying) {
        int m = 0;
        float gone = 0, seg = line[1].distance(line[0]);
        for (int n = 0; n < SPINES; n++) {
            float want = n * step;
            while (gone + seg < want && m < line.length - 2) {
                gone += seg;
                m++;
                seg = line[m + 1].distance(line[m]);
            }
            float u = seg < 1e-6f ? 0 : Math.min(1.5f, (want - gone) / seg);
            line[m].lerp(line[m + 1], u, at[n]);
            back[m].lerp(back[m + 1], Math.min(u, 1), spineBack[n]);
        }
        if (coil > 0 && coil < 1) for (int n = 1; n < SPINES; n++) { // it never stretches
            a.set(at[n]).sub(at[n - 1]);
            float len = a.length();
            if (len > 1e-4f) at[n].set(at[n - 1]).add(a.mul(step / len));
        }
        if (death > 0.01f && !rooted) for (int n = 1; n < SPINES; n++) { // the last of it goes on for a while
            float k = death * (1 - smooth(dying / 90f)) * 0.14f;
            at[n].x += k * Mth.sin(clock * 0.35f + n * 0.35f);
            at[n].z += k * Mth.sin(clock * 0.30f + n * 0.31f + 1);
        }
    }

    private void turn(String bone, float pitch, float yaw, float roll) {
        pose.rotation[mesh.bone.get(bone)].rotationYXZ(yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    private void solve(Serpent s, float yaw, float tilt, float gape, float partial, boolean dead, State now) {
        for (int n = 0; n < SPINES; n++) {
            Vector3f ahead = a.set(at[Math.max(n - 1, 0)]).sub(at[Math.min(n + 1, SPINES - 1)]).normalize(), left = b.set(spineBack[n]).cross(ahead);
            if (left.lengthSquared() < 1e-6f) left.set(Mth.cos(yaw), 0, Mth.sin(yaw));
            left.normalize();
            frame.set(left, c.set(ahead).cross(left), ahead);
            pose.globalRotation[n].setFromNormalized(frame);
            float roll = rooted ? 0 : death * 150 * smooth(1 - Math.abs(n - 16) / 18f);
            if (roll > 0.5f) pose.globalRotation[n].rotateZ(roll * Mth.DEG_TO_RAD);
            pose.globalPosition[n].set(at[n]);
        }
        float jerk = Mth.sin(Mth.clamp((s.clientFlinchAge + partial) / 9f, 0, 1) * Mth.PI) * (dead ? 0 : 1);
        int head = mesh.bone.get("head");
        if (rooted) {
            pose.rotation[head].rotationYXZ(0.25f * jerk, 0.12f * jerk, 0);
            float hungry = now == State.LUNGE || now == State.JAWS || now == State.GULP ? 1 : 0.4f;
            for (int i = 0; i < 10; i++) {
                float open = Mth.clamp(gape + 0.05f * hungry * Mth.sin(clock * 0.5f + i * 2.1f) + (dead ? 0.12f * Mth.sin(i * 3.7f) : 0), 0, 1.08f), t = Mth.TWO_PI * i / 10;
                pose.rotation[mesh.bone.get("lip" + i)].rotationAxis(-62 * (1 - open) * Mth.DEG_TO_RAD, -Mth.cos(t), Mth.sin(t), 0);
            }
        } else {
            boolean free = now == State.LURK || now == State.ROAM || now == State.HUNT;
            float turn = free ? Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, s.yHeadRotO, s.yHeadRot) - Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot)), -55, 55) : 0;
            look += (turn - look) * 0.25f;
            if (dead || now == State.STUNNED) pose.rotation[head].rotationYXZ(0.1f, 0.15f, 0.5f * Math.min(1, s.clientStateAge / 8f));
            else {
                d.set(0, 0, 0);
                pose.rotation[head].set(pose.globalRotation[0]).conjugate().mul(new org.joml.Quaternionf().rotationYXZ(-yaw - look * Mth.DEG_TO_RAD, (-tilt - 14 * jerk) * Mth.DEG_TO_RAD,
                        0.06f * Mth.sin(clock * 0.03f) + 0.25f * jerk + (now == State.JAWS ? 0.16f * Mth.sin(clock * 0.8f) : 0)));
            }
            float wide = 62 * gape + (now == State.JAWS || now == State.GULP ? 5 * Mth.sin(clock * 0.35f) : 1.2f * Mth.sin(clock * 0.07f));
            turn("jaw", -24 + Math.max(0, wide), 0, 0);
            turn("jaw_l", 0, 0.20f * wide, 0); // the halves of it are not joined at the chin
            turn("jaw_r", 0, -0.20f * wide, 0);
            if (tongue <= 0 && !dead && gape < 0.2f && Mth.sin(clock * 0.17f) + Mth.sin(clock * 0.071f) > 1.6f) tongue = 1;
            tongue = Math.max(0, tongue - 0.02f);
            float lick = Mth.sin(tongue * Mth.PI);
            turn("tongue1", 0, 0, 0);
            turn("tongue2", 24 * lick * Mth.sin(clock * 1.5f), 0, 0);
        }
        for (int i = SPINES; i < mesh.boneCount; i++) {
            int p = mesh.parent[i];
            pose.globalPosition[i].set(mesh.rest[i]).sub(mesh.rest[p]).rotate(pose.globalRotation[p]).add(pose.globalPosition[p]);
            pose.globalRotation[p].mul(pose.rotation[i], pose.globalRotation[i]);
        }
        if (rooted) return;
        a.set(0, 0, -0.16f * (1 - Mth.sin(tongue * Mth.PI))).rotate(pose.globalRotation[mesh.bone.get("tongue1")]); // kept in, but for when it tastes the air
        pose.globalPosition[mesh.bone.get("tongue1")].add(a);
        pose.globalPosition[mesh.bone.get("tongue2")].add(a);
    }

    /** Pushes the skin out over whoever is under it. */
    void swell(float[] v) {
        if (full < 0.01f) return;
        float[] rest = mesh.made();
        boolean fighting = lump > 1;
        for (int i = 0; i < v.length / 6; i++) {
            float s = -rest[i * 8 + 2], off = s - lump;
            if (off < -1.6f || off > 1.7f || s < -0.05f) continue;
            float r = thick(s), body = Math.max((float) Math.exp(-Mth.square((off + 0.42f) / 0.40f)), 0.88f * (float) Math.exp(-Mth.square((off - 0.45f) / 0.46f)));
            float out = full * body * (Math.max(0, (rooted ? 0.56f : 0.50f) - r) + 0.07f) * smooth((s - 0.02f) / 0.55f);
            if (fighting) { // hands, knees and a face, looking for a way out
                float round = (float) Mth.atan2(rest[i * 8 + 1], rest[i * 8]);
                float k = Mth.sin(round * 3 + clock * 0.11f) * Mth.sin(s * 6.5f - clock * 0.23f) * (0.6f + 0.4f * Mth.sin(clock * 0.9f + s * 2));
                out += full * body * 0.13f * Math.max(0, k);
            }
            v[i * 6] += v[i * 6 + 3] * out;
            v[i * 6 + 1] += v[i * 6 + 4] * out;
            v[i * 6 + 2] += v[i * 6 + 5] * out;
        }
    }
}
