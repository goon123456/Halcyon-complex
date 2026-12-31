package com.halcyon.client;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Butcher.State;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Nocturnal;
import com.halcyon.entity.Outgrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Picks and blends the clips for the Nocturnal, the Reef, the Guise, the Likeness, the Frost, the Surgeon and the Brood Mother, which have the same names. */
public final class ButcherAnimator {
    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from, target;
    private float lastTime = -1, stateStart, fade = 1, speed, run, walkPhase, runPhase, idlePhase, carryPhase, stoop;
    private double lastX, lastZ;
    private State state;
    private boolean dying;

    private ButcherAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        target = new HoundPose(mesh);
    }

    int bone(String name) {
        return mesh.bone.get(name);
    }

    static ButcherAnimator of(Butcher b, HoundMesh mesh) {
        if (b.clientAnimation instanceof ButcherAnimator a && a.mesh == mesh) return a;
        ButcherAnimator made = new ButcherAnimator(mesh);
        b.clientAnimation = made;
        return made;
    }

    private void play(String clip, float ticks, float blend) {
        pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), blend);
    }

    /** How long it has been out of whoever it was in. */
    private static float born(Butcher b, float partial) {
        LastMoments.Scene scene = LastMoments.with(b);
        return scene == null ? 1000 : Math.max(0, scene.time(partial) - Ending.BURST);
    }

    void update(Butcher b, float partial) {
        float time = b.tickCount + partial;
        double x = Mth.lerp(partial, b.xo, b.getX()), z = Mth.lerp(partial, b.zo, b.getZ());
        State now = b.state();
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = now;
        }
        float dt = Mth.clamp(time - lastTime, 0, 5), moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 2);
        lastTime = time;
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * (1 - (float) Math.exp(-dt * 0.45f));
        boolean dead = b.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            dying = dead;
        }
        float t = Math.max(0, b.clientStateAge - 1 + partial);
        run += ((speed > 0.26f ? 1 : 0) - run) * (1 - (float) Math.exp(-dt * 0.3f));
        walkPhase += moved / mesh.clips.get("walk").distance();
        runPhase += moved / mesh.clips.get("run").distance();
        idlePhase += dt / 20f / mesh.clips.get("idle").seconds();

        if (dead) play("death", b.deathTime - 1 + partial, 1);
        else switch (state) {
            case STRIKE -> play("strike", t, 1);
            case SNATCH -> play("snatch", t, 1);
            case HOLD -> play("hold", t, 1);
            case OPERATE -> play(((com.halcyon.entity.Surgeon) b).onFloor() ? "operate_low" : "operate", t, 1);
            case DRAG -> {
                carryPhase += moved / mesh.clips.get("carry").distance();
                pose.clip("carry", carryPhase, 1);
            }
            case KILL -> {
                LastMoments.Scene scene = b.tearing() == null ? LastMoments.with(b) : null;
                play("kill", scene != null ? scene.time(partial) : t, 1);
            }
            case REVEAL -> play("rise", t, 1);
            case DRESS -> play("rise", b instanceof Outgrowth ? born(b, partial) : Guise.REVEAL_TICKS * (1 - Math.min(1, t / Guise.DRESS_TICKS)), 1);
            case SLAM -> play("slam", b instanceof com.halcyon.entity.Callus ? t % 20 : t, 1); // that one goes on and on
            case SWEEP -> play("sweep", t, 1);
            case INHALE -> play(mesh.clips.containsKey("inhale") ? "inhale" : "strike", t, 1);
            case REST -> {
                String rest = mesh.clips.containsKey("rest") ? "rest" : "idle";
                pose.clip(rest, b.tickCount / 20f / mesh.clips.get(rest).seconds() + partial / 20f / mesh.clips.get(rest).seconds(), 1);
            }
            default -> {
                pose.clip("idle", idlePhase, 1);
                if (state == State.WATCH) play("watch", t, Math.min(1, t / 12));
                pose.clip("walk", walkPhase, Mth.clamp(speed / 0.05f, 0, 1));
                pose.clip("run", runPhase, run * Mth.clamp((speed - 0.12f) / 0.1f, 0, 1));
                if (state == State.CHARGE && speed < 0.12f) pose.turn("spine", 14 * Math.min(1, t / 8), 0, 0);
                if (state == State.DAZED) {
                    pose.turn("spine", 10, 0, 5 * Mth.sin(time * 0.3f));
                    pose.turn("head", 14, 9 * Mth.sin(time * 0.23f), 8 * Mth.sin(time * 0.31f));
                }
            }
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (dead ? 2.5f : state == State.KILL ? 1.5f : 4f));
            target.set(pose);
            pose.set(from);
            pose.blend(target, fade * fade * (3 - 2 * fade));
        }
        if (!dead) {
            float flinch = b.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20f;
            if (flinch < length && state != State.KILL && state != State.HOLD)
                pose.clip("flinch", flinch / length, 0.8f * Mth.sin(Mth.PI * Math.min(1, flinch / length + 0.12f)));
            if (state != State.KILL && state != State.OPERATE && state != State.STRIKE && state != State.SLAM && state != State.REVEAL && state != State.DRESS && state != State.REST && state != State.SWEEP) {
                float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, b.yHeadRotO, b.yHeadRot) - Mth.rotLerp(partial, b.yBodyRotO, b.yBodyRot)), -65, 65);
                float pitch = Mth.clamp(Mth.lerp(partial, b.xRotO, b.getXRot()), -35, 35);
                pose.turn("neck", pitch * 0.4f, yaw * 0.45f, 0);
                pose.turn("head", pitch * 0.5f, yaw * 0.45f, 0);
            }
        }
        // It is taller than a mine tunnel, so it goes through one bent over.
        BlockPos over = BlockPos.containing(b.getX(), b.getY() + 2.2, b.getZ());
        boolean low = (b instanceof Nocturnal || b.tearing() == null && !(b instanceof com.halcyon.entity.Weaver) && state != State.REVEAL && state != State.DRESS && state != State.REST && state != State.OPERATE) && !dead && state != State.KILL && !b.level().getBlockState(over).getCollisionShape(b.level(), over).isEmpty();
        stoop += ((low ? 1 : 0) - stoop) * (1 - (float) Math.exp(-dt * 0.25f));
        if (stoop > 0.01f) {
            pose.turn("spine", 22 * stoop, 0, 0);
            pose.turn("chest", 14 * stoop, 0, 0);
            pose.turn("head", -30 * stoop, 0, 0);
        }
        pose.solve();
    }
}
