package com.halcyon.client;

import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Rosemaw.State;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Blends the clips for one Rosemaw, opens its petals, and works out how much of it can be seen. */
public final class RosemawAnimator {
    /** How far each layer of petals folds back at each joint, in degrees. The same numbers are in rosemaw_anim.py. */
    private static final float[][] FOLD = {{62, 30, 28}, {45, 24, 26}, {26, 20, 0}};

    private record Hinge(int bone, float x, float z, float degrees, int layer, float phase) {}

    private final HoundMesh mesh;
    public final HoundPose pose;
    private final HoundPose from, other;
    private final List<Hinge> petals = new ArrayList<>(), stalks = new ArrayList<>();
    private final boolean[] legs;
    private float lastTime = -1, fade = 1, stateStart, idle, stride, speed, clock;
    private double lastX, lastZ;
    private State state;
    private boolean dying;

    /** 0 a bud, 1 wide open. */
    private float open;
    /** 0 the colour of what is behind it, 1 its own. */
    public float shown;
    /** How badly what is behind it bends, which is all there is to see when it hides. */
    public float shimmer;

    private RosemawAnimator(HoundMesh mesh) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        other = new HoundPose(mesh);
        legs = new boolean[mesh.boneCount];
        Vector3f cup = mesh.rest[mesh.bone.get("cup")];
        for (int i = 0; i < mesh.boneCount; i++) {
            String n = mesh.boneNames[i];
            legs[i] = n.equals("pelvis") || n.startsWith("thigh") || n.startsWith("shin") || n.startsWith("foot") || n.startsWith("toe") || n.startsWith("sk") || n.startsWith("tail");
            boolean petal = n.length() == 4 && n.charAt(0) == 'p' && Character.isDigit(n.charAt(1));
            if (!petal && !n.startsWith("st")) continue;
            int first = petal ? mesh.bone.get(n.substring(0, 3) + "a") : i;
            float x = mesh.rest[first].x - cup.x, z = mesh.rest[first].z - cup.z, r = Mth.sqrt(x * x + z * z);
            if (r < 0.002f) {
                x = 0;
                z = 1;
            } else {
                x /= r;
                z /= r;
            }
            int layer = petal ? n.charAt(1) - '0' : 0;
            Hinge h = new Hinge(i, x, z, petal ? FOLD[layer][n.charAt(3) - 'a'] : r < 0.002f ? 0 : 34, layer, first * 2.4f);
            (petal ? petals : stalks).add(h);
        }
    }

    public static RosemawAnimator of(Rosemaw rose, HoundMesh mesh) {
        if (rose.clientAnimation instanceof RosemawAnimator a && a.mesh == mesh) return a;
        RosemawAnimator made = new RosemawAnimator(mesh);
        rose.clientAnimation = made;
        return made;
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private float seconds(String clip) {
        return mesh.clips.get(clip).seconds() * 20f;
    }

    /** Its own colour, whatever it is doing. */
    private static float bare(State s) {
        return s.ordinal() >= State.BLOOM.ordinal() ? 1 : 0;
    }

    public void update(Rosemaw rose, float partial) {
        float time = rose.tickCount + partial;
        double x = Mth.lerp(partial, rose.xo, rose.getX()), z = Mth.lerp(partial, rose.zo, rose.getZ());
        if (lastTime < 0) {
            lastTime = time;
            lastX = x;
            lastZ = z;
            state = rose.state();
            stateStart = time;
            shown = Math.max(bare(state), rose.colour());
        }
        float dt = Mth.clamp(time - lastTime, 0, 5);
        lastTime = time;
        float moved = (float) Math.min(Math.hypot(x - lastX, z - lastZ), 1);
        lastX = x;
        lastZ = z;
        if (dt > 0) speed += (moved / dt - speed) * ease(0.35f, dt);

        State now = rose.state();
        boolean dead = rose.deathTime > 0;
        if (now != state || dead != dying) {
            from.set(pose);
            fade = 0;
            state = now;
            stateStart = time;
            dying = dead;
        }
        float t = time - stateStart, died = rose.deathTime + partial;
        clock += dt;
        idle += dt / seconds("idle");
        stride += moved / mesh.clips.get("walk").distance();
        float walking = Mth.clamp(speed / 0.05f, 0, 1);
        if (dead) pose.clip("death", died / seconds("death"), 1);
        else switch (state) {
            case BREATHE -> pose.clip("breathe", t / seconds("breathe"), 1);
            case BLOOM -> pose.clip("bloom", t / seconds("bloom"), 1);
            case OPEN -> {
                pose.clip("bloomed", t / seconds("bloomed"), 1);
                if (walking > 0) {
                    other.clip("walk", stride, 1);
                    pose.root.lerp(other.root, walking);
                    for (int i = 0; i < legs.length; i++) if (legs[i]) pose.rotation[i].nlerp(other.rotation[i], walking);
                }
            }
            case REACH -> pose.clip("reach", t / (Rosemaw.GRAB + 6f), 1);
            case HOLD -> pose.clip("hold", t / seconds("hold"), 1);
            case WILT -> pose.clip("shoved", t / (seconds("shoved") * 1.6f), 1);
            default -> {
                pose.clip("idle", idle, 1);
                pose.clip("walk", stride, walking);
            }
        }
        if (fade < 1) {
            fade = Math.min(1, fade + dt / (state == State.WILT || state == State.HOLD ? 3f : 7f));
            other.set(pose);
            pose.set(from);
            pose.blend(other, fade * fade * (3 - 2 * fade));
        }
        float flinch = rose.clientFlinchAge + partial, length = seconds("flinch");
        if (!dead && state != State.HOLD && state != State.WILT && flinch < length)
            pose.clip("flinch", flinch / length, 0.7f * Mth.sin((float) Math.PI * Math.min(1, flinch / length + 0.1f)));
        if (!dead && state != State.HOLD && state != State.REACH && state != State.WILT) {
            float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, rose.yHeadRotO, rose.yHeadRot) - Mth.rotLerp(partial, rose.yBodyRotO, rose.yBodyRot)), -65, 65);
            pose.turn("neck1", 0, yaw * 0.45f, 0);
            pose.turn("neck2", 0, yaw * 0.40f, 0);
        }
        bloom(dead, t, dt);
        pose.solve();

        float want = dead ? 1 : Math.max(bare(state), rose.colour());
        shown += Mth.clamp(want - shown, -dt / 34f, dt / (state == State.BLOOM ? 9f : 5f)); // colour comes quicker than it goes
        if (dead && died > 84) shown = 1 - Mth.clamp((died - 84) / 40f, 0, 1);
        float wet = rose.isInWaterRainOrBubble() ? 0.45f : 0;
        float stir = Math.max(wet, Math.max(Mth.clamp(speed / 0.16f, 0, 1) * 0.55f, state == State.BREATHE ? 0.20f : 0.07f));
        shimmer += (stir - shimmer) * ease(0.18f, dt);
    }

    private void bloom(boolean dead, float t, float dt) {
        float want = dead ? 0.42f : switch (state) {
            case BLOOM -> SeeperAnimator.smooth((t - 6) / 20f);
            case OPEN, REACH -> 1;
            case HOLD -> 0.74f + 0.05f * Mth.sin(t * 0.16f);
            case WILT -> t < 7 ? 1 : 0.18f;
            case BREATHE -> 0.20f + 0.09f * Mth.sin(t * 0.0875f * 2);
            default -> 0.02f + 0.02f * Mth.sin(clock * 0.1f);
        };
        open += (want - open) * ease(dead ? 0.05f : 0.32f, dt);
        float live = dead ? 0 : 1, shake = state == State.HOLD || state == State.BLOOM ? 2.4f : 1;
        for (Hinge h : petals) {
            float k = SeeperAnimator.smooth(open * 1.45f - h.layer * 0.20f);
            float stirs = live * shake * (0.5f + 1.6f * open) * (Mth.sin(clock * 0.13f + h.phase) + 0.4f * Mth.sin(clock * 0.41f + h.phase * 1.7f));
            pose.rotation[h.bone].rotateAxis((h.degrees * k + stirs) * Mth.DEG_TO_RAD, h.z, 0, -h.x);
        }
        for (Hinge h : stalks) { // the eyes do not agree about where to look, and now and then one jumps
            float k = SeeperAnimator.smooth(open * 1.4f - 0.4f), jump = live * k * 9 * Mth.sin(Mth.floor(clock / 23 + h.phase) * 12.9f);
            pose.rotation[h.bone].rotateAxis((h.degrees * k + jump) * Mth.DEG_TO_RAD, h.z, 0, -h.x);
            pose.rotation[h.bone].rotateZ(live * k * 7 * Mth.sin(clock * 0.17f + h.phase * 3) * Mth.DEG_TO_RAD);
        }
    }
}
