package com.halcyon.client;

import com.halcyon.entity.Seeper;
import com.halcyon.entity.Seeper.State;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Blends the clips for one Seeper, and works out how spread, squeezed and disturbed it is. */
public final class SeeperAnimator {
    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from;
    private float lastTime = -1;
    private double lastX, lastZ;
    private float speed, crawl, idle, stateStart, fade = 1;
    private State state;
    private boolean dying;
    private int measured = -1;
    private float roomLeft = 1.2f, roomRight = 1.2f;

    /** 0 standing, 1 a pool on the floor. */
    public float flat;
    /** How wide it may be, 0.45 to 1, and how far it is pushed to its left. */
    public float width = 1, shift;
    /** Height of the ripples, and the time they run on. */
    public float ripple, clock;
    /** 0 to 1: how far it has closed over someone, and how far in front of it they are. */
    public float swallow, swallowed;
    /** 1 whole, 0 gone. */
    public float body = 1;

    private SeeperAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
    }

    public static SeeperAnimator of(Seeper seeper, HoundMesh mesh) {
        if (seeper.clientAnimation instanceof SeeperAnimator a && a.mesh == mesh) return a;
        SeeperAnimator made = new SeeperAnimator(mesh);
        seeper.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private static float room(Seeper seeper, float yaw, float side) {
        Vec3 at = seeper.position().add(0, 0.55, 0), way = Vec3.directionFromRotation(0, yaw - 90 * side).scale(1.2);
        HitResult hit = seeper.level().clip(new ClipContext(at, at.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, seeper));
        return (float) hit.getLocation().distanceTo(at);
    }

    public void update(Seeper seeper, float partial) {
        float time = seeper.tickCount + partial;
        double x = Mth.lerp(partial, seeper.xo, seeper.getX()), z = Mth.lerp(partial, seeper.zo, seeper.getZ());
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = seeper.state();
            stateStart = time - 100;
            flat = seeper.isFlat() ? 1 : 0;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 1);
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * ease(0.25f, dt);

        State now = seeper.state();
        boolean dead = seeper.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            stateStart = time;
            dying = dead;
        }
        float t = time - stateStart, dead01 = dead ? Mth.clamp((seeper.deathTime + partial) / 110f, 0, 1) : 0;
        idle += dt / 20f / mesh.clips.get("idle").seconds();
        crawl += moved / mesh.clips.get("crawl").distance();
        if (dead) pose.clip("death", (seeper.deathTime + partial) / 20f / mesh.clips.get("death").seconds(), 1);
        else if (state == State.ENGULF) pose.clip("engulf", t / 20f / mesh.clips.get("engulf").seconds(), 1);
        else if (state == State.SLAM) pose.clip("slam", t / 20f / mesh.clips.get("slam").seconds(), 1);
        else if (state == State.HOLD) pose.clip("hold", t / 20f / mesh.clips.get("hold").seconds(), 1);
        else {
            pose.clip("idle", idle, 1);
            pose.clip("crawl", crawl, Mth.clamp(speed / 0.035f, 0, 1));
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / 5f);
            HoundPose target = new HoundPose(mesh);
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        float flinch = seeper.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20f, jolt = 0;
        if (!dead && flinch < length) {
            jolt = Mth.sin((float) Math.PI * Math.min(1, flinch / length + 0.1f));
            pose.clip("flinch", flinch / length, 0.7f * jolt);
        }
        if (!dead && (state == State.PURSUE || state == State.ROAM || state == State.SEARCH || state == State.RISE)) {
            float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, seeper.yHeadRotO, seeper.yHeadRot) - Mth.rotLerp(partial, seeper.yBodyRotO, seeper.yBodyRot)), -60, 60);
            pose.turn("crest", 0, yaw * 0.25f, 0);
            pose.turn("skull", 0, yaw * 0.6f, 0);
        }
        if (seeper.clientSpeakTicks > 0) pose.turn("mouth", 20 * Math.abs(Mth.sin(time * 0.8f)) * (0.5f + 0.5f * Mth.sin(time * 0.33f)), 0, 0);
        pose.solve();

        flat += ((seeper.isFlat() ? 1 : 0) - flat) * ease(state == State.RISE ? 0.13f : 0.24f, dt);
        if (dead) flat = Math.max(flat, smooth((dead01 - 0.12f) / 0.5f) * 0.97f);
        body = 1 - smooth((dead01 - 0.6f) / 0.4f);
        LastMoments.Scene scene = LastMoments.with(seeper);
        swallow += ((scene == null ? 0 : 1) - swallow) * ease(0.10f, dt);
        if (scene != null) swallowed = (float) seeper.getPosition(partial).subtract(scene.ending.position()).horizontalDistance();
        clock += dt * (1 + speed * 6);
        float want = 0.010f + speed * 0.10f + jolt * 0.035f + (state == State.HOLD ? 0.022f : 0) + (state == State.SLAM && t > 18 && t < 32 ? 0.05f * (1 - (t - 18) / 14) : 0);
        ripple += (want - ripple) * ease(0.5f, dt);

        if (measured != seeper.tickCount) {
            measured = seeper.tickCount;
            roomLeft = room(seeper, seeper.yBodyRot, 1);
            roomRight = room(seeper, seeper.yBodyRot, -1);
        }
        float l = Math.min(roomLeft, 0.98f), r = Math.min(roomRight, 0.98f);
        width += (Mth.clamp((l + r) / 1.96f, 0.45f, 1) - width) * ease(0.3f, dt);
        shift += ((l - r) / 2 - shift) * ease(0.3f, dt);
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Moves skinned vertices, still in the creature's own space. The remains stay stiff; the gel gives. */
    public void deform(float[] v, int[] group, boolean gel, boolean[] done) {
        float up = gel ? Mth.lerp(flat, 1, 0.085f) : Mth.lerp(flat, 1, 0.2f), drop = gel ? 0 : flat * 0.40f;
        float out = gel ? 1 + 0.22f * flat : 1, sx = out * width, sz = out * (1 + (1 - width) * 0.35f), a = clock * 0.16f;
        for (int i : group) {
            if (done[i]) continue;
            done[i] = true;
            int s = i * 6;
            float x = v[s], y = v[s + 1], z = v[s + 2], nx = v[s + 3], ny = v[s + 4], nz = v[s + 5];
            if (gel) {
                float k = ripple * Mth.clamp(y * 3, 0.15f, 1);
                float p1 = 7 * y + 4 * x - a * 2.6f, p2 = 9 * z - 5 * y + a * 3.7f, p3 = 13 * x + 6 * z + a * 5.1f;
                float h = Mth.sin(p1) + 0.6f * Mth.sin(p2) + 0.35f * Mth.sin(p3);
                float c1 = Mth.cos(p1), c2 = 0.6f * Mth.cos(p2), c3 = 0.35f * Mth.cos(p3);
                x += nx * h * k;
                y += ny * h * k;
                z += nz * h * k;
                nx -= k * (4 * c1 + 13 * c3);
                ny -= k * (7 * c1 - 5 * c2);
                nz -= k * (9 * c2 + 6 * c3);
                if (swallow > 0.01f) { // it bulges around whoever is in it
                    // from between the two of them outwards, as far as whichever reaches further
                    float cz = swallowed * 0.5f, dx = x, dy = y - 1.02f, dz = z - cz, r = Math.max(1e-4f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    dx /= r;
                    dy /= r;
                    dz /= r;
                    float ex = dx / 0.62f, ey = dy / 1.14f, ez = dz / 0.50f, oz = (cz - swallowed) / 0.50f, qa = ex * ex + ey * ey + ez * ez, qb = ez * oz;
                    float to = (-qb + Mth.sqrt(Math.max(0, qb * qb - qa * (oz * oz - 1)))) / qa, over = to - r, w = swallow * smooth((over + 0.08f) / 0.16f);
                    float far = r + swallow * 0.5f * (over + Mth.sqrt(over * over + 0.004f));
                    x = dx * far;
                    y = 1.02f + dy * far;
                    z = cz + dz * far;
                    float mx = x / 0.38f, my = (y - 1.02f) / 1.30f, mz = (z - swallowed) / 0.25f, m = Math.max(1e-4f, Mth.sqrt(mx * mx + my * my + mz * mz));
                    nx = Mth.lerp(w, nx, mx / m);
                    ny = Mth.lerp(w, ny, my / m);
                    nz = Mth.lerp(w, nz, mz / m);
                }
            }
            v[s] = x * sx + shift;
            v[s + 1] = gel ? Math.max(0.004f, y * up) : y * up - drop;
            v[s + 2] = z * sz;
            nx /= sx;
            ny /= Math.max(up, 0.2f);
            nz /= sz;
            float n = 1 / Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
            v[s + 3] = nx * n;
            v[s + 4] = ny * n;
            v[s + 5] = nz * n;
        }
    }
}
