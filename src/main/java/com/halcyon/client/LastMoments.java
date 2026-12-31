package com.halcyon.client;

import com.halcyon.entity.BroodMother;
import com.halcyon.entity.Crawler;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Ending.Kind;
import com.halcyon.entity.Frost;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Likeness;
import com.halcyon.entity.Lodger;
import com.halcyon.client.blood.BloodSim;
import com.halcyon.entity.Paunch;
import com.halcyon.entity.Outgrowth;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Tearing;
import com.halcyon.entity.Viper;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How each death looks: where every part of the body is at every moment, what has happened to it, and where it is watched from.
 * It begins behind their own eyes, and mostly ends outside. Times are ticks since the Ending began and are the same as there.
 * Everything is in the space of the Ending: their feet at the origin, up +Y, and the one that did it at +Z.
 */
public final class LastMoments {
    private static final Map<UUID, Scene> BY_OWNER = new HashMap<>();
    private static final Map<Integer, Scene> BY_KILLER = new HashMap<>();
    static final float WAIST = 0.9375f;
    private static final float DEG = Mth.DEG_TO_RAD;

    private LastMoments() {}

    static float ramp(float t, float a, float b) {
        return Tearing.ramp(t, a, b);
    }

    /** Bends a limb so that its end is at a point. After solve(). */
    private static void limb(HoundPose pose, String upper, String lower, Vector3f end, Vector3f target, Vector3f pole, float k) {
        if (k <= 0) return;
        HoundMesh m = EndingRenderer.bones;
        int a = m.bone.get(upper), b = m.bone.get(lower);
        Quaternionf parent = pose.globalRotation[m.parent[a]];
        Vector3f from = pose.globalPosition[a], one = new Vector3f(m.rest[b]).sub(m.rest[a]), two = new Vector3f(end).sub(m.rest[b]);
        float l1 = one.length(), l2 = two.length();
        Vector3f to = new Vector3f(target).sub(from);
        float l = Mth.clamp(to.length(), Math.abs(l1 - l2) + 0.03f, (l1 + l2) * 0.995f);
        to.normalize();
        Vector3f bend = new Vector3f(pole).sub(new Vector3f(to).mul(pole.dot(to))).normalize();
        float along = (l1 * l1 - l2 * l2 + l * l) / (2 * l), h = Mth.sqrt(Math.max(0, l1 * l1 - along * along));
        Vector3f joint = new Vector3f(to).mul(along).add(new Vector3f(bend).mul(h)), last = new Vector3f(to).mul(l);
        Quaternionf qa = new Quaternionf().rotationTo(parent.transform(new Vector3f(one)), joint).mul(parent);
        Quaternionf qb = new Quaternionf().rotationTo(qa.transform(new Vector3f(two)), last.sub(joint)).mul(qa);
        Quaternionf wasB = new Quaternionf(pose.globalRotation[b]);
        pose.globalRotation[a].slerp(qa, k);
        pose.globalRotation[b].set(wasB.slerp(qb, k));
        pose.globalPosition[b].set(one).rotate(pose.globalRotation[a]).add(from);
    }

    private static final Vector3f HAND_L = new Vector3f(0.3516f, -0.2f, 0), HAND_R = new Vector3f(-0.3516f, -0.2f, 0), FOOT_L = new Vector3f(0.117f, -0.86f, 0), FOOT_R = new Vector3f(-0.117f, -0.86f, 0);

    static void hand(HoundPose pose, boolean left, float x, float y, float z, float k) {
        limb(pose, left ? "arm_l" : "arm_r", left ? "fore_l" : "fore_r", left ? HAND_L : HAND_R, new Vector3f(x, y, z), new Vector3f(left ? 0.7f : -0.7f, -0.7f, -0.2f), k);
    }

    // ------------------------------------------------------------------ one of them

    static final class Scene {
        final Ending ending;
        final Kind kind;
        private HoundPose pose;
        private float posedAt = -1;
        /** Which way the head flies, and how far it can. */
        private float side = 1, room = 1, headFloor;
        /** Where the outside view stands: degrees from the one that did it, round by their left. */
        private float angle;
        private Vec3 look, lookOld;
        /** Where the player saw it from when it began. */
        @Nullable private Vec3 firstAt, firstLook;
        /** The one that did it, and its jaws, in this space. */
        private Vector3f mouth = new Vector3f(0, 0.8f, 0.6f);
        private boolean skipped, told;

        private Scene(Ending ending) {
            this.ending = ending;
            kind = ending.kind();
            Level level = ending.level();
            Vec3 neck = ending.out(0, 1.5, 0);
            double best = -1;
            for (int s = -1; s <= 1; s += 2) {
                double free = free(level, neck, ending.out(s * 1.05, 0.5, -1.9));
                if (free > best + 0.05) {
                    best = free;
                    side = s;
                }
            }
            room = Mth.clamp((float) ((best - 0.3) / neck.distanceTo(ending.out(1.05, 0.5, -1.9))), 0.25f, 1);
            Vec3 lands = ending.out(side * 1.05 * room, 0.6, -1.8 * room);
            HitResult floor = level.clip(new ClipContext(lands, lands.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ending));
            headFloor = floor.getType() == HitResult.Type.MISS ? 0 : (float) (floor.getLocation().y - ending.getY());
            float want = kind == Kind.FOLD ? 130 : kind == Kind.EMPTIED ? 125 : kind == Kind.BIRTH ? 52 : kind == Kind.HATCH ? 62 : kind == Kind.MAUL ? 105 : kind == Kind.CRUSH ? 92 : kind == Kind.SEWN ? 168 : kind == Kind.QUARTERED ? 122 : 80;
            best = -1;
            for (float turn : new float[] {0, 30, -30, 60, -50, 80}) for (int s = kind == Kind.CRUSH ? -1 : 1, i = 0; i < 2; s = -s, i++) {
                float a = s * (want + turn);
                double free = Math.min(3, free(level, ending.out(0, 1.1, 0.3), outside(a, kind == Kind.DIGEST ? 4.4f : 3.2f, 1.4f))) + (kind == Kind.SEWN && Math.abs(turn) <= 30 ? 1.3 : 0); // from the side its arms are in the way
                if (free > best + 0.25) {
                    best = free;
                    angle = a;
                }
            }
        }

        private static double free(Level level, Vec3 from, Vec3 to) {
            return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getLocation().distanceTo(from);
        }

        float time(float partial) {
            return Math.max(0, ending.clock - 1 + partial);
        }

        boolean over() {
            return ending.clock >= kind.length || skipped;
        }

        /** When the view leaves their head. */
        float cut() {
            return switch (kind) {
                case MELT -> 66;
                case CRUSH -> 62;
                case BEHEAD -> 1e9f;
                case MAUL -> Ending.THROAT + 4;
                case DIGEST -> how().cut;
                case FLAY, WORN -> Ending.PEEL + 3;
                case FACE -> Ending.SHUT + 3;
                case BIRTH -> Ending.BURST + 12;
                case SHATTER -> Ending.FROZEN + 3;
                case FOLD -> Ending.SEEN;
                case HATCH -> Ending.EGGS_OUT + 12;
                case BROOD -> ending.heldUp() ? 57 : 38;
                case POUR -> Ending.POURS + 15;
                case DROWNED -> 62;
                case PIPED -> Ending.PULLS[1] + 5;
                case SEWN -> 72;
                case QUARTERED -> Ending.PARTED[0] - 2;
                case EMPTIED -> 50;
            };
        }

        private Digestion how;

        /** Whose stomach it is. */
        Digestion how() {
            if (how != null) return how;
            LivingEntity by = killer();
            return by == null ? Digestion.CROWD : (how = Digestion.of(by));
        }

        boolean within(float t) {
            return t < cut();
        }

        @Nullable
        LivingEntity killer() {
            return ending.level().getEntity(ending.by()) instanceof LivingEntity e ? e : null;
        }

        /** Whether they are seen from outside by now. */
        boolean outside(float partial) {
            return time(partial) >= cut();
        }

        Vector3f local(Vec3 world) {
            return world.subtract(ending.position()).yRot(ending.getYRot() * DEG).toVector3f();
        }

        // -------------------------------------------------------------- the body

        HoundPose pose(float partial) {
            float t = time(partial);
            if (pose == null) pose = new HoundPose(EndingRenderer.bones);
            if (t == posedAt) return pose;
            posedAt = t;
            for (Quaternionf q : pose.rotation) q.identity();
            pose.root.set(0, WAIST, 0);
            jaws(partial, t);
            switch (kind) {
                case MELT -> melt(t);
                case CRUSH -> crushed(t);
                case BEHEAD -> behead(t);
                case MAUL -> maul(t);
                case DIGEST -> digested(partial, t);
                case FLAY, WORN -> flayed(t);
                case FACE -> defaced(t);
                case BIRTH -> born(t);
                case SHATTER -> frozen(t);
                case FOLD -> folded(t);
                case HATCH -> hatched(t);
                case BROOD -> filled(t);
                case POUR -> poured(t);
                case DROWNED -> drenched(t);
                case PIPED -> piped(t);
                case SEWN -> sewn(t);
                case QUARTERED -> quartered(t);
                case EMPTIED -> HollowRenderer.pose(pose, t);
            }
            return pose;
        }

        private void turn(String bone, float pitch, float yaw, float roll) {
            pose.turn(bone, pitch, yaw, roll);
        }

        private void both(String bone, float pitch, float yaw, float out) {
            turn(bone + "_l", pitch, yaw, out);
            turn(bone + "_r", pitch, -yaw, -out);
        }

        private int bone(String name) {
            return EndingRenderer.bones.bone.get(name);
        }

        private void limb(String upper, String lower, Vector3f end, Vector3f target, Vector3f pole, float k) {
            LastMoments.limb(pose, upper, lower, end, target, pole, k);
        }

        private void hand(boolean left, float x, float y, float z, float k) {
            LastMoments.hand(pose, left, x, y, z, k);
        }

        /** Puts a limb that is no longer joined on somewhere, with the end furthest from the body at `end`, pointing along `down`. */
        private void loose(String upper, String lower, Vector3f end, Vector3f at, Quaternionf turn, float bend) {
            HoundMesh m = EndingRenderer.bones;
            int a = bone(upper), b = bone(lower);
            Quaternionf low = new Quaternionf(turn).rotateX(bend * DEG);
            Vector3f joint = new Vector3f(end).sub(m.rest[b]).rotate(low).negate().add(at);
            pose.globalRotation[b].set(low);
            pose.globalPosition[b].set(joint);
            pose.globalRotation[a].set(turn);
            pose.globalPosition[a].set(new Vector3f(m.rest[b]).sub(m.rest[a]).rotate(turn).negate().add(joint));
        }

        /** Where its jaws are now. */
        private void jaws(float partial, float t) {
            if (!(killer() instanceof Inkhound hound) || !(hound.clientAnimation instanceof HoundAnimator animator)) return;
            HoundMesh m = InkhoundRenderer.shape;
            int head = m.bone.get("head");
            Vector3f p = new Vector3f(0, -0.03f, 0.33f).rotate(animator.pose.globalRotation[head]).add(animator.pose.globalPosition[head]);
            Vec3 at = hound.getPosition(partial).add(new Vec3(p).yRot(-Mth.rotLerp(partial, hound.yBodyRotO, hound.yBodyRot) * DEG));
            mouth.set(local(at));
        }

        // ---- the Seeper

        private void melt(float t) {
            float in = ramp(t, 0, 24), limp = ramp(t, 60, 96);
            pose.root.y += 0.12f * in + 0.025f * Mth.sin(t * 0.07f);
            turn("hips", 7 * in * Mth.sin(t * 0.05f) + 6 * limp, 5 * Mth.sin(t * 0.037f), 6 * in * Mth.sin(t * 0.043f + 1));
            turn("chest", 5 * limp + 3 * Mth.sin(t * 0.06f), 0, 4 * limp);
            float shake = (1 - limp) * in;
            turn("head", 24 * limp - 6 * shake, 12 * limp + 5 * shake * Mth.sin(t * 0.8f), 16 * limp);
            turn("jaw", 9 * in * (1 - limp) + 24 * limp, 0, 0);
            both("leg", -10 * in, 0, 6 * in);
            turn("leg_l", 12 * in * Mth.sin(t * 0.09f), 0, 0);
            turn("leg_r", 12 * in * Mth.sin(t * 0.08f + 2), 0, 0);
            turn("shin_l", 22 * in + 10 * in * Mth.sin(t * 0.09f - 0.8f), 0, 0);
            turn("shin_r", 26 * in + 10 * in * Mth.sin(t * 0.08f + 1.2f), 0, 0);
            both("arm", -34 * limp + 5 * Mth.sin(t * 0.05f), 0, 26 * limp);
            both("fore", -38 * limp, 0, 0);
            pose.solve();
            // first at whatever is in there with them, then in front of their own face
            float push = ramp(t, 0, 6) * (1 - ramp(t, 14, 22)), hold = ramp(t, 14, 24) * (1 - ramp(t, 62, 92)), y = pose.root.y;
            for (int s = 1; s >= -1; s -= 2) {
                float tremble = 0.012f * Mth.sin(t * 1.9f + s);
                hand(s > 0, s * 0.20f, y + 0.42f, 0.62f + 0.05f * Mth.sin(t * 0.9f + s), push);
                hand(s > 0, s * 0.19f + tremble, y + 0.50f + tremble + 0.02f * Mth.sin(t * 0.1f + s), 0.55f, hold);
            }
            apart(t);
        }

        /** How far what is eating them has got, by the clock of the gel. */
        float eaten(float t) {
            return kind == Kind.DROWNED ? t - Ending.LATER : t;
        }

        // ---- the Paunch, and those it has filled

        private void drenched(float t) {
            float in = eaten(t), down = ramp(t, 3, 17), hit = ramp(t, Ending.DRENCH - 1, Ending.DRENCH + 3) * (1 - ramp(t, Ending.DRENCHED, Ending.DRENCHED + 10)), limp = ramp(in, 62, 104), held = ramp(t, 3, 10) * (1 - ramp(in, Ending.LOOSE - 24, Ending.LOOSE)), shake = hit * (1 - limp) * Mth.sin(t * 2.3f);
            pose.root.set(0.012f * shake, WAIST - 0.36f * down - 0.05f * limp, -0.06f * down - 0.05f * hit);
            float lean = 4 * down - 13 * hit + 16 * limp + 1.5f * shake;
            turn("hips", lean, 0, 1.5f * shake);
            turn("chest", -7 * hit + 12 * limp, 0, 2 * shake);
            turn("head", -20 * hit * (1 - limp) + 26 * limp + 3 * shake, 5 * hit * (1 - limp) * Mth.sin(t * 0.9f), 9 * limp);
            turn("jaw", 14 * hit * (1 - limp) + 20 * limp, 0, 0);
            both("leg", -lean - 4 * down, 0, 7 * down);
            both("shin", 92 * down, 0, 0);
            both("arm", 10 * down, 0, 30 * held + 8 * limp);
            pose.solve();
            boolean tied = killer() instanceof Paunch;
            for (int s = 1; s >= -1; s -= 2) {
                float pull = 0.03f * Mth.sin(t * 1.1f + s) * (1 - limp);
                if (tied) hand(s > 0, s * 0.62f + pull, 1.12f + pull, 0.16f, held);
                else hand(s > 0, s * 0.15f + 0.01f * shake, 1.12f, 0.42f, ramp(t, 8, 16) * (1 - ramp(in, 40, 70)));
            }
            apart(in);
        }

        // ---- the Ward

        /** Held against it, first with their face to all the others, and then with theirs outwards, like all the others. */
        private void sewn(float t) {
            float jerk = 0;
            for (int s : Ending.STITCHES) jerk = Math.max(jerk, ramp(t, s - 1, s + 1) * (1 - ramp(t, s + 1, s + 10)));
            boolean out = t >= cut();
            float in = ramp(t, Ending.GOES_IN, Ending.ONLY_FACE), limp = ramp(t, 150, 196), alive = 1 - limp, shake = alive * Mth.sin(t * 2.2f) * (0.3f + jerk), up = ramp(t, 0, 16);
            pose.root.set(0.015f * shake, WAIST + 1.62f + 0.34f * up + 0.14f * in, out ? 0.30f + 0.62f * in : -0.36f + 0.12f * up);
            turn("hips", out ? -8 * in : 8 * jerk, out ? 180 : 0, 4 * shake);
            turn("chest", out ? -10 * jerk * alive - 6 : -12 * jerk, 5 * shake, 4 * shake);
            turn("head", out ? -16 * jerk * alive + 12 * limp * (1 - ramp(t, Ending.ONLY_FACE, Ending.ONLY_FACE + 8)) + 5 * in : -14 + 10 * Mth.sin(t * 0.21f), 16 * alive * Mth.sin(t * 0.27f), 8 * shake + 10 * limp);
            turn("jaw", (out ? 20 * alive : 14) * (0.5f + 0.5f * jerk) + 12 * limp + 8 * ramp(t, Ending.ONLY_FACE + 4, Ending.ONLY_FACE + 14), 0, 0);
            both("leg", 14 * Mth.sin(t * 0.5f) * alive * (1 - in), 0, 10 + 14 * in);
            both("shin", 14 + 18 * in, 0, 0);
            pose.solve();
            float y = pose.root.y;
            for (int s = 1; s >= -1; s -= 2) {
                if (!out) hand(s > 0, s * (0.30f + 0.04f * shake), y + 0.72f + 0.06f * Mth.sin(t * 0.7f + s), 0.40f, up);
                else hand(s > 0, -s * (0.66f - 0.16f * in), y + 0.80f - 0.25f * in + 0.05f * shake, 0.26f + 0.75f * in, ramp(t, cut() + 6, cut() + 18)); // each where a thread has pulled it
            }
        }

        // ---- the Litter

        /** What each head has hold of: the left leg, the right arm, the left arm, the right leg. */
        private static final String[][] TAKEN = {{"leg_l", "shin_l"}, {"arm_r", "fore_r"}, {"arm_l", "fore_l"}, {"leg_r", "shin_r"}};
        private final Vector3f[] bites = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        private final Quaternionf[] torn = {new Quaternionf(), new Quaternionf(), new Quaternionf(), new Quaternionf()};

        /** Where the teeth of that head have to be, or null when it has let go. */
        @Nullable
        Vector3f held(int head, float partial) {
            float t = time(partial);
            if (kind != Kind.QUARTERED || t > Ending.GIVES) return null;
            pose(partial);
            return bites[head];
        }

        private void quartered(float t) {
            float up = ramp(t, 0, 14), limp = ramp(t, Ending.PARTED[2] - 4, Ending.PARTED[2] + 14), alive = 1 - limp, drop = Mth.clamp((t - Ending.PARTED[3]) / 11, 0, 1), fell = drop * drop, tug = 0;
            for (int s : new int[] {14, 30, 44, Ending.PARTED[1], Ending.PARTED[0], Ending.PARTED[2], Ending.PARTED[3]}) tug = Math.max(tug, ramp(t, s - 2, s + 2) * (1 - ramp(t, s + 3, s + 14)));
            float shake = alive * Mth.sin(t * 2.2f) * (0.3f + tug), swing = Mth.sin(t * 0.23f) * (1 - drop), leftArm = ramp(t, Ending.PARTED[2], Ending.PARTED[2] + 12) * (1 - drop), hang = ramp(t, Ending.PARTED[2], Ending.PARTED[2] + 16) * (1 - drop);
            pose.root.set(Mth.lerp(drop, 0.05f * swing + 0.03f * shake - 0.15f * hang, -0.05f), Mth.lerp(fell, WAIST + 0.80f * up - 0.10f * hang, 0.135f), Mth.lerp(drop, 0.12f * up + 0.06f * swing, 0.05f));
            // by the last leg only, the rest of them hangs from it
            turn("hips", (-14 + 6 * swing) * up * (1 - drop) - 88 * drop, 8 * swing, (5 * shake + 7 * swing) * (1 - drop) - 38 * hang);
            turn("chest", -9 * tug * alive + 14 * leftArm + 4 * shake, 6 * swing + 5 * shake, 6 * swing);
            turn("head", -22 * tug * alive + 30 * limp * (1 - drop) + 8 * drop, 14 * alive * Mth.sin(t * 0.35f) + 38 * drop, 12 * limp + 8 * shake);
            turn("jaw", 24 * alive * (0.5f + 0.5f * tug) + 12 * limp, 0, 0);
            pose.solve();
            // pulled out straight, each its own way
            float far = 0.75f + 0.25f * tug;
            Vector3f[] to = {new Vector3f(0.52f, pose.root.y - 0.55f, 0.62f), new Vector3f(-1.05f * far, pose.root.y + 0.78f, 0.42f), new Vector3f(1.05f * far, pose.root.y + 0.72f, 0.42f), new Vector3f(-0.42f, pose.root.y - 0.62f, 0.50f)};
            Vector3f[] back = {new Vector3f(0.40f, 2.75f, 0.75f), new Vector3f(-1.45f, 2.55f, 0.85f), new Vector3f(1.40f, 2.45f, 0.80f), new Vector3f(-0.55f, 1.35f, 0.75f)};
            Vector3f[] floor = {new Vector3f(0.85f, 0.115f, 0.95f), new Vector3f(-1.25f, 0.115f, 0.55f), new Vector3f(1.35f, 0.115f, 0.15f), new Vector3f(-0.55f, 0.115f, 1.25f)};
            for (int i = 0; i < 4; i++) {
                boolean arm = i == 1 || i == 2, left = i == 0 || i == 2;
                Vector3f end = arm ? left ? HAND_L : HAND_R : left ? FOOT_L : FOOT_R;
                String upper = TAKEN[i][0], lower = TAKEN[i][1];
                float gone = t - Ending.PARTED[i];
                if (gone <= 0) {
                    limb(upper, lower, end, to[i], new Vector3f(arm ? 0 : left ? 0.3f : -0.3f, arm ? -1 : 0.2f, arm ? -0.4f : 1), up);
                    int b = bone(lower);
                    torn[i].set(pose.globalRotation[b]);
                    bites[i].set(end).sub(EndingRenderer.bones.rest[b]).mul(0.8f).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]); // a little up from the end
                    from[i].set(end).sub(EndingRenderer.bones.rest[b]).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]);
                    continue;
                }
                // it has it now, and shakes it
                float give = Mth.clamp((t - Ending.GIVES - i * 2) / 10, 0, 1), snap = ramp(gone, 0, 9), worry = (1 - ramp(gone, 26, 44)) * (1 - give);
                Vector3f at = new Vector3f(from[i].lengthSquared() == 0 ? to[i] : from[i]).lerp(back[i], snap).add(0.16f * worry * Mth.sin(gone * 0.9f), 0.10f * worry * Mth.sin(gone * 1.3f), 0);
                Quaternionf turn = new Quaternionf(torn[i]).slerp(new Quaternionf().rotationZ((left ? 150 : -150) * DEG), snap).rotateLocalX(0.5f * worry * Mth.sin(gone * 0.9f - 0.8f));
                bites[i].set(at);
                if (give > 0) {
                    at.set(Mth.lerp(give, at.x, floor[i].x), Mth.lerp(give * give, at.y, floor[i].y), Mth.lerp(give, at.z, floor[i].z));
                    turn.slerp(new Quaternionf().rotationYXZ((40 + 95 * i) * DEG, 90 * DEG, 0), give);
                }
                loose(upper, lower, end, at, turn, 22 * (1 - give) + 8);
            }
        }

        private final Vector3f[] from = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};

        // ---- the Long Man

        /** Down they go. What they can still move tries everything. */
        private void piped(float t) {
            float d = Ending.sunk(t), pull = 0;
            for (int p : Ending.PULLS) pull = Math.max(pull, ramp(t, p, p + 2) * (1 - ramp(t, p + 3, p + 13)));
            float limp = ramp(t, Ending.PULLS[4] + 4, Ending.PULLS[5]), alive = 1 - limp, shake = alive * Mth.sin(t * 2.1f) * (0.4f + pull), panic = alive * ramp(t, 3, 12), sway = panic * (1 - ramp(d, 0.7f, 1.1f));
            pose.root.set(0.015f * shake, WAIST - d, 0.02f * sway * Mth.sin(t * 0.31f));
            turn("hips", 9 * sway * Mth.sin(t * 0.33f), 10 * d * Mth.sin(d * 4), 8 * sway * Mth.sin(t * 0.27f + 1));
            turn("chest", 16 * sway + 5 * shake - 12 * pull * alive, 6 * Mth.sin(d * 5) + 5 * shake, 4 * shake);
            turn("head", 24 * panic * (1 - ramp(d, 0.5f, 0.8f)) - 30 * pull * alive - 26 * limp, 14 * alive * panic * Mth.sin(t * 0.23f), 6 * shake + 16 * limp);
            turn("jaw", 22 * panic * (0.6f + 0.4f * pull) + 14 * limp, 0, 0);
            both("leg", 0, 0, -4 * ramp(d, 0, 0.3f));
            pose.solve();
            float grab = ramp(t, 8, 18) * (1 - ramp(d, 0.30f, 0.56f)), floor = ramp(d, 0.34f, 0.60f) * (1 - ramp(d, 1.02f, 1.24f)), up = ramp(d, 1.06f, 1.30f), y = pose.root.y;
            for (int s = 1; s >= -1; s -= 2) {
                float claw = 0.07f * Mth.sin(t * 0.55f + s) * alive;
                hand(s > 0, s * 0.17f, 0.52f + 0.05f * shake, 0.22f, grab);
                hand(s > 0, s * (0.46f + claw), 0.05f + 0.05f * Math.max(0, Mth.sin(t * 0.55f + s)), 0.24f + claw, floor);
                // drawn up past their ears by what they are being drawn into
                hand(s > 0, s * (0.16f + 0.05f * Mth.sin(t * 0.11f + s)), y + 0.98f, 0.06f + 0.05f * s, up);
            }
        }

        /** Everything has to fit through something as wide as a hand. Moves skinned vertices in this space. */
        void narrow(float[] v, float t) {
            float has = ramp(t, Ending.PULLS[0] - 1, Ending.PULLS[0] + 3);
            for (int s = 0; s < v.length; s += 6) {
                float x = v[s], y = v[s + 1], z = v[s + 2], r = Mth.sqrt(x * x + z * z);
                float most = 0.105f + (y < 0 ? 0 : 0.9f * y * y + 0.16f * y), swell = 1 + 0.10f * has * (float) Math.exp(-Mth.square((y - 0.42f) / 0.13f));
                if (r > most * 0.8f && y < 0.75f) {
                    float to = most * (0.8f + 0.2f * (1 - (float) Math.exp(-(r / most - 0.8f) / 0.2f)));
                    float k = Mth.lerp(has, 1, to / r);
                    // it does not go in smoothly
                    k *= 1 + 0.10f * has * Mth.sin((float) Mth.atan2(x, z) * 7 + y * 22) * Mth.clamp(y * 8, 0, 1) * Mth.clamp((r - most) * 6, 0, 1);
                    x *= k;
                    z *= k;
                }
                v[s] = x * swell;
                v[s + 2] = z * swell;
            }
        }

        /** Where the middle of their face is. */
        Vec3 face(float partial) {
            HoundPose p = pose(partial);
            int head = bone("head");
            Vector3f e = new Vector3f(0, 0.12f, 0.17f).rotate(p.globalRotation[head]).add(p.globalPosition[head]);
            return ending.out(e.x, e.y, e.z);
        }

        Vec3 wrist(boolean left, float partial) {
            HoundPose p = pose(partial);
            int b = bone(left ? "fore_l" : "fore_r");
            Vector3f e = new Vector3f(left ? HAND_L : HAND_R).add(0, 0.09f, 0).sub(EndingRenderer.bones.rest[b]).rotate(p.globalRotation[b]).add(p.globalPosition[b]);
            return ending.out(e.x, e.y, e.z);
        }

        /** When nothing joins the bones any more. */
        private void apart(float t) {
            if (t <= Ending.LOOSE) return;
            float after = Math.max(0, t - Ending.LOOSE - 8);
            float apart = ramp(t, Ending.LOOSE, Ending.LOOSE + 44);
            HoundMesh m = EndingRenderer.bones;
            for (int i = 0; i < m.boneCount; i++) {
                float a = i * 2.4f;
                pose.globalPosition[i].add(apart * 0.13f * Mth.sin(a), -apart * (0.05f + 0.06f * (i % 3)), apart * 0.05f * Mth.cos(a * 1.7f));
                pose.globalRotation[i].rotateXYZ(apart * 0.5f * Mth.sin(a + 1), apart * 0.7f * Mth.cos(a), apart * 0.5f * Mth.sin(a * 1.3f));
                if (after <= 0) continue;
                // and they sink to the bottom of it
                float[] h = HEAP[i];
                float d = ramp(after, (i % 4) * 2, 26 + (i % 5) * 2);
                Quaternionf lies = new Quaternionf().rotationYXZ(h[2] * DEG, h[3] * DEG, h[4] * DEG);
                pose.globalRotation[i].slerp(lies, d);
                // the middle of the piece, and not its joint, is what lies there
                Vector3f middle = new Vector3f(MIDDLE[i][0], MIDDLE[i][1], MIDDLE[i][2]).sub(m.rest[i]).rotate(pose.globalRotation[i]);
                pose.globalPosition[i].lerp(new Vector3f(h[0], h[5], h[1]).sub(middle), d);
            }
        }

        /** For each bone, in the order of body.py: x, z, and how it is turned on the floor, and how high its middle is. */
        private static final float[][] HEAP = {{0.04f, 0.27f, 20, -78, 0, 0.10f}, {-0.03f, 0.04f, 35, -84, 8, 0.13f}, {0.29f, -0.10f, 140, 18, 74, 0.17f}, {0.10f, -0.22f, 60, 170, 0, 0.05f},
                {0.39f, 0.16f, 70, 90, 0, 0.03f}, {0.53f, 0.36f, 10, 90, 0, 0.03f}, {0.19f, 0.50f, 105, 90, 0, 0.035f}, {0.04f, 0.65f, 35, 90, 0, 0.035f},
                {-0.36f, -0.00f, -35, 90, 0, 0.03f}, {-0.47f, 0.27f, -100, 90, 0, 0.03f}, {-0.19f, 0.44f, -20, 90, 0, 0.035f}, {-0.31f, 0.65f, -65, 90, 0, 0.035f}};
        private static final float[][] MIDDLE = {{0, -0.1f, 0}, {0, 0.24f, 0}, {0, 0.68f, 0}, {0, 0.52f, 0.06f}, {0.345f, 0.25f, 0}, {0.35f, -0.05f, 0}, {0.13f, -0.38f, 0}, {0.12f, -0.74f, 0},
                {-0.345f, 0.25f, 0}, {-0.35f, -0.05f, 0}, {-0.13f, -0.38f, 0}, {-0.12f, -0.74f, 0}};

        // ---- in a stomach

        private void digested(float partial, float t) {
            how().lie(pose, t, true, 1);
            HoundMesh m = EndingRenderer.bones;
            for (int i = 0; i < m.boneCount; i++) pose.globalPosition[i].add(0, Gut.UP, 0);
            if (t < Ending.VOMIT) return;
            // up again, a piece at a time; out of the Anaconda they come packed as tight as it had them
            float near = how() == Digestion.SNAKE ? 0.62f : 1;
            Vector3f from = lips(partial);
            for (int i = 0; i < m.boneCount; i++) {
                float u = Mth.clamp((t - Ending.VOMIT - i * 0.8f) / 13, 0, 1);
                float[] h = HEAP[i];
                Quaternionf lies = new Quaternionf().rotationYXZ(h[2] * DEG, h[3] * DEG, h[4] * DEG);
                pose.globalRotation[i].set(lies).rotateXYZ((1 - u) * (3 + i), (1 - u) * 2.2f * Mth.sin(i * 2.4f), 0);
                Vector3f middle = new Vector3f(MIDDLE[i][0], MIDDLE[i][1], MIDDLE[i][2]).sub(m.rest[i]).rotate(pose.globalRotation[i]);
                Vector3f at = new Vector3f(from).lerp(new Vector3f(h[0] * near, h[5], 0.27f + (h[1] - 0.27f) * near), u);
                at.y = Mth.lerp(u * u, from.y + 0.30f * u, h[5] + (1 - near) * 0.02f * i);
                pose.globalPosition[i].set(at).sub(middle);
            }
        }

        /** Where it opens its mouth. */
        Vector3f lips(float partial) {
            return killer() instanceof Swallower s ? local(s.getPosition(partial).add(s.mouth().yRot(-Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot) * DEG))) : new Vector3f(0, 1.2f, 1.6f);
        }

        /** Whether this piece of them is out yet. */
        boolean up(int bone, float t) {
            return t > Ending.VOMIT + bone * 0.8f && how().spares(bone);
        }

        // ---- the Viper

        /** 0 to 1: how hard it is tightening right now. */
        static float squeeze(float t) {
            float k = 0;
            for (int s : Ending.SQUEEZES) if (t > s) k = Math.max(k, ramp(t, s, s + 3) * (1 - 0.75f * ramp(t, s + 6, s + 20)));
            return Math.max(k, ramp(t, Ending.SNAP - 3, Ending.SNAP));
        }

        static float lifted(float t) {
            return 0.20f * ramp(t, 2, 26) * (1 - ramp(t, Ending.UNWIND, Ending.UNWIND + 8));
        }

        /** 0 to 1: how much of them has given way. Every breath out is one they do not get back. */
        static float crush(float t) {
            float k = 0.40f * ramp(t, Ending.SNAP - 1, Ending.SNAP + 2);
            for (int s : Ending.SQUEEZES) k += 0.15f * ramp(t, s, s + 4);
            return k;
        }

        private void crushed(float t) {
            float fight = ramp(t, 0, 5) * (1 - ramp(t, 74, 91)), snap = ramp(t, Ending.SNAP, Ending.SNAP + 2), limp = Math.max(snap, ramp(t, 74, 91) * 0.5f), tight = squeeze(t) * (1 - snap), crush = crush(t);
            float twitch = snap * (1 - ramp(t, Ending.SNAP + 4, Ending.SNAP + 24)) * Mth.sin(t * 2.3f), fall = Math.min(1, (float) Math.pow(ramp(t, Ending.UNWIND + 2, Ending.SLUMPED + 1), 1.5)), knees = Mth.sin(fall * Mth.PI), over = Math.signum(angle);
            pose.root.y += lifted(t);
            pose.root.y = Mth.lerp(fall, pose.root.y, 0.15f);
            pose.root.z -= 0.42f * fall;
            pose.root.x += 0.18f * fall * over;
            turn("hips", 2 * fight * Mth.sin(t * 0.45f) - 84 * fall, 14 * fall, 2 * fight * Mth.sin(t * 0.5f + 1) + 3 * twitch - 16 * knees);
            turn("chest", -5 * tight + 9 * snap * (1 - fall), 0, 13 * snap * over); // what holds it straight is broken
            turn("head", -20 * fight - 12 * tight + 34 * snap * (1 - fall) + 1.5f * tight * Mth.sin(t * 2.7f), 7 * fight * Mth.sin(t * 0.6f) + 34 * snap * over, -30 * snap * over + 3 * twitch);
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                turn("leg" + l, -5 * fight + 11 * fight * Mth.sin(t * 0.85f + (s > 0 ? 0 : 2.6f)) + 6 * twitch * s - 52 * knees, 0, (2 + (s * over > 0 ? 22 : 7) * fall) * s);
                turn("shin" + l, 26 * fight - 20 * fight * Mth.sin(t * 0.85f + (s > 0 ? 0.9f : 3.5f)) + 8 * limp + 88 * knees + 5 * twitch, 0, (s * over > 0 ? 38 * fall : 0) * s);
                turn("arm" + l, 5 * tight - 5 * twitch, 0, (s * over > 0 ? 30 : 74) * fall * s);
                turn("fore" + l, -16 * fight - 26 * tight - 8 * limp - 8 * twitch - (s * over > 0 ? -34 : 20) * fall, 0, -14 * tight * s);
            }
            pose.solve();
            // the shoulders go in with the rest
            for (int s = 1; s >= -1; s -= 2) {
                Vector3f in = new Vector3f(-0.115f * crush * s, -0.03f * crush, 0).rotate(pose.globalRotation[bone("chest")]);
                pose.globalPosition[bone(s > 0 ? "arm_l" : "arm_r")].add(in);
                pose.globalPosition[bone(s > 0 ? "fore_l" : "fore_r")].add(in);
            }
            // one arm is out, and does what it can
            float free = ramp(t, 3, 12) * (1 - ramp(t, 78, 93)), y = pose.root.y;
            hand(false, -0.10f + 0.05f * Mth.sin(t * 0.5f), y + 0.62f + 0.05f * Mth.sin(t * 0.8f), 0.56f + 0.04f * Mth.sin(t * 1.3f), free);
        }

        // ---- the Echo

        private final Vector3f headAt = new Vector3f();
        private final Quaternionf headTurn = new Quaternionf();

        private void behead(float t) {
            float jolt = ramp(t, 0, 2) * (1 - ramp(t, 3, 12)), kneel = ramp(t, Ending.KNEES, Ending.KNEES + 9), fall = (float) Math.pow(ramp(t, Ending.DOWN - 13, Ending.DOWN + 1), 1.6), sway = ramp(t, 4, 14) * (1 - kneel);
            float raked = 0;
            for (int hit : new int[] {Ending.AGAIN + 7, Ending.AGAIN + 29}) raked += ramp(t, hit - 1, hit + 1) * (1 - ramp(t, hit + 2, hit + 9));
            pose.root.y = Mth.lerp(fall, WAIST - 0.33f * kneel, 0.13f) + 0.05f * raked;
            pose.root.z = 0.04f * kneel + 0.18f * fall;
            turn("hips", -7 * jolt + 3 * sway * Mth.sin(t * 0.35f) + 9 * kneel * (1 - fall) + 88 * fall - 9 * raked, -10 * jolt * side + 10 * fall, 6 * sway * Mth.sin(t * 0.22f) + 7 * jolt * side + 7 * raked);
            turn("chest", 6 * kneel - 8 * raked, 0, -5 * jolt * side);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                turn("leg" + l, 2 * sway * s * Mth.sin(t * 0.3f) - 9 * kneel * (1 - fall), 0, (3 + 7 * fall) * s);
                turn("shin" + l, 3 * sway + 96 * kneel * (1 - fall) + 14 * fall, 0, 0);
                turn("arm" + l, 14 * jolt - (s > 0 ? 160 : 118) * fall, 0, (28 * jolt + 9 * kneel + 14 * fall) * s);
                turn("fore" + l, -26 * jolt - 14 * kneel - 20 * fall, 0, 0);
            }
            pose.solve();
            float feel = ramp(t, 7, 15) * (1 - ramp(t, Ending.KNEES - 1, Ending.KNEES + 9)); // they look for it
            for (int s = 1; s >= -1; s -= 2) hand(s > 0, s * 0.11f, WAIST + 0.60f + 0.03f * Mth.sin(t * 0.8f + s), 0.05f + 0.03f * Mth.sin(t * 0.6f), feel);

            // ---- and where it is
            float x1 = side * 0.80f * room, z1 = -1.15f * room, x2 = side * 0.95f * room, z2 = -1.60f * room, x3 = side * 1.05f * room, z3 = -1.80f * room, low = headFloor + 0.235f, y0 = WAIST + 0.703f;
            if (t < 15) {
                float u = t / 15;
                headAt.set(x1 * u, Mth.lerp(u, y0, low) + 4 * 0.42f * u * (1 - u), z1 * u);
            } else if (t < 25) {
                float u = (t - 15) / 10;
                headAt.set(Mth.lerp(u, x1, x2), low + 4 * 0.13f * u * (1 - u), Mth.lerp(u, z1, z2));
            } else {
                float u = ramp(t, 25, 40);
                headAt.set(Mth.lerp(u, x2, x3), low, Mth.lerp(u, z2, z3));
            }
            Vector3f to = new Vector3f(0, 0.55f, 0.35f).sub(x3, low, z3);
            float yaw = (float) Mth.atan2(to.x, to.z), pitch = (float) -Mth.atan2(to.y, Mth.sqrt(to.x * to.x + to.z * to.z)), u = 1 - Mth.square(1 - Mth.clamp(t / 38f, 0, 1));
            boolean steady = !ClientConfig.SHAKE.get() && this == mine();
            Quaternionf rest = new Quaternionf().rotationYXZ(yaw, pitch, steady ? 0 : side * 1.36f);
            // once over backwards, and on to its side
            headTurn.set(rest).rotateX(steady ? 0 : (1 - u) * -Mth.TWO_PI);
            headTurn.set(new Quaternionf().slerp(headTurn, ramp(t, 0, 7)));
            int head = bone("head"), jaw = bone("jaw");
            HoundMesh m = EndingRenderer.bones;
            pose.globalRotation[head].set(headTurn);
            pose.globalPosition[head].set(m.rest[head]).sub(0, 0.703f, 0).rotate(headTurn).add(headAt);
            headTurn.mul(new Quaternionf().rotateX(8 * DEG), pose.globalRotation[jaw]);
            pose.globalPosition[jaw].set(m.rest[jaw]).sub(m.rest[head]).rotate(headTurn).add(pose.globalPosition[head]);
        }

        // ---- the Inkhound

        private final Vector3f armFrom = new Vector3f(), legFrom = new Vector3f();
        private final Quaternionf armTurn = new Quaternionf(), legTurn = new Quaternionf();

        private void maul(float t) {
            float arm = ramp(t, 2, Ending.ARM_BITE) * (1 - ramp(t, Ending.ARM, Ending.ARM + 1)), pull = ramp(t, Ending.ARM_BITE + 4, Ending.ARM), fight = 1 - ramp(t, Ending.THROAT, Ending.THROAT + 6), dead = 1 - fight;
            float throat = ramp(t, Ending.THROAT - 3, Ending.THROAT) * (1 - ramp(t, Ending.THROAT + 6, Ending.THROAT + 12)), leg = ramp(t, Ending.LEG_BITE - 4, Ending.LEG_BITE) * (1 - ramp(t, Ending.LEG, Ending.LEG + 1)), drag = ramp(t, Ending.LEG_BITE, Ending.LEG);
            float after = Math.max(0, t - Ending.LEG), rock = leg * Mth.sin(t * 0.95f);
            pose.root.set(0.05f * arm * Mth.sin(t * 0.9f) + 0.06f * rock, 0.135f + 0.05f * arm * pull + 0.05f * throat * Math.abs(Mth.sin(t * 1.3f)) + 0.04f * Math.abs(rock), 0.16f + 0.40f * drag);
            turn("hips", -88 + 9 * arm * pull + 6 * throat, 0, 0);
            turn("hips", 0, 9 * arm * pull + 10 * rock, 7 * arm * Mth.sin(t * 0.9f) + 8 * rock);
            turn("chest", 14 * fight + 10 * throat * Mth.sin(t * 1.3f), 0, -6 * arm * pull);
            turn("head", 34 * fight - 10 * dead - 16 * throat, 10 * fight * Mth.sin(t * 0.7f) - 24 * dead + 14 * rock, 14 * dead);
            float kick = fight * (0.5f + 0.5f * arm);
            turn("leg_l", -20 * kick + 24 * kick * Mth.sin(t * 0.8f) - 4 * dead, 0, 7 + 14 * dead);
            turn("shin_l", 34 * kick - 22 * kick * Mth.sin(t * 0.8f + 0.8f) + 10 * dead, 0, 0);
            turn("leg_r", -24 * kick - 24 * kick * Mth.sin(t * 0.8f + 0.5f), 0, -7);
            turn("shin_r", 40 * kick + 22 * kick * Mth.sin(t * 0.8f + 1.2f), 0, 0);
            turn("arm_r", -6 * dead, 0, -10 - 62 * dead);
            turn("fore_r", -20 - 8 * dead, 0, 0);
            turn("arm_l", 0, 0, 14);
            pose.solve();

            Vector3f m = mouth;
            float shove = fight * (t < Ending.ARM ? 0.9f : 0.6f * ramp(t, Ending.ARM + 14, Ending.ARM + 20)), hurt = ramp(t, Ending.ARM, Ending.ARM + 5) * (1 - ramp(t, Ending.ARM + 14, Ending.ARM + 20));
            hand(false, m.x - 0.24f, m.y - 0.10f, m.z - 0.02f, shove);
            hand(false, 0.14f, 0.24f, 0.10f, 0.6f * hurt); // towards where the other one was
            if (t < Ending.ARM + 1) {
                limb("arm_l", "fore_l", HAND_L, new Vector3f(m), new Vector3f(0.9f, 0.3f, -0.3f), arm);
                armTurn.set(pose.globalRotation[bone("fore_l")]);
            } else thrown("arm_l", "fore_l", HAND_L, armTurn, armFrom, t - Ending.ARM, 9, new Vector3f(0.95f, 0.115f, 0.20f), 205);
            if (t < Ending.LEG + 1) {
                limb("leg_r", "shin_r", FOOT_R, new Vector3f(m), new Vector3f(-0.3f, 1, 0), leg);
                legTurn.set(pose.globalRotation[bone("shin_r")]);
            } else {
                thrown("leg_r", "shin_r", FOOT_R, legTurn, legFrom, after, kind.length - 30 - Ending.LEG, new Vector3f(-0.35f, 0.115f, 1.55f), 70);
            }
        }

        /** Stays in its mouth for a while, and then goes where it is thrown. */
        private void thrown(String upper, String lower, Vector3f end, Quaternionf held, Vector3f from, float t, float letsGo, Vector3f to, float yaw) {
            boolean left = upper.endsWith("l");
            if (t < letsGo) {
                from.set(mouth);
                loose(upper, lower, end, new Vector3f(mouth), new Quaternionf(held).slerp(new Quaternionf().rotationZ((left ? -100 : 100) * DEG), ramp(t, 0, 12)).rotateX(0.3f * Mth.sin(t * 0.9f) * (1 - ramp(t, 12, 40))), 14);
                return;
            }
            float u = Math.min(1, (t - letsGo) / 11f);
            Quaternionf lies = new Quaternionf().rotationYXZ(yaw * DEG, 90 * DEG, 0);
            Vector3f at = new Vector3f(from).lerp(to, u);
            if (from.lengthSquared() == 0) at.set(to);
            at.y = Mth.lerp(u * u, from.lengthSquared() == 0 ? to.y : from.y + 0.25f * u, to.y);
            loose(upper, lower, end, at, new Quaternionf(held).slerp(lies, ramp(u, 0, 1)), 14 * (1 - u) + 6);
        }

        // ---- the Guise

        // ---- the Likeness

        /** How much of the front of the head is still there: 0 is all of it. Ragged where it stopped. */
        private static float faceless(float t, float x, float y, float z) {
            if (t < Ending.CHEW || y < 0.47f) return 0;
            float edge = 0.02f + 0.035f * Mth.sin(x * 37 + y * 21) + 0.02f * Mth.sin(y * 63 + 1);
            return ramp(z, edge - 0.03f, edge + 0.03f) * ramp(t, Ending.CHEW, Ending.FACE_OFF - 6);
        }

        private void defaced(float t) {
            float in = ramp(t, 0, Ending.SHUT - 2), off = ramp(t, Ending.FACE_OFF - 1, Ending.FACE_OFF + 5), fall = Math.min(1, (float) Math.pow(ramp(t, Ending.FACE_OFF, Ending.FACE_DOWN + 1), 1.5)), bent = in * (1 - off);
            float fight = in * (1 - ramp(t, Ending.CHEW_AGAIN - 4, Ending.CHEW_AGAIN + 14)), jolt = 0, knees = Mth.sin(fall * Mth.PI), over = Math.signum(angle), alive = 1 - ramp(t, 126, 146), after = fall * alive;
            for (int s : new int[] {Ending.SHUT, Ending.CHEW, Ending.CHEW_AGAIN}) jolt += ramp(t, s - 1, s) * (1 - ramp(t, s + 1, s + 8));
            float limp = in * (1 - fight) * (1 - off), shiver = after * Mth.sin(t * 2.5f);
            pose.root.set(0.03f * jolt * Mth.sin(t * 2.1f) + 0.15f * fall * over, Mth.lerp(fall, WAIST + 0.05f * in - 0.10f * limp, 0.135f), -0.05f * bent - 0.55f * fall);
            turn("hips", 46 * bent + 5 * jolt * Mth.sin(t * 1.7f) - 86 * fall, 4 * fight * Mth.sin(t * 0.8f) + 8 * fall * over, 5 * fight * Mth.sin(t * 0.6f));
            turn("chest", 4 * bent + 1.5f * shiver - 7 * after * Math.max(0, Mth.sin(t * 0.4f)), 0, 0);
            turn("head", 2 * jolt * Mth.sin(t * 2.6f) + 10 * fall, 16 * fall * over, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                boolean near = s * over > 0;
                turn("leg" + l, -44 * bent + 18 * fight * Mth.sin(t * 0.85f + (s > 0 ? 0 : 2.8f)) - 6 * limp - 40 * knees + 2 * shiver, 0, (3 + (near ? 17 : 6) * fall) * s);
                turn("shin" + l, 14 * in * (1 - fall) + 24 * limp - 14 * fight * Mth.sin(t * 0.85f + (s > 0 ? 0.9f : 3.7f)) + 74 * knees + (near ? 0 : 14) * fall, 0, 0);
                turn("arm" + l, -50 * limp - (near ? 0 : 20) * fall, 0, (6 + (near ? 60 : 26) * fall) * s);
                turn("fore" + l, -18 * limp - (near ? 26 : 58) * fall - 4 * shiver, 0, 0);
            }
            pose.solve();
            // both hands against the ribs, for as long as there is any use in it
            for (int s = 1; s >= -1; s -= 2) hand(s > 0, s * 0.27f, 1.30f + 0.04f * Mth.sin(t * 1.3f + s), 0.56f + 0.03f * Mth.sin(t * 1.7f + s), fight);
            // then to where their face was
            HoundMesh m = EndingRenderer.bones;
            Vector3f face = new Vector3f(0, 0.70f, 0.27f).sub(m.rest[bone("head")]).rotate(pose.globalRotation[bone("head")]).add(pose.globalPosition[bone("head")]);
            float feel = ramp(t, Ending.FACE_DOWN + 6, Ending.FACE_DOWN + 16) * (1 - ramp(t, 130, 142));
            hand(over < 0, face.x + 0.02f * Mth.sin(t * 0.9f), face.y + 0.03f, face.z + 0.02f * Mth.sin(t * 0.7f), feel);
        }

        // ---- the Lodger

        private void folded(float t) {
            float fall = Math.min(1, (float) Math.pow(ramp(t, Ending.TIPPED - 4, Ending.LANDED + 1), 1.5)), over = Math.signum(angle), hop = 0.05f * Mth.sin(Mth.PI * ramp(t, Ending.LANDED, Ending.LANDED + 7)), slack = ramp(t, Ending.LANDED, Ending.LANDED + 26);
            pose.root.set(0.10f * fall * over, Mth.lerp(fall, 0.52f, 0.21f) + hop, (float) Mth.lerp(fall, Ending.LOCKER + 0.05, 0.12));
            turn("hips", 14 + 40 * fall, 180 + 24 * fall * over, 84 * fall * over);
            turn("chest", 104 - 26 * slack, 0, 16 * over);
            turn("head", 46 + 18 * slack, 38 * over, 44 * over);
            turn("jaw", 22, 0, 0);
            turn("leg_l", -146 + 30 * slack, 0, 20 + 12 * slack);
            turn("shin_l", 34, 0, 0);
            turn("leg_r", -150 + 12 * slack, 0, -8);
            turn("shin_r", -74 - 10 * slack, 0, -20); // knees do not go that way
            turn("arm_l", 92 + 24 * slack, 0, 26);
            turn("fore_l", 58, 0, 40);
            turn("arm_r", -128 + 34 * slack, 0, -18);
            turn("fore_r", -112, 0, 0);
            pose.solve();
        }

        private static final float[][] HOLES = {{0.12f, 0.30f, 0.12f}, {-0.13f, 0.18f, 0.12f}, {0.05f, 0.02f, 0.12f}, {-0.10f, 0.36f, -0.12f}, {0.13f, 0.12f, -0.12f}, {-0.12f, -0.42f, 0.1f}, {0.14f, -0.66f, 0}, {0.1f, 0.60f, 0.2f}, {-0.35f, 0.02f, 0}};

        private static float holes(float x, float y, float z) {
            float k = 0;
            for (float[] h : HOLES) k = Math.max(k, near(x, y, z, h[0], h[1], h[2], 0.10f));
            return k;
        }

        // ---- the Frost

        private void frozen(float t) {
            float f = Math.min(t, Ending.FROZEN), in = ramp(f, 0, 8), stiff = ramp(f, 26, Ending.FROZEN - 3), live = in * (1 - stiff), shake = live * Mth.sin(f * 2.4f);
            pose.root.y += 0.015f * in;
            turn("hips", -4 * in + 1.5f * shake, 3 * live * Mth.sin(f * 0.6f), 2 * live * Mth.sin(f * 0.5f));
            turn("chest", -9 * in + 2 * shake, 0, 2 * live * Mth.sin(f * 0.7f));
            turn("head", -19 * in + 2.5f * shake, 5 * live * Mth.sin(f * 0.55f), 4 * live * Mth.sin(f * 0.9f));
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                turn("leg" + l, (s > 0 ? -5 : 5) * in + 2 * shake * s, 0, 5 * in * s);
                turn("shin" + l, 5 * in + 7 * live * Math.max(0, Mth.sin(f * 0.7f + s)), 0, 0);
            }
            pose.solve();
            // both hands go up to it, and one of them gets there
            hand(true, 0.24f + 0.03f * live * Mth.sin(f * 1.1f), 1.44f + 0.04f * live * Mth.sin(f * 1.5f), 0.58f, in);
            hand(false, -0.13f + 0.03f * live * Mth.sin(f * 1.3f), 1.70f + 0.05f * live * Mth.sin(f * 0.9f), 0.56f, in);
        }

        /** Where on them they come apart, and what is not to be parted. The last number is which piece it goes with. The first two pieces stay standing, and the third is the one it keeps. */
        private static final float[][] SEEDS = {{0.12f, -0.74f, 0, 0}, {0.12f, -0.90f, 0, 0}, {-0.12f, -0.70f, 0, 1}, {-0.12f, -0.90f, 0, 1}, {-0.35f, 0.14f, 0, 2}, {-0.35f, -0.12f, 0, 2}, {-0.34f, 0.40f, 0, 3}, {0.34f, 0.41f, 0, 4}, {0.35f, 0.18f, 0.02f, 5}, {0.35f, -0.12f, 0, 6},
                {0.13f, 0.88f, 0.08f, 7}, {-0.12f, 0.80f, -0.10f, 8}, {-0.10f, 0.58f, 0.14f, 9}, {0.12f, 0.58f, -0.06f, 10}, {0.10f, 0.34f, 0.05f, 11}, {-0.12f, 0.36f, 0.02f, 12}, {0.02f, 0.14f, 0.02f, 13}, {0.14f, -0.05f, 0, 14}, {-0.13f, -0.08f, 0.02f, 15}, {0.11f, -0.32f, 0, 16}, {-0.12f, -0.30f, 0.02f, 17}, {0.13f, -0.52f, -0.02f, 18}, {-0.11f, -0.50f, 0, 19}};
        private static final int PARTS = 20, KEPT = 2;
        private static final Map<float[], int[]> CHUNKS = new java.util.WeakHashMap<>();
        /** The middle of each piece as it stood. */
        private Vector3f[] middle;

        static int chunk(float x, float y, float z) {
            float jx = x + 0.022f * Mth.sin(y * 61 + z * 47), jy = y + 0.030f * Mth.sin(x * 53 + z * 39 + 1), jz = z + 0.020f * Mth.sin(x * 43 + y * 57), best = 1e9f;
            int at = 0;
            for (float[] s : SEEDS) {
                float d = Mth.square(jx - s[0]) + Mth.square(jy - s[1]) + Mth.square(jz - s[2]) * 0.7f;
                if (d < best) {
                    best = d;
                    at = (int) s[3];
                }
            }
            return at;
        }

        /** Every piece where it is by now. Moves skinned vertices in this space. together: how many of them stay together, 6 for the skin, which says where the pieces are, and 1 for the flesh. */
        void smash(float[] rest, float[] v, float t, int together, float partial) {
            int[] of = CHUNKS.computeIfAbsent(rest, r -> {
                int[] c = new int[r.length / 8];
                for (int i = 0; i < c.length; i++) {
                    if (together == 1) c[i] = chunk(r[i * 8], r[i * 8 + 1], r[i * 8 + 2]);
                    else if (i % together == 0) c[i] = chunk((r[i * 8] + r[i * 8 + 16]) / 2, (r[i * 8 + 1] + r[i * 8 + 17]) / 2, (r[i * 8 + 2] + r[i * 8 + 18]) / 2);
                    else c[i] = c[i - i % together];
                }
                return c;
            });
            if (middle == null) {
                if (together != 6) return;
                middle = new Vector3f[PARTS];
                int[] n = new int[PARTS];
                for (int i = 0; i < PARTS; i++) middle[i] = new Vector3f();
                for (int i = 0; i < of.length; i++) {
                    middle[of[i]].add(v[i * 6], v[i * 6 + 1], v[i * 6 + 2]);
                    n[of[i]]++;
                }
                for (int i = 0; i < PARTS; i++) middle[i].div(Math.max(1, n[i]));
            }
            Quaternionf[] turn = new Quaternionf[PARTS];
            Vector3f[] to = new Vector3f[PARTS];
            float[] size = new float[PARTS];
            for (int i = 0; i < PARTS; i++) piece(i, t, partial, turn[i] = new Quaternionf(), to[i] = new Vector3f(), size);
            System.arraycopy(to, 0, now, 0, PARTS);
            Vector3f p = new Vector3f();
            for (int i = 0; i < of.length; i++) {
                int c = of[i], s = i * 6;
                p.set(v[s], v[s + 1], v[s + 2]).sub(middle[c]).mul(size[c]).rotate(turn[c]).add(to[c]);
                v[s] = p.x;
                v[s + 1] = p.y;
                v[s + 2] = p.z;
                p.set(v[s + 3], v[s + 4], v[s + 5]).rotate(turn[c]);
                v[s + 3] = p.x;
                v[s + 4] = p.y;
                v[s + 5] = p.z;
            }
        }

        /** The middle of every piece as it is now. */
        final Vector3f[] now = new Vector3f[PARTS];

        private static float chance(int i, int k) {
            double n = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453;
            return (float) (n - Math.floor(n));
        }

        private void piece(int i, float t, float partial, Quaternionf turn, Vector3f to, float[] size) {
            Vector3f from = middle[i];
            size[i] = 1;
            to.set(from);
            float since = t - Ending.SMASH;
            if (since <= 0) return;
            if (i < 2) { // the feet were frozen to the floor. One of them lets go later
                float over = i == 0 ? 0 : (float) Math.pow(ramp(t, Ending.SMASH + 18, Ending.SMASH + 30), 1.7), jolt = 5 * Mth.sin(since * 2.2f) * Math.max(0, 1 - since / 9);
                turn.rotationXYZ((jolt * 0.5f - 84 * over) * DEG, 0, (jolt + 10 * over) * DEG);
                to.set(from.x, 0, from.z).add(new Vector3f(0, from.y, 0).rotate(turn));
                to.y += 0.10f * over;
                return;
            }
            // the tails come from its left, and take them that way
            float up = Mth.clamp(from.y / 1.9f, 0.1f, 1), lasts = 8 + 5 * up + 3 * chance(i, 1), u = Math.min(1, since / lasts), low = 0.085f + 0.03f * chance(i, 2);
            Vector3f lies = i == KEPT ? new Vector3f(-0.34f, 0.10f, 0.20f) : new Vector3f(from.x * 1.6f + 0.15f + (0.35f + 1.25f * up) * (0.35f + chance(i, 3)) * (chance(i, 6) < 0.22f ? -0.6f : 1), low, from.z - 0.25f - (0.3f + 1.1f * up) * chance(i, 4));
            Vector3f axis = new Vector3f(chance(i, 7) - 0.5f, chance(i, 8) - 0.5f, chance(i, 9) - 0.5f).normalize();
            float all = (i == KEPT ? 1.45f : 2.5f + 5 * chance(i, 5)), slide = 1 - Mth.square(1 - Math.min(1, since / (lasts + 9)));
            to.set(from).lerp(lies, Math.min(1, 0.82f * u + 0.18f * slide));
            float hop = since > lasts && since < lasts + 6 ? 0.07f * up * Mth.sin((since - lasts) / 6 * Mth.PI) : 0;
            to.y = Mth.lerp(u * u, from.y + 0.28f * u * up, lies.y) + hop;
            if (i == KEPT) axis.set(0.1f, 0.2f, 1).normalize();
            turn.rotationAxis(all * Math.min(1, 0.85f * u + 0.15f * slide), axis);
            if (i == KEPT && t > Ending.PICK - 1) carried(t, partial, turn, to, size);
        }

        /** Up off the floor in its hand, and then in among the others. */
        private void carried(float t, float partial, Quaternionf turn, Vector3f to, float[] size) {
            size[KEPT] = t > kind.length - 2 ? 0 : 1;
            if (!(killer() instanceof Frost frost) || !(frost.clientAnimation instanceof ButcherAnimator animator)) return;
            HoundPose p = animator.pose;
            float yaw = -Mth.rotLerp(partial, frost.yBodyRotO, frost.yBodyRot) * DEG, back = ending.getYRot() * DEG, up = ramp(t, Ending.PICK - 1, Ending.PICK + 8), in = ramp(t, Ending.STUCK - 2, Ending.STUCK + 4), deep = ramp(t, Ending.STUCK + 2, Ending.STUCK + 26);
            Vec3 at = frost.getPosition(partial);
            Quaternionf facing = new Quaternionf().rotationY(yaw + back);
            int hand = animator.bone("fing_l"), tail = animator.bone("t3_l");
            Vector3f grip = local(at.add(new Vec3(p.globalPosition[hand]).yRot(yaw))), root = local(at.add(new Vec3(p.globalPosition[tail]).yRot(yaw)));
            Quaternionf held = new Quaternionf(facing).mul(p.globalRotation[hand]).rotateZ(0.4f), stuck = new Quaternionf(facing).mul(p.globalRotation[tail]).rotateZ(2.2f);
            Vector3f out = new Vector3f(0.30f - 0.22f * deep, 0.20f - 0.14f * deep, -0.12f).rotate(new Quaternionf(facing).mul(p.globalRotation[tail])).add(root);
            to.lerp(grip, up).lerp(out, in);
            turn.slerp(held, up).slerp(stuck, in);
        }

        // ---- the Cast

        private void poured(float t) {
            float in = ramp(t, 0, 8), up = ramp(t, 4, Ending.FACE_UP), stiff = ramp(t, Ending.POURS + 14, Ending.STOPS - 4), full = ramp(t, Ending.POURS, Ending.POURS + 6), live = in * (1 - stiff), legs = 1 - ramp(t, Ending.STOPS - 26, Ending.STOPS + 4);
            float f = Math.min(t, Ending.STOPS), shake = live * Mth.sin(f * (2.1f + 0.8f * full));
            float sag = ramp(t, Ending.POURS + 2, Ending.POURS + 30); // the knees go, and that is as far as they get
            pose.root.y -= 0.15f * sag;
            turn("hips", -3 * in + 1.2f * shake, 4 * live * Mth.sin(f * 0.6f), 2 * live * Mth.sin(f * 0.5f));
            turn("chest", -10 * up + 2.4f * shake * (0.5f + full), 3 * live * Mth.sin(f * 0.8f), 2 * live * Mth.sin(f * 0.7f));
            turn("head", -46 * up + 2.2f * shake, 7 * live * (1 - up) * Mth.sin(f * 0.7f), 4 * live * Mth.sin(f * 0.9f));
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                turn("leg" + l, (s > 0 ? -7 : 6) * in - (s > 0 ? 38 : 24) * sag + 3 * shake * s * legs, 0, 5 * in * s);
                turn("shin" + l, 7 * in + (s > 0 ? 58 : 66) * sag + 12 * in * legs * Math.max(0, Mth.sin(f * 0.8f + s)), 0, 0);
            }
            pose.solve();
            // both on the wrist that has them, then one of them on nothing at all
            float lets = ramp(t, Ending.POURS + 4, Ending.POURS + 22);
            hand(true, 0.24f - 0.02f * shake, 1.36f - 0.12f * sag + 0.03f * live * Mth.sin(f * 1.4f) + 0.18f * lets, 0.42f + 0.10f * lets, in);
            hand(false, -0.10f - 0.24f * lets + 0.02f * shake, 1.33f - 0.10f * sag + 0.03f * live * Mth.sin(f * 1.1f) + 0.02f * lets, 0.40f + 0.06f * lets, in);
        }

        /** 0 to a half: how much of it there has run over; from there to one: how far that has gone cold. */
        private static float iron(float t, float x, float y, float z) {
            boolean arm = Math.abs(x) > 0.2355f && y < 0.4687f;
            float down = (0.80f - y) * 27 + (z < 0 ? 5 : 0) + (arm ? 7 : 0), over = Mth.clamp((t - Ending.POURS - 1 - down) / 13, 0, 1);
            return over < 1 ? over * 0.5f : 0.5f + 0.5f * ramp(t, Ending.STOPS + (arm || y < -0.2f ? 2 : 14), Ending.STOPS + (arm || y < -0.2f ? 60 : 88));
        }

        // ---- the Brood Mother, and hers

        private void filled(float t) {
            boolean held = ending.heldUp();
            float lay = held ? ramp(t, 58, Ending.LAID) : ramp(t, 8, 34), up = held ? ramp(t, 0, 8) * (1 - lay) : 0, alive = 1 - ramp(t, Ending.LAID, Ending.STILL), fight = alive * (1 - 0.6f * lay), over = Math.signum(angle);
            float bit = 0, push = brood(t), jolt = ramp(t, Ending.HATCHED - 1, Ending.HATCHED + 1) * (1 - ramp(t, Ending.HATCHED + 3, Ending.HATCHED + 16)), move = ramp(t, Ending.STILL + 10, Ending.HATCHED) * (1 - ramp(t, Ending.HATCHED + 4, Ending.HATCHED + 20));
            for (int[] c : Ending.CLIMBS) bit += ramp(t, c[0], c[0] + 2) * (1 - ramp(t, c[0] + 4, c[0] + 14));
            float shake = fight * Mth.sin(t * 2.1f), stir = move * Mth.sin(t * 0.8f); // it is not they who are moving
            pose.root.set(0.012f * shake, Mth.lerp(held ? ramp(t, 0, 6) : 1, WAIST, Ending.lying(t, held)) + 0.02f * push + 0.05f * jolt, held ? Mth.lerp(lay, 0.44f * ramp(t, 0, 6), 0.10f) : 0.10f * lay);
            turn("hips", -88 * lay - 6 * bit * (1 - lay), 5 * fight * Mth.sin(t * 0.5f) + 3 * stir, 5 * fight * Mth.sin(t * 0.7f));
            turn("chest", -9 * bit + 3 * shake - 13 * push * lay - 14 * jolt, 4 * stir, 6 * fight * Mth.sin(t * 0.63f));
            turn("head", -12 * fight + 15 * bit + 2 * shake + 9 * push * lay, 14 * fight * Mth.sin(t * 0.4f) + 30 * (1 - alive) * over + 5 * stir, 9 * (1 - alive) * over);
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                boolean near = s * over > 0;
                float kick = fight * Mth.sin(t * 0.8f + (s > 0 ? 0 : 2.7f));
                turn("leg" + l, -8 * up + 22 * kick - (near ? 4 : 16) * lay * alive, 0, (4 + (near ? 16 : 7) * lay) * s);
                turn("shin" + l, 20 * up + 14 * fight - 16 * kick + (near ? 6 : 24) * lay * (0.4f + 0.6f * alive) + 5 * stir, 0, 0);
                turn("arm" + l, -20 * fight - 12 * bit + 4 * stir, 0, (12 + (near ? 50 : 26) * lay) * s);
                turn("fore" + l, -34 * fight - (near ? 16 : 34) * lay, 0, 0);
            }
            pose.solve();
            // at the ones on them, and it is not enough
            float y = pose.root.y, grab = fight * ramp(t, Ending.CLIMBS[0][0] + 3, Ending.CLIMBS[0][0] + 10) * (1 - lay);
            hand(true, 0.13f + 0.02f * shake, y + 0.36f, pose.root.z + 0.26f, grab);
            hand(false, -0.18f, y + 0.42f + 0.02f * shake, pose.root.z + 0.24f, grab * ramp(t, Ending.CLIMBS[1][0] + 2, Ending.CLIMBS[1][0] + 9));
        }

        /** 0 to 1: how full of them they are. */
        private static float brood(float t) {
            return Math.max(0, 0.30f * ramp(t, Ending.CLIMBS[0][1], Ending.STILL + 6) + 0.70f * ramp(t, Ending.STILL + 6, Ending.HATCHED - 2) + 0.07f * ramp(t, Ending.STILL, Ending.HATCHED) * Mth.sin(t * 0.7f)) * (1 - ramp(t, Ending.HATCHED, Ending.HATCHED + 4));
        }

        /** Where on them each of the small ones goes in: the bone, the place on it, and where it comes from. */
        private static final float[][] INTO = {{0.11f, 0.19f, 0.15f, 0.9f, -0.5f}, {-0.10f, 0.25f, 0.15f, -1.0f, 0.1f}, {0.02f, 0.06f, 0.16f, 0.3f, -1.3f}};

        /** Draws the small ones, until they are in. */
        void climbers(HoundPose pose, float t, com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
            int chest = bone("chest");
            for (int i = 0; i < Ending.CLIMBS.length; i++) {
                int on = Ending.CLIMBS[i][0], in = Ending.CLIMBS[i][1];
                boolean there = i == 0 && !ending.heldUp(); // it has been on them since before this began
                if (t < on - 14 && !there || t >= in) continue;
                float climb = there ? 1 : ramp(t, on - 14, on), dig = ramp(t, in - 16, in);
                float[] w = INTO[i];
                Vector3f out = new Vector3f(0, 0, 1).rotate(pose.globalRotation[chest]), at = new Vector3f(w[0], w[1], w[2] - 0.02f - 0.20f * dig).sub(EndingRenderer.bones.rest[chest]).rotate(pose.globalRotation[chest]).add(pose.globalPosition[chest]);
                Vector3f from = new Vector3f(w[3], 0, w[4]), where = new Vector3f(from).lerp(at, climb);
                where.y = Mth.lerp(climb * climb, 0, at.y) + 0.35f * Mth.sin(climb * Mth.PI);
                // it faces what it is going into: head first, back to the world
                Quaternionf ground = new Quaternionf().rotationY((float) Mth.atan2(at.x - from.x, at.z - from.z)), onto = new Quaternionf(pose.globalRotation[chest]).rotateY((i - 1) * 0.6f).rotateX((66 - 30 * dig) * DEG).rotateY(Mth.PI);
                stack.pushPose();
                stack.translate(where.x + out.x * 0.02f, where.y, where.z);
                stack.mulPose(ground.slerp(onto, climb));
                float size = (1 - 0.45f * dig) * (1 - 0.22f * climb); // any bigger and they would be in their eyes
                stack.scale(size, size, size);
                CrawlerRenderer.prop(climb < 1 ? "run" : "bite", climb < 1 ? t / 7.2f : 0.38f + 0.40f * ((t * 0.06f + i * 0.3f) % 1), stack, buffers, light);
                stack.popPose();
            }
        }

        /** When whatever is in them comes out. */
        private float bursts() {
            return kind == Kind.BROOD ? Ending.HATCHED : kind == Kind.HATCH ? Ending.EGGS_OUT : Ending.BURST;
        }

        // ---- the Outgrowth

        /** 0 to 1: how hard it is coming up. */
        private static float heaving(float t) {
            float k = 0.7f * ramp(t, Ending.KNELT - 2, Ending.KNELT + 2) * (1 - ramp(t, Ending.KNELT + 3, Ending.KNELT + 8));
            for (int[] s : Ending.SURGES) k = Math.max(k, ramp(t, s[0] - 5, s[0]) * (1 - ramp(t, s[1], s[1] + 6)));
            return k;
        }

        private void born(float t) {
            float kneel = ramp(t, 1, Ending.KNELT), up = ramp(t, Ending.HOWL - 3, Ending.HOWL + 8), over = Math.signum(angle), fall = Math.min(1, (float) Math.pow(ramp(t, Ending.TOPPLE, Ending.FLAT + 1), 1.4)), bent = kneel * (1 - up), h = heaving(t);
            float burst = ramp(t, Ending.BURST - 1, Ending.BURST + 2), limp = ramp(t, Ending.BURST + 12, Ending.BURST + 34), push = burst * (1 - limp), alive = 1 - limp, shake = up * alive * Mth.sin(t * 2.3f), crawl = burst * (1 - ramp(t, Ending.BURST + 46, Ending.BURST + 56));
            pose.root.set(0.01f * shake + 0.025f * crawl * Mth.sin(t * 0.7f) + 0.10f * fall * over, Mth.lerp(fall, WAIST - 0.36f * kneel, 0.135f), -0.10f * kneel - 0.05f * up - 0.30f * fall);
            float lean = 46 * bent + 10 * h - 14 * up * (1 - fall) - 9 * push - 72 * fall + 5 * limp * (1 - fall) + 4 * crawl * Mth.sin(t * 0.55f), side = 3 * crawl * Mth.sin(t * 0.8f);
            turn("hips", lean, 7 * fall * over, side);
            turn("chest", 20 * bent + 8 * h - 14 * up * (1 - limp) - 8 * push + 1.5f * shake, 0, 3 * bent * Mth.sin(t * 0.1f));
            turn("head", 12 * bent + 6 * h * Mth.sin(t * 1.5f) - 40 * up * (1 - ramp(t, Ending.HOWL + 12, Ending.HOWL + 22)) + 26 * ramp(t, Ending.HOWL + 12, Ending.HOWL + 22) * (1 - burst) - 34 * push - 30 * limp + 2 * shake, 6 * up * alive * Mth.sin(t * 0.5f), 9 * limp * over);
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                boolean near = s * over > 0;
                turn("leg" + l, -(lean) * (1 - fall) - 4 * kneel * (1 - fall) - (near ? 0 : 14) * fall, 0, (6 * kneel + (near ? 14 : 4) * fall) * s);
                turn("shin" + l, 92 * kneel * (1 - fall) + (near ? 14 : 40) * fall, 0, 0);
                turn("arm" + l, 26 * push - 14 * limp * (1 - fall), 0, (12 * up + 62 * push + 10 * limp + (near ? 52 : 30) * fall) * s);
                turn("fore" + l, -14 * up * (1 - limp) - 26 * push, 0, 0);
            }
            pose.solve();
            float floor = bent * ramp(t, 6, Ending.KNELT + 2), hold = ramp(t, Ending.HOWL + 8, Ending.HOWL + 18) * (1 - ramp(t, Ending.BURST - 2, Ending.BURST + 1));
            for (int s = 1; s >= -1; s -= 2) {
                hand(s > 0, s * 0.30f, 0.05f, 0.66f, floor);
                hand(s > 0, s * 0.13f + 0.01f * shake, 0.80f, 0.24f + 0.10f * swollen(t), hold); // as if it could be kept in
            }
        }

        /** 0 to 1: how full of it they are. */
        private static float swollen(float t) {
            return Math.max(0, 0.35f * ramp(t, 50, 90) + 0.65f * ramp(t, Ending.HOWL, Ending.BURST - 2) + 0.10f * ramp(t, Ending.HOWL, Ending.HOWL + 10) * Mth.sin(t * 0.8f)) * (1 - ramp(t, Ending.BURST, Ending.BURST + 4));
        }

        // ---- the Weaver's eggs

        /** What they do before they are out: nothing for a moment, and then all of it. */
        private static float full(float t) {
            return (0.42f + 0.10f * ramp(t, Ending.LAIN, Ending.LAIN + 8) + 0.48f * ramp(t, Ending.WRITHE - 6, Ending.EGGS_OUT - 2) + 0.08f * ramp(t, Ending.LAIN, Ending.WRITHE) * Mth.sin(t * 0.9f)) * (1 - 0.9f * ramp(t, Ending.EGGS_OUT, Ending.EGGS_OUT + 5));
        }

        private void hatched(float t) {
            float down = Math.min(1, (float) Math.pow(ramp(t, 0, Ending.LAIN), 1.5)), knees = Mth.sin(down * Mth.PI), wild = ramp(t, Ending.WRITHE - 4, Ending.WRITHE + 6) * (1 - ramp(t, Ending.EGGS_OUT + 2, Ending.EGGS_STILL)), alive = 1 - ramp(t, Ending.EGGS_OUT + 8, Ending.EGGS_STILL), over = Math.signum(angle);
            float arch = wild * (0.55f + 0.45f * Mth.sin(t * 0.52f)) * (1 - 0.8f * ramp(t, Ending.EGGS_OUT - 14, Ending.EGGS_OUT - 4)) + 0.25f * ramp(t, Ending.EGGS_OUT - 5, Ending.EGGS_OUT) * (1 - ramp(t, Ending.EGGS_OUT + 2, Ending.EGGS_OUT + 14)), shiver = down * alive * Mth.sin(t * 2.6f), eaten = ramp(t, Ending.EGGS_STILL, Ending.EGGS_STILL + 10) * Math.max(0, Mth.sin(t * 0.7f)) * Math.max(0, Mth.sin(t * 0.23f)); // what is left moves when they pull at it
            pose.root.set(0.012f * wild * Mth.sin(t * 1.3f), Mth.lerp(down, WAIST, 0.135f) + 0.10f * arch + 0.01f * eaten, 0);
            turn("hips", -88 * down + 12 * arch, 4 * wild * Mth.sin(t * 0.8f), 3 * eaten);
            turn("chest", 10 * (1 - down) - 22 * arch + 1.4f * shiver, 0, 5 * wild * Mth.sin(t * 0.67f) + 2 * eaten);
            turn("head", 34 * down * alive * (1 - ramp(t, Ending.WRITHE - 2, Ending.WRITHE + 4)) - 20 * arch - 8 * (1 - alive), 13 * wild * Mth.sin(t * 0.61f) + 24 * over * (1 - alive), 0);
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                float kick = wild * Mth.sin(t * 0.71f + (s > 0 ? 0 : 2.4f));
                turn("leg" + l, -52 * knees - 10 * down * alive - 24 * wild - 20 * kick, 0, (5 + 5 * (1 - alive)) * s);
                turn("shin" + l, 88 * knees + 22 * down * alive + 34 * wild + 24 * kick, 0, 0);
                turn("arm" + l, 8 * (1 - alive), 0, (10 * knees + 46 * wild + 30 * (1 - alive)) * s);
                turn("fore" + l, -34 * wild - 18 * (1 - alive), 0, 0);
            }
            pose.solve();
            float hold = ramp(t, 2, 12) * (1 - ramp(t, Ending.EGGS_OUT - 8, Ending.EGGS_OUT - 1)), y = Mth.lerp(down, WAIST + 0.12f, 0.33f), z = Mth.lerp(down, 0.22f, -0.12f), out = 0.13f * full(t);
            for (int s = 1; s >= -1; s -= 2) hand(s > 0, s * 0.11f + 0.02f * wild * Mth.sin(t * 1.1f + s), y + down * out, z + (1 - down) * out + 0.05f * s * down, hold);
        }

        /** What is inside pushes against the front of them. Moves skinned vertices in this space. */
        void swell(float[] rest, float[] v, float t) {
            float k = kind == Kind.HATCH ? full(t) : kind == Kind.BROOD ? 1.25f * brood(t) : swollen(t);
            bulge(pose, rest, v, k, ramp(t, bursts() - 1, bursts() + 5), t);
        }

        static void bulge(HoundPose pose, float[] rest, float[] v, float k, float split, float t) {
            if (k <= 0 && split <= 0) return;
            Quaternionf turn = pose.globalRotation[EndingRenderer.bones.bone.get("chest")];
            Vector3f ahead = new Vector3f(0, 0, 1).rotate(turn), left = new Vector3f(1, 0, 0).rotate(turn);
            for (int i = 0; i < v.length / 6; i++) {
                float x = rest[i * 8], y = rest[i * 8 + 1], z = rest[i * 8 + 2];
                if (Math.abs(x) > 0.2355f && y < 0.4687f || y > 0.4687f || y < -0.24f || z < -0.02f) continue;
                float d = (float) Math.exp(-Mth.square(x / 0.16f) - Mth.square((y - 0.11f) / 0.17f)), limbs = Math.max(0, Mth.sin(x * 34 + t * 0.55f) * Mth.sin(y * 29 - t * 0.41f + 1)), out = k * d * (0.15f + 0.085f * limbs) + split * d * 0.07f, wide = split * d * 0.06f * Math.signum(x);
                int s = i * 6;
                v[s] += ahead.x * out + left.x * wide;
                v[s + 1] += ahead.y * out + left.y * wide;
                v[s + 2] += ahead.z * out + left.z * wide;
            }
        }

        /** The way out it made, and what it took with it when it had room to turn round. */
        private float opened(float t, float x, float y, float z, boolean flesh) {
            float k = ramp(t, bursts() - 2, bursts() + 5);
            if (k <= 0 || z < 0 || Math.abs(x) > 0.2355f || y > 0.4687f) return flesh ? 0 : 0.10f * (kind == Kind.BROOD ? brood(t) : kind == Kind.HATCH ? full(t) : swollen(t)) * (z > 0.05f && y < 0.46f ? 1 : 0);
            float r = Mth.sqrt(Mth.square(x / 0.155f) + Mth.square((y - 0.12f) / 0.23f)) + 0.16f * Mth.sin(6 * (float) Mth.atan2(y - 0.12f, x) + 1) + 0.09f * Mth.sin(x * 71 + y * 53);
            return Mth.clamp((k * (flesh ? 0.92f : 1.12f) - r) * 3.2f + 0.45f, 0, 1);
        }

        /** How far down their back it is open. */
        private static float slitY(float t) {
            return Mth.lerp(ramp(t, Ending.SLIT, Ending.PEEL - 6), 0.62f, -0.30f);
        }

        private static float slit(float t, float x, float y, float z) {
            if (t < Ending.SLIT || z > -0.08f || y < slitY(t)) return 0;
            return Mth.clamp(1.3f - Math.abs(x) / 0.055f, 0, 1) * ramp(y - slitY(t), 0, 0.12f);
        }

        private void flayed(float t) {
            float lift = 0.22f * ramp(t, 0, 10), arch = ramp(t, Ending.SLIT - 1, Ending.SLIT + 4) * (1 - ramp(t, Ending.PEEL + 20, Ending.OFF)), pull = ramp(t, Ending.PEEL, Ending.PEEL + 14) * (1 - ramp(t, Ending.OFF - 4, Ending.OFF + 4));
            float fall = Math.min(1, (float) Math.pow(ramp(t, Ending.OFF, Ending.DROPPED + 1), 1.5)), knees = Mth.sin(fall * Mth.PI), alive = 1 - ramp(t, kind.length - 34, kind.length - 14), shiver = alive * Mth.sin(t * 2.4f), jerk = arch * Mth.sin(t * 0.9f), over = Math.signum(angle);
            pose.root.y = Mth.lerp(fall, WAIST + lift, 0.135f) + 0.012f * pull * Mth.sin(t * 1.9f);
            pose.root.z = 0.06f * pull - 0.34f * fall;
            pose.root.x = 0.012f * arch * Mth.sin(t * 1.7f);
            float heave = fall * alive * Math.max(0, Mth.sin(t * 0.38f));
            turn("hips", -8 * arch + 9 * pull - 85 * fall, 5 * jerk + 9 * fall * over, 4 * jerk);
            turn("chest", -12 * arch + 12 * pull - 7 * heave + 1.2f * shiver * fall, 0, 3 * jerk);
            // afterwards they look at who has it
            float see = ramp(t, Ending.DROPPED + 12, Ending.DROPPED + 26) * alive;
            turn("head", -26 * arch * (1 - pull) + 14 * pull + 30 * see + 2 * shiver * fall, 9 * jerk + 22 * fall * over * (1 - see), 6 * jerk);
            turn("jaw", 0, 0, 0);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                boolean near = s * over > 0;
                turn("leg" + l, -8 * arch + 16 * arch * Mth.sin(t * 0.75f + (s > 0 ? 0 : 2.7f)) - 46 * knees + 1.5f * shiver * fall, 0, (3 + (near ? 16 : 6) * fall) * s);
                turn("shin" + l, 24 * arch - 14 * arch * Mth.sin(t * 0.75f + (s > 0 ? 0.9f : 3.6f)) + 80 * knees + (near ? 0 : 12) * fall, 0, 0);
                // the sleeves take the arms along with them until they are off
                turn("arm" + l, 12 * arch * (1 - pull) - 78 * pull - (near ? 0 : 22) * fall, 0, (22 * arch * (1 - pull) + 8 * pull + (near ? 58 : 24) * fall) * s);
                turn("fore" + l, -34 * arch * (1 - pull) - 12 * pull - (near ? 30 : 62) * fall - 5 * shiver * fall, 0, 0);
            }
            pose.solve();
        }

        /** The hide comes off from the neck down, over the front, and hangs from its hands. Moves skinned vertices in this space. */
        void peel(float[] rest, float[] v, float t) {
            float off = ramp(t, Ending.PEEL + 2, Ending.OFF), show = ramp(t, Ending.OFF, Ending.DROPPED + 18), wear = ramp(t, kind.length - 24, kind.length);
            // between its hands, which are where grip() in art/creatures/guise.py has them
            float gy = 1.88f - 0.02f * off + 0.22f * show + 0.18f * wear, gz = Mth.lerp(wear, Mth.lerp(off, -0.21f, 0.28f) - 0.10f * show, 0.62f), wide = 0.85f + 0.12f * wear;
            for (int i = 0; i < v.length / 6; i++) {
                float x = rest[i * 8], y = rest[i * 8 + 1], z = rest[i * 8 + 2], side = Math.signum(x), start = Ending.PEEL + Math.max(0, 0.94f - y) * 18;
                int s = i * 6;
                float open = ramp(t, Ending.SLIT, Ending.PEEL) * (z < -0.05f && y > slitY(t) ? 1 : 0) * Mth.clamp(1.2f - Math.abs(x) / 0.17f, 0, 1);
                v[s] += side * 0.045f * open;
                v[s + 2] -= 0.045f * open;
                float k = ramp(t, start, start + 13);
                if (k <= 0) continue;
                float sway = 0.05f * Mth.sin(t * 0.11f + y * 1.8f) * Mth.clamp(0.5f - y, 0, 1.3f), fold = 0.030f * Mth.sin(x * 23 + 1.5f * Mth.sin(y * 9)) + 0.018f * Mth.sin(y * 17 + x * 11);
                float hx, hy, hz;
                if (y > 0.4687f) { // the face, over the back of its hands
                    float up = y - 0.4687f;
                    hx = x * 0.92f;
                    hy = gy + 0.05f * Mth.sin(up * 6.5f) - up * 0.62f;
                    hz = gz - 0.075f - 0.10f * Mth.sin(up * 5) - z * 0.10f - fold * 0.4f;
                } else {
                    float drop = 0.4687f - y, narrow = 1 - 0.22f * Mth.clamp(drop * 1.6f, 0, 1);
                    boolean sleeve = Math.abs(x) > 0.2350f;
                    hx = (sleeve ? side * (0.235f + (Math.abs(x) - 0.235f) * 0.55f) : x) * wide * narrow;
                    hy = gy - drop * 0.97f - (sleeve ? 0.05f : 0.06f * Mth.cos(x * 7));
                    hz = gz + z * 0.20f + fold + sway;
                }
                float round = Mth.sin(k * Mth.PI) * (z < 0 ? 0.17f : 0.05f);
                v[s] = Mth.lerp(k, v[s], hx) + side * round;
                v[s + 1] = Mth.lerp(k, v[s + 1], hy) + 0.04f * Mth.sin(k * Mth.PI);
                v[s + 2] = Mth.lerp(k, v[s + 2], hz);
                v[s + 3] = Mth.lerp(k * 0.7f, v[s + 3], 0.4f * Mth.cos(x * 23));
            }
        }

        // -------------------------------------------------------------- what has happened to it

        private static float near(float x, float y, float z, float px, float py, float pz, float r) {
            return (float) Math.exp(-Math.sqrt(Mth.square(x - px) + Mth.square(y - py) + Mth.square(z - pz)) / r);
        }

        /** Hands first, and the face not long after. */
        static float late(float x, float y) {
            return Math.abs(x) > 0.2345f && y < 0.4687f ? Math.max(0, y + 0.2344f) * 30 : y > 0.4687f ? 16 + (y - 0.4687f) * 26 : y > -0.24f ? 20 - 8 * Math.abs(y - 0.1f) : 12 + (y + 0.24f) * 12;
        }

        /** What the shaders are told: all of the skin at this moment, or all of the flesh. */
        Hide.Look look(float t, boolean flesh) {
            if (kind == Kind.DIGEST) return how().look(t, true, 1, flesh);
            float wet0 = switch (kind) {
                case BEHEAD -> ramp(t, 1, 26);
                case MAUL -> ramp(t, Ending.ARM_BITE, Ending.ARM + 14);
                case CRUSH -> 0.35f * ramp(t, 70, 76) + 0.65f * ramp(t, Ending.SNAP, Ending.SNAP + 12);
                case DIGEST -> 0;
                case MELT -> 0;
                case FLAY, WORN -> ramp(t, Ending.SLIT, Ending.PEEL);
                case FACE -> ramp(t, Ending.SHUT, Ending.CHEW);
                case BIRTH -> ramp(t, Ending.SURGES[0][0], Ending.SURGES[1][0]);
                case SHATTER -> 0;
                case FOLD -> 1;
                case HATCH -> 0;
                case BROOD -> ramp(t, Ending.CLIMBS[0][0], Ending.CLIMBS[2][0] + 20);
                case POUR, DROWNED -> 0;
                case PIPED -> ramp(t, Ending.PULLS[0], Ending.PULLS[2]);
                case SEWN -> ramp(t, 14, 110);
                case QUARTERED, EMPTIED -> 1;
            }, open = ramp(t, bursts(), bursts() + 10), took = ramp(t, Ending.TAKE, Ending.TAKE + 8), wet1 = ramp(t, Ending.THROAT, Ending.THROAT + 16), wet2 = ramp(t, Ending.LEG_BITE, Ending.LEG + 14), blue = kind == Kind.CRUSH ? 0.95f * ramp(t, 10, 86) : kind == Kind.SHATTER ? 0.75f * ramp(t, 4, 34) : 0;
            return new Hide.Look() {
                @Override
                public int color(float x, float y, float z) {
                    float gone = kind == Kind.BIRTH || kind == Kind.BROOD || kind == Kind.HATCH ? opened(t, x, y, z, flesh) : kind == Kind.FACE ? flesh ? 0 : faceless(t, x, y, z) : Ending.flays(kind) ? flesh ? 0 : slit(t, x, y, z) : kind == Kind.DROWNED ? flesh ? (eaten(t) - Ending.FLESH - (0.94f - y) * 17) / 50 : (eaten(t) - Ending.SKIN - (0.94f - y) * 21) / 46 : kind != Kind.MELT ? 0 : flesh ? (t - Ending.FLESH - late(x, y) * 0.8f) / 50 : (t - Ending.SKIN - late(x, y)) / 46;
                    return (int) (255 * Mth.clamp(gone, 0, 1)) << 24 | (int) (255 * (x * 0.5f + 0.5f)) << 16 | (int) (255 * (y * 0.5f + 0.5f)) << 8 | (int) (255 * (z * 0.5f + 0.5f));
                }

                @Override
                public int mark(float x, float y, float z) {
                    float wet = switch (kind) {
                        case BEHEAD -> 1.5f * wet0 * near(x, y * (y < 0.4687f ? 0.62f : 1) + (y < 0.4687f ? 0.178f : 0), z, 0, 0.4687f, 0.05f, 0.20f);
                        case MAUL -> 1.5f * Math.max(wet0 * near(x, y, z, 0.26f, 0.32f, 0, 0.17f), Math.max(wet1 * near(x, y, z, 0, 0.45f, 0.10f, 0.20f), wet2 * near(x, y, z, -0.117f, -0.26f, 0, 0.17f)));
                        case CRUSH -> 1.6f * wet0 * near(x, y, z, 0, 0.54f, 0.235f, 0.085f);
                        case DIGEST -> 0;
                        case MELT, SHATTER, POUR, DROWNED -> 0;
                        case EMPTIED -> 0.55f * holes(x * 1.4f, y, z) + 1.3f * near(x, 0, z, 0, 0, -0.14f, 0.10f) * (y > -0.2f ? 1 : 0);
                        case SEWN -> wet0 * Mth.clamp(0.75f + 0.9f * Mth.sin(x * 21 + y * 9) * Mth.sin(y * 17 + z * 13), 0, 1.4f) * (y > 1.5f ? 0.6f : 1);
                        case QUARTERED -> { // round every joint, before it goes and after
                            float w = 0;
                            for (int i = 0; i < 4; i++) w = Math.max(w, ramp(t, Ending.PARTED[i] - 20, Ending.PARTED[i] + 14) * (i % 3 == 0 ? near(x, y, z, i == 0 ? 0.117f : -0.117f, -0.26f, 0, 0.2f) : near(x, y, z, i == 2 ? 0.26f : -0.26f, 0.32f, 0, 0.2f)));
                            yield 1.6f * w;
                        }
                        case PIPED -> wet0 * Math.max(1.25f - (y + WAIST - Ending.sunk(t)) * 2.6f + 0.25f * Mth.sin(x * 31 + z * 23), 1.5f * ramp(t, Ending.PULLS[3], Ending.PULLS[4]) * near(x, y, z, 0, 0.54f, 0.235f, 0.085f));
                        case BIRTH -> Math.max(1.6f * wet0 * near(x, y > 0.4687f ? y : y * 0.5f + 0.234f, z, 0, 0.52f, 0.22f, 0.10f), Math.max(1.5f * open * near(x, y, z, 0, 0.06f, 0.12f, 0.19f), 1.4f * took * Math.max(near(x, y, z, 0, 0.4687f, 0, 0.12f), near(Math.abs(x), y, z, 0.2344f, 0.36f, 0, 0.11f))));
                        case HATCH -> 1.6f * open * near(x, y, z, 0, 0.06f, 0.12f, 0.21f);
                        case FACE -> flesh ? 0 : 1.5f * wet0 * near(x * 0.6f, y, z, 0, 0.62f, 0.16f, 0.19f);
                        case FOLD -> 1.7f * holes(x, y, z);
                        case BROOD -> Math.max(1.6f * wet0 * near(x * 0.8f, y, z, 0, 0.22f, 0.14f, 0.12f), 1.7f * open * near(x, y, z, 0, 0.10f, 0.12f, 0.22f));
                        case FLAY, WORN -> flesh ? 0 : 1.6f * wet0 * near(x * 0.6f, 0, z, 0, 0, -0.14f, 0.13f) * (y > slitY(t) - 0.1f ? 1 : 0);
                    };
                    int ice = kind == Kind.POUR ? 1 << 31 | (int) (127 * iron(t, x, y, z)) << 24 : kind != Kind.SHATTER ? 0 : (int) (127 * ice(t, x, y, z, flesh)) << 24;
                    return ice | (int) (255 * Mth.clamp(wet, 0, 1)) | (int) (255 * (y > 0.4687f ? blue : blue * 0.35f * Mth.clamp((y - 0.25f) * 5, 0, 1))) << 16;
                }
            };
        }

        /** 0 to 1: how frozen they are there. It goes out from where it holds them, and from the mouth. */
        private static float ice(float t, float x, float y, float z, boolean flesh) {
            float face = Mth.sqrt(x * x + Mth.square(y - 0.62f) + Mth.square(z - 0.2f)), arms = Mth.sqrt(Mth.square(Math.abs(x) - 0.32f) + Mth.square(y - 0.34f) + z * z);
            float k = Mth.clamp((t - 5 - 27 * Math.min(face, arms)) / 17, 0, 1);
            return flesh ? k * 0.55f : k;
        }

        /** Skin and flesh that is going runs before it lets go. Moves skinned vertices in this space. */
        void run(float[] rest, float[] v, float t, boolean flesh) {
            Hide.Look look = look(t, flesh);
            for (int i = 0; i < v.length / 6; i++) {
                float x = rest[i * 8], y = rest[i * 8 + 1], z = rest[i * 8 + 2], g = (look.color(x, y, z) >>> 24) / 255f;
                if (g <= 0) continue;
                float n = 0.5f + 0.5f * Mth.sin(x * 41 + 1.3f * Mth.sin(z * 37)) * Mth.sin(z * 33 + 1.7f * Mth.sin(x * 29) + y * 6), k = g * g;
                int s = i * 6;
                v[s] += v[s + 3] * (0.020f * k - 0.012f * g * (1 - n));
                v[s + 1] += v[s + 4] * 0.012f * k - k * (0.03f + 0.17f * n * n);
                v[s + 2] += v[s + 5] * (0.020f * k - 0.012f * g * (1 - n));
            }
        }

        /** Where there is a torn end to see: which bone it is on, where, and which way it opens. */
        List<Stump> stumps(float t) {
            List<Stump> all = new ArrayList<>();
            if (kind == Kind.BEHEAD) {
                all.add(new Stump("chest", new Vector3f(0, 0.4687f, 0), new Quaternionf()));
                if (!watchedFromInside(this, t)) all.add(new Stump("head", new Vector3f(0, 0.4687f, 0), new Quaternionf().rotationX(Mth.PI)));
            } else if (kind == Kind.BIRTH && t > Ending.TAKE) {
                all.add(new Stump("chest", new Vector3f(0, 0.4687f, 0), new Quaternionf()));
                for (int s = -1; s <= 1; s += 2) all.add(new Stump("chest", new Vector3f(s * 0.2344f, 0.352f, 0), new Quaternionf().rotationZ(-s * Mth.HALF_PI)));
            } else if (kind == Kind.MAUL && t > Ending.ARM) {
                all.add(new Stump("chest", new Vector3f(0.2344f, 0.352f, 0), new Quaternionf().rotationZ(-Mth.HALF_PI)));
                all.add(new Stump("arm_l", new Vector3f(0.3516f, 0.4687f, 0), new Quaternionf()));
                if (t > Ending.LEG) {
                    all.add(new Stump("hips", new Vector3f(-0.1172f, -0.2344f, 0), new Quaternionf().rotationX(Mth.PI)));
                    all.add(new Stump("leg_r", new Vector3f(-0.1172f, -0.2344f, 0), new Quaternionf()));
                }
            }
            if (kind == Kind.QUARTERED) for (int i = 0; i < 4; i++) if (t > Ending.PARTED[i]) {
                boolean arm = i == 1 || i == 2, left = i == 0 || i == 2;
                int s = left ? 1 : -1;
                all.add(arm ? new Stump("chest", new Vector3f(s * 0.2344f, 0.352f, 0), new Quaternionf().rotationZ(-s * Mth.HALF_PI)) : new Stump("hips", new Vector3f(s * 0.1172f, -0.2344f, 0), new Quaternionf().rotationX(Mth.PI)));
                all.add(arm ? new Stump(left ? "arm_l" : "arm_r", new Vector3f(s * 0.3516f, 0.4687f, 0), new Quaternionf()) : new Stump(left ? "leg_l" : "leg_r", new Vector3f(s * 0.1172f, -0.2344f, 0), new Quaternionf()));
            }
            return all;
        }

        // -------------------------------------------------------------- watching

        private Vec3 outside(float degrees, float away, float up) {
            return ending.out(Mth.sin(degrees * DEG) * away, up, Mth.cos(degrees * DEG) * away + 0.2);
        }

        private Vec3 eyes(float partial) {
            HoundPose p = pose(partial);
            int head = bone("head");
            Vector3f e = new Vector3f(0, 0.215f, 0.15f).rotate(p.globalRotation[head]).add(p.globalPosition[head]);
            return ending.out(e.x, e.y, e.z);
        }

        /** What they look at while they still can. */
        private Vec3 at(float t) {
            Vector3f to = switch (kind) {
                case MELT -> new Vector3f(0, 1.52f, 0.85f).lerp(new Vector3f(0, 1.36f, 0.60f), ramp(t, 14, 24) * (1 - ramp(t, 50, 60)));
                case CRUSH -> killer() instanceof Viper ? new Vector3f(0.34f, 1.95f, 0.80f) : new Vector3f(0, 1.7f, 1);
                case BEHEAD -> new Vector3f(0, 1, 1);
                case DIGEST -> how().at(t).add(0, Gut.UP, 0);
                case FLAY, WORN -> new Vector3f(0.05f * Mth.sin(t * 0.13f), 2.02f, 0.45f);
                case FACE -> new Vector3f(0, 1.85f, 0.55f).lerp(new Vector3f(0, 1.36f, 0.85f), ramp(t, 3, 12));
                case BIRTH -> new Vector3f(0, 0.05f, 0.72f).lerp(new Vector3f(0.1f, 2.6f, 0.9f), ramp(t, Ending.HOWL - 2, Ending.HOWL + 8)).lerp(new Vector3f(0, 0.62f, 0.42f), ramp(t, Ending.HOWL + 13, Ending.HOWL + 24));
                case FOLD -> new Vector3f(0, 1.3f, -1.2f);
                case HATCH -> new Vector3f(0, 0.9f, 0.7f).lerp(new Vector3f(0, 0.36f, -0.08f), ramp(t, 6, Ending.LAIN)).lerp(new Vector3f(0.25f, 2.2f, -0.35f), ramp(t, Ending.WRITHE - 2, Ending.WRITHE + 5) * (1 - ramp(t, Ending.EGGS_OUT - 18, Ending.EGGS_OUT - 9)));
                case BROOD -> ending.heldUp() ? new Vector3f(0, 2.12f, 1.0f).lerp(new Vector3f(0.08f, 1.62f, 0.75f), ramp(t, 9, 16) * (1 - ramp(t, 24, 30))).lerp(new Vector3f(-0.12f, 1.66f, 0.75f), ramp(t, 32, 38) * (1 - ramp(t, 46, 52))) : new Vector3f(0.05f, 0.95f, 0.55f).lerp(new Vector3f(0, 0.50f, 0.10f), ramp(t, 10, 30));
                case SHATTER -> new Vector3f(0, 1.94f, 0.62f).lerp(new Vector3f(0.14f, 1.45f, 0.52f), ramp(t, 20, 28) * (1 - ramp(t, 38, 46)));
                case POUR -> new Vector3f(0, 1.95f, 0.85f).lerp(new Vector3f(-0.02f, 1.80f, 0.74f), ramp(t, 8, Ending.POURS));
                case DROWNED -> killer() instanceof Paunch p ? local(p.mouthAt()) : new Vector3f(0, 0.62f, 0.9f);
                case PIPED -> new Vector3f(0, 0.05f, 0.34f);
                case QUARTERED -> new Vector3f(0, 2.75f, 1.1f).lerp(new Vector3f(-0.9f, 2.3f, 0.5f), ramp(t, 26, 36) * (1 - ramp(t, 60, 68))).lerp(new Vector3f(0.4f, 1.2f, 0.7f), ramp(t, 62, 70));
                case EMPTIED -> new Vector3f(0.25f * Mth.sin(t * 0.11f), 1.45f + 0.2f * Mth.sin(t * 0.17f), 2.4f);
                case SEWN -> new Vector3f(0.2f, 3.5f, 0.6f).lerp(new Vector3f(-0.45f, 2.9f, 0.5f), ramp(t, 14, 24)).lerp(new Vector3f(0.1f, 2.3f, 0.35f), ramp(t, 34, 44)).lerp(new Vector3f(0, 3.7f, 0.6f), ramp(t, 52, 62));
                case MAUL -> t > Ending.ARM + 2 && t < Ending.ARM + 14 ? new Vector3f(0.55f, 0.30f, -0.05f) : new Vector3f(mouth).add(0, 0.12f, 0);
            };
            return ending.out(to.x, to.y, to.z);
        }

        private void tick() {
            float t = time(1);
            if (kind == Kind.BIRTH) spill(t);
            if (kind == Kind.DROWNED && t > Ending.DRENCH && t < Ending.DRENCHED + 4) { // most of it does not go in
                Vec3 at = face(1), back = at.subtract(killer() == null ? at : killer().position()).multiply(1, 0, 1).normalize();
                BloodSim.spew(at, back.scale(0.10).add(0, 0.09, 0), 0.10, 7, 0.036f, false);
                BloodSim.spew(at.add(0, -0.25, 0), new Vec3(0, -0.05, 0), 0.05, 3, 0.032f, false);
            }
            if (!within(t) || kind == Kind.BEHEAD) return;
            pose(1);
            Vec3 want = at(t).subtract(eyes(1)).normalize();
            lookOld = look == null ? want : look;
            look = look == null ? want : look.lerp(want, 0.32).normalize();
        }

        /** What comes up, and then what comes out. */
        private void spill(float t) {
            int now = ending.clock;
            if (now > Ending.BURST + 2) return;
            pose(1);
            int head = bone("head");
            Quaternionf turn = pose.globalRotation[head];
            Vector3f lips = new Vector3f(0, 0.07f, 0.26f).rotate(turn).add(pose.globalPosition[head]), way = new Vector3f(0, -0.25f, 1).rotate(turn).normalize();
            Vec3 from = ending.out(lips.x, lips.y, lips.z), look = ending.out(way.x, way.y, way.z).subtract(ending.position());
            if (this.look != null && watchedFromInside(this, t)) { // their own comes from just under what they can see
                Vec3 ahead = this.look.normalize(), down = ahead.cross(new Vec3(0, 1, 0)).normalize().cross(ahead).scale(-1);
                from = eyes(1).add(ahead.scale(0.24)).add(down.scale(0.15));
                look = ahead.add(down.scale(-0.45)).normalize();
            }
            Sickness.pour(from, look, now, Ending.SURGES, true);
            if (!Filters.vomit()) for (int at : Ending.PIECES) if (now == at) Gobbets.spit(from, look.scale(0.20), at);
            if (now != Ending.BURST) return;
            for (int i = 0; i < 16; i++) Gobbets.spit(ending.out(0.08 * Mth.sin(i * 2.4f), 0.72 + 0.02 * (i % 5), 0.08), ending.out(0.12 * Mth.sin(i * 1.7f), 0.08 + 0.05 * (i % 4), 0.10 + 0.035 * (i % 5)).subtract(ending.position()), i);
        }

        private void camera(float partial, Camera now, Torn.Turn turn) {
            float t = time(partial), shaky = ClientConfig.SHAKE.get() ? 1 : 0;
            if (firstAt == null) {
                firstAt = now.getPosition();
                firstLook = new Vec3(now.getLookVector());
            }
            Vec3 at, dir;
            float roll = 0;
            if (kind == Kind.BEHEAD) {
                pose(partial);
                Vector3f e = new Vector3f(0, 0.0f, 0.12f).rotate(headTurn).add(headAt), d = new Vector3f(0, 0, 1).rotate(headTurn), u = new Vector3f(0, 1, 0).rotate(headTurn);
                at = ending.out(e.x, e.y, e.z);
                dir = ending.out(d.x, d.y, d.z).subtract(ending.position());
                Vec3 up = ending.out(u.x, u.y, u.z).subtract(ending.position()), right = dir.cross(new Vec3(0, 1, 0)).normalize(), over = right.cross(dir);
                roll = (float) (Mth.atan2(up.dot(right), up.dot(over)) * Mth.RAD_TO_DEG);
            } else if (kind == Kind.FOLD && within(t)) { // looking out, and then through the slits, lower with every fold
                float low = 0, hit = 0;
                for (int f : Ending.FOLDS) {
                    low += ramp(t, f - 2, f + 4);
                    hit += ramp(t, f - 1, f) * (1 - ramp(t, f + 1, f + 9));
                }
                at = ending.out(0, 1.44 - 0.17 * low, Ending.LOCKER - 0.52);
                dir = ending.out(0.25 * Mth.sin(t * 0.09f), 1.36 - 0.10 * low, -2).subtract(at).normalize().add(new Vec3(Mth.sin(t * 2.3f), Mth.sin(t * 2.7f + 1), Mth.sin(t * 2.1f + 2)).scale(shaky * (0.008 + 0.05 * hit)));
                roll = shaky * (1.2f + 7 * hit) * Mth.sin(t * 1.9f) + 5 * low;
                if (t < 5) {
                    if (firstAt.distanceToSqr(at) < 9) at = firstAt.lerp(at, ramp(t, 0, 5));
                    dir = firstLook.lerp(dir.normalize(), ramp(t, 0, 5));
                }
            } else if (within(t)) {
                at = eyes(partial);
                dir = look == null ? at(t).subtract(at) : lookOld.lerp(look, partial);
                float hard = kind == Kind.EMPTIED ? 0.8f + 2.4f * Math.max(ramp(t, 17, 18) * (1 - ramp(t, 20, 30)), ramp(t, 33, 34) * (1 - ramp(t, 36, 48))) : kind == Kind.DROWNED ? 0.6f + 2.2f * ramp(t, Ending.DRENCH - 1, Ending.DRENCH + 2) : kind == Kind.POUR ? 0.8f + 2.4f * ramp(t, Ending.POURS - 2, Ending.POURS + 2) : kind == Kind.BROOD ? 2 : kind == Kind.HATCH ? 0.5f + 1.7f * ramp(t, Ending.WRITHE - 4, Ending.WRITHE + 6) + 2.4f * ramp(t, Ending.EGGS_OUT - 1, Ending.EGGS_OUT) : kind == Kind.BIRTH ? 0.5f + 1.4f * heaving(t) + 1.7f * ramp(t, Ending.HOWL, Ending.BURST) + 2 * ramp(t, Ending.BURST - 1, Ending.BURST) : kind == Kind.FACE ? 1.6f : kind == Kind.SHATTER ? 1.5f * (1 - ramp(t, 26, 56)) : Ending.flays(kind) ? 0.6f + 2.4f * ramp(t, Ending.SLIT, Ending.SLIT + 6) : kind == Kind.CRUSH ? 2.2f * squeeze(t) : kind == Kind.MAUL ? 2.6f : kind == Kind.DIGEST ? how() == Digestion.SNAKE ? 0.5f + 1.6f * Digestion.tight(t, true) : how() == Digestion.TEETH ? 1.5f : 0.6f : 0.5f;
                roll = shaky * hard * Mth.sin(t * 1.9f) + (kind == Kind.MAUL ? 9 : 0);
                dir = dir.normalize().add(new Vec3(Mth.sin(t * 2.3f), Mth.sin(t * 2.7f + 1), Mth.sin(t * 2.1f + 2)).scale(shaky * hard * 0.009));
                float in = ramp(t, 0, 6);
                if (in < 1 && (kind == Kind.DIGEST || firstAt.distanceToSqr(at) < 9)) {
                    if (kind != Kind.DIGEST && kind != Kind.SEWN) at = firstAt.lerp(at, in); // who is held up high has dropped by an eye's height already
                    dir = firstLook.lerp(dir.normalize(), in);
                }
            } else if (kind == Kind.DIGEST && t < Ending.OUT) { // still in there, but beside themselves
                Vector3f[] from = how().beside(t);
                at = ending.out(from[0].x, Gut.UP + from[0].y, from[0].z);
                dir = ending.out(from[1].x, Gut.UP + from[1].y, from[1].z).subtract(at);
                roll = shaky * 1.2f * Mth.sin(t * 0.21f);
            } else {
                float since = t - cut(), slow = since / (since + 90);
                Vec3 focus;
                float away, up, round;
                switch (kind) {
                    case MELT -> {
                        focus = ending.out(0, 1.08 - 0.45 * ramp(t, Ending.LOOSE + 8, Ending.LOOSE + 38), 0.22);
                        away = 3.1f - 1.3f * slow;
                        up = 1.35f;
                        round = 30 * slow;
                    }
                    case CRUSH -> {
                        focus = ending.out(0, Mth.lerp(ramp(t, Ending.UNWIND, Ending.SLUMPED + 6), 1.36f, 0.55f), 0.3);
                        away = 2.85f + 0.35f * ramp(t, Ending.UNWIND, Ending.SLUMPED + 6);
                        up = 1.55f - 0.25f * slow;
                        round = 22 * slow;
                    }
                    case DIGEST -> {
                        slow = (t - Ending.OUT) / (t - Ending.OUT + 90);
                        float spat = ramp(t, Ending.VOMIT + 4, Ending.VOMIT + 22), far = killer() instanceof Swallower s ? (float) s.reach() : 2.2f;
                        focus = ending.out(0, Mth.lerp(spat, 1.0f, 0.55f), Mth.lerp(spat, far * 0.75f, 0.7f));
                        away = 4.3f - 0.9f * slow - 0.7f * spat;
                        up = 1.65f;
                        round = 26 * slow;
                    }
                    case BIRTH -> { // it, then what it leaves
                        float out = ramp(t, Ending.BURST + 20, Ending.BURST + 62);
                        focus = ending.out(0, 0.78 - 0.10 * out, 0.10 + 0.50 * out);
                        away = 2.5f + 0.75f * out;
                        up = 1.35f - 0.15f * slow;
                        round = 26 * slow;
                    }
                    case HATCH -> { // what comes out, and where it goes
                        focus = ending.out(0, 0.38 - 0.12 * slow, -0.08);
                        away = 2.0f + 0.7f * slow;
                        up = 1.35f + 0.25f * slow;
                        round = 34 * slow;
                    }
                    case FACE -> { // the same: what is on the floor, and then what is wearing it
                        float down = ramp(t, Ending.FACE_OFF, Ending.FACE_DOWN + 2), up2 = ramp(t, Ending.TRY_ON - 6, Ending.TRY_ON + 16);
                        focus = ending.out(0, 1.30 - 0.85 * down + 0.80 * up2, 0.35 - 0.95 * down + 0.95 * up2);
                        away = 2.7f + 0.4f * down - 0.3f * up2;
                        up = 1.45f + 0.35f * down - 0.2f * up2;
                        round = -24 * slow;
                    }
                    case FLAY, WORN -> { // then down to what is left, and up again to what has the rest
                        float down = ramp(t, Ending.OFF, Ending.DROPPED + 4), up2 = ramp(t, Ending.DROPPED + 12, Ending.DROPPED + 34);
                        focus = ending.out(0, 1.45 - 0.75 * down + 0.45 * up2, 0.30 - 0.25 * down + 0.45 * up2);
                        away = 2.8f + 0.7f * ramp(t, Ending.OFF, Ending.DROPPED + 20);
                        up = 1.5f - 0.2f * slow;
                        round = -26 * slow;
                        if (kind == Kind.WORN && killer() instanceof com.halcyon.entity.Molt m) { // who has them on now
                            float on = ramp(t, Ending.DRESSES - 8, Ending.DRESSES + 22), k = m.size();
                            focus = focus.lerp(ending.out(0, 1.25 * k, m.reach()), on);
                            away += (0.4f + 1.1f * k - 0.9f) * on;
                            up += (0.55f * k - 0.3f) * on;
                        }
                    }
                    case BROOD -> { // down with them, then what comes out, and then who has come to look
                        float down = ending.heldUp() ? ramp(t, 58, Ending.LAID) : 1, up2 = ending.heldUp() ? ramp(t, Ending.HATCHED + 14, Ending.HATCHED + 40) : 0;
                        focus = ending.out(0, 1.45 - 1.0 * down + 0.55 * up2, 0.45 - 0.55 * down + 0.45 * up2);
                        away = 3.2f - 0.8f * ramp(t, Ending.LAID, Ending.HATCHED - 10) + 0.9f * ramp(t, Ending.HATCHED, Ending.HATCHED + 30);
                        up = 1.6f - 0.35f * down;
                        round = 26 * slow;
                    }
                    case POUR -> { // what is being done, then what is left of them, and it going away
                        float down = ramp(t, Ending.POURS + 16, Ending.STOPS);
                        focus = ending.out(0, 1.55 - 0.35 * down, 0.35 - 0.10 * down);
                        away = 2.5f + 0.8f * ramp(t, Ending.STOPS, Ending.LETS_GO + 30);
                        up = 1.75f - 0.35f * down;
                        round = 30 * slow;
                    }
                    case DROWNED -> { // from the side, with it coming down on them, and then what it leaves
                        float down = ramp(t, Ending.LOOSE + Ending.LATER + 6, Ending.LOOSE + Ending.LATER + 36);
                        focus = ending.out(0, 0.95 - 0.5 * down, 0.35 - 0.05 * down);
                        away = 3.5f - 1.2f * slow;
                        up = 1.55f - 0.15f * down;
                        round = 26 * slow;
                    }
                    case QUARTERED -> { // all of them at it, and what is left on the floor
                        float down = ramp(t, Ending.PARTED[3], Ending.PARTED[3] + 24);
                        focus = ending.out(0, 1.75 - 1.1 * down, 0.45 - 0.35 * down);
                        away = 4.3f - 0.8f * down;
                        up = 1.9f - 0.1f * down;
                        round = 30 * slow;
                    }
                    case SEWN -> { // all of it, and then their face
                        float near = ramp(t, Ending.GOES_IN + 10, Ending.ONLY_FACE + 6);
                        focus = ending.out(0, 2.75 + 0.55 * near, 0.35);
                        away = 3.7f - 1.75f * near;
                        up = 2.3f + 1.0f * near;
                        round = 9 * slow;
                    }
                    case PIPED -> { // nearer, the less there is of them
                        float down = ramp(t, Ending.PULLS[2], Ending.GONE);
                        focus = ending.out(0, 0.72 - 0.5 * down, 0);
                        away = 2.5f - 0.75f * down;
                        up = 1.15f - 0.25f * down;
                        round = 34 * slow;
                    }
                    case EMPTIED -> { // from behind it, where the rest of them comes out, and then after it
                        float down = ramp(t, Ending.SLIPS + 12, Ending.SLIPPED + 4), leaves = ramp(t, Ending.WALKS, kind.length);
                        focus = ending.out(0, 1.25 - 0.60 * down + 0.15 * leaves, -0.10 - 0.55 * down + 0.6 * leaves);
                        away = 2.5f + 0.75f * down;
                        up = 1.55f + 0.15f * down;
                        round = 16 * slow;
                    }
                    case FOLD -> { // the locker, and then what comes out of it
                        float down = ramp(t, Ending.TIPPED, Ending.LANDED + 4);
                        focus = ending.out(0, 1.05 - 0.70 * down, 0.55 - 0.35 * down);
                        away = 3.1f - 0.55f * slow;
                        up = 1.45f - 0.2f * slow;
                        round = 14 * slow;
                    }
                    case SHATTER -> { // it stands back to do it, and then goes through what is left
                        float down = ramp(t, Ending.SMASH + 1, Ending.SMASH + 14), up2 = ramp(t, Ending.PICK + 2, Ending.PICK + 20);
                        focus = ending.out(0.25 * down * Math.signum(angle), 1.25 - 0.72 * down + 0.70 * up2, 0.45 - 0.35 * down + 0.85 * up2);
                        away = 3.7f - 0.3f * down;
                        up = 1.5f - 0.35f * down + 0.35f * up2;
                        round = -14 * slow;
                    }
                    default -> {
                        focus = ending.out(0, 0.50, 0.65);
                        away = 2.9f - 0.5f * slow;
                        up = 0.95f;
                        round = -34 * slow;
                    }
                }
                Vec3 want = outside(angle + Math.signum(angle) * round, away, up), line = want.subtract(focus);
                double free = free(ending.level(), focus, want), far = line.length();
                at = free < far ? focus.add(line.scale(Math.max(0.5, free - 0.22) / far)) : want;
                dir = focus.subtract(at);
            }
            dir = dir.normalize();
            turn.to(at, (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90, (float) -(Mth.atan2(dir.y, dir.horizontalDistance()) * Mth.RAD_TO_DEG), roll);
        }

        /** 0 to 1: how much of the world has gone away, for the film shader. */
        private float faint(float t) {
            if (over()) return 0;
            return switch (kind) {
                case MELT -> within(t) ? 0.62f * ramp(t, 34, 66) : 0;
                case CRUSH -> within(t) ? 0.60f * ramp(t, 6, 62) + 0.15f * squeeze(t) : 0;
                case BEHEAD -> 0.8f * ramp(t, 48, 104);
                case DIGEST -> within(t) ? 0.45f * ramp(t, 30, 70) + (how() == Digestion.SNAKE ? 0.25f * Digestion.tight(t, true) : 0) : 0;
                case FLAY, WORN -> within(t) ? 0.45f * ramp(t, Ending.SLIT, Ending.PEEL) : 0;
                case BIRTH -> within(t) ? 0.35f * ramp(t, 60, Ending.BURST) : 0;
                case FACE -> within(t) ? 0.5f * ramp(t, 8, Ending.SHUT) : 0;
                case FOLD -> 0;
                case EMPTIED -> within(t) ? 0.5f * ramp(t, 12, 48) : 0;
                case HATCH -> within(t) ? 0.30f * ramp(t, Ending.WRITHE, Ending.EGGS_OUT) : 0;
                case BROOD -> within(t) ? 0.35f * ramp(t, 20, 56) : 0;
                case SHATTER -> within(t) ? 0.75f * ramp(t, 16, Ending.FROZEN) : 0;
                case QUARTERED -> within(t) ? 0.2f * ramp(t, 14, 48) + 0.3f * ramp(t, Ending.PARTED[1], Ending.PARTED[1] + 16) : 0;
                case SEWN -> within(t) ? 0.35f * ramp(t, 12, 66) : 0;
                case PIPED -> within(t) ? 0.25f * ramp(t, 8, 36) : 0;
                case DROWNED -> within(t) ? 0.5f * ramp(t, Ending.DRENCH + 8, 60) : 0;
                case POUR -> within(t) ? 0.35f * ramp(t, 10, Ending.POURS) : 0;
                case MAUL -> within(t) ? 0.25f * ramp(t, 8, Ending.ARM) + 0.35f * ramp(t, Ending.ARM, Ending.THROAT) : 0;
            };
        }

        private float dark(float t) {
            if (over()) return 0;
            float cut = kind == Kind.DIGEST && t > 110 ? Ending.OUT : cut();
            if (kind == Kind.DIGEST && t < 5) return 0.6f * (1 - t / 5);
            return Math.max(ramp(t, kind.length - 18, kind.length - 4), t > cut - 3 && t < cut + 3 ? 1 - Math.abs(t - cut) / 3 * (t < cut ? 1 : 0.8f) : 0);
        }
    }

    record Stump(String bone, Vector3f at, Quaternionf turn) {}

    // ------------------------------------------------------------------ keeping up with them

    @Nullable private static DeathScreen kept;
    private static int waited;
    private static boolean letThrough;

    static Scene of(Ending ending) {
        if (!(ending.clientScene instanceof Scene)) ending.clientScene = new Scene(ending);
        return (Scene) ending.clientScene;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        BY_OWNER.clear();
        BY_KILLER.clear();
        if (mc.level == null || mc.player == null) {
            kept = null;
            return;
        }
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Ending ending && ending.owner() != null && ending.clock >= 0 && EndingRenderer.bones != null) {
            Scene s = of(ending), other = BY_OWNER.get(ending.owner());
            if (other == null || other.ending.getId() < ending.getId()) BY_OWNER.put(ending.owner(), s); // the newest, if they have died like this before
            if (ending.clock < s.kind.length) BY_KILLER.put(ending.by(), s);
        }
        if (mc.isPaused()) return;
        for (Scene s : BY_OWNER.values()) {
            s.tick();
            if (s.kind == Kind.BEHEAD && (s.ending.clock == 15 || s.ending.clock == 25)) {
                Vec3 at = s.ending.out(s.headAt.x, s.headAt.y, s.headAt.z);
                mc.level.playLocalSound(at.x, at.y, at.z, ModSounds.ENDING_THUD.get(), SoundSource.PLAYERS, s.ending.clock == 15 ? 1.3f : 0.7f, s.ending.clock == 15 ? 1 : 1.2f, false);
            }
        }
        Scene mine = mine();
        if (mine != null && !mine.over()) {
            mc.player.deathTime = Math.min(mc.player.deathTime, 8);
            if (mine.ending.clock > 25 && mc.screen == null && mc.options.keyShift.isDown()) mine.skipped = true;
            if (!mine.told && mine.ending.clock >= mine.kind.length - 84) {
                mine.told = true;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.ENDING_UNDER.get(), 1f, 0.9f));
            }
        }
        if (kept != null && (mine != null ? mine.over() : ++waited > 8)) {
            DeathScreen screen = kept;
            kept = null;
            if (mc.player.isDeadOrDying()) {
                letThrough = true;
                mc.setScreen(screen);
                letThrough = false;
            }
        }
    }

    /** The player's own, for as long as they are dead. */
    @Nullable
    private static Scene mine() {
        Player player = Minecraft.getInstance().player;
        if (player == null || !player.isDeadOrDying() || !ClientConfig.DEATH_VIEW.get()) return null;
        Scene s = BY_OWNER.get(player.getUUID());
        return s == null || s.ending.isRemoved() || s.ending.clock > s.kind.length + 20 * 240 ? null : s;
    }

    private static boolean watchedFromInside(Scene s, float t) {
        return s == mine() && s.within(t);
    }

    static boolean ownEyes(Scene s, float t) {
        return watchedFromInside(s, t);
    }

    static int clock() {
        Scene s = mine();
        return s == null ? -1 : s.ending.clock;
    }

    static boolean dying() {
        return mine() != null;
    }

    /** Watching it from outside, where nothing that happens to their eyes matters. */
    static boolean outside() {
        Scene s = mine();
        return s != null && !s.within(s.time(1));
    }

    /** Behind their own eyes, in the gel. */
    static boolean inGel() {
        Scene s = mine();
        Player player = Minecraft.getInstance().player;
        if (s == null) return kept != null && player != null && !player.level().getEntitiesOfClass(Seeper.class, player.getBoundingBox().inflate(1), Entity::isAlive).isEmpty(); // it has not begun yet
        return s.kind == Kind.MELT && s.within(s.time(1)) && s.killer() instanceof Seeper;
    }

    /** The player is being digested, and has not come up yet. */
    static boolean inGut() {
        Scene s = mine();
        return s != null && s.kind == Kind.DIGEST && !s.over() && s.time(0) < Ending.OUT;
    }

    @Nullable
    static Scene own() {
        return mine();
    }

    static float faint(float partial) {
        Scene s = mine();
        return s == null ? 0 : s.faint(s.time(partial));
    }

    /** The one this creature is busy with, if any. */
    @Nullable
    static Scene with(Entity creature) {
        return BY_KILLER.get(creature.getId());
    }

    /** Nobody should have to die in front of a black screen. Brings up the light on whoever is in it, a little. */
    static int light(Entity who, int light) {
        Scene mine = mine();
        if (mine == null || mine.ending != who && mine.ending.by() != who.getId()) return light;
        return LightTexture.pack(Math.max(LightTexture.block(light), mine.within(mine.time(1)) ? 10 : 15), LightTexture.sky(light));
    }

    // ------------------------------------------------------------------ the screen

    /** Called when the camera has been put where the player is. */
    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        Scene s = entity == Minecraft.getInstance().player ? mine() : null;
        if (s != null) s.camera(partial, camera, turn);
    }

    static void onGui(RenderGuiEvent.Pre event) {
        Scene s = mine();
        if (s == null || s.over()) return;
        event.setCanceled(true);
        float t = s.time(event.getPartialTick().getGameTimeDeltaPartialTick(false)), dark = s.dark(t);
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.095f * ramp(t, 0, 14));
        if (s.kind == Kind.FOLD && s.within(t)) LodgerView.slats(g, t);
        if (dark > 0) g.fill(0, 0, w, h, (int) (dark * 255) << 24);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float hint = ramp(t, 26, 34) * (1 - ramp(t, 74, 84));
        if (hint > 0.05f) {
            Minecraft mc = Minecraft.getInstance();
            Component text = Component.translatable("halcyon.skip", mc.options.keyShift.getTranslatedKeyMessage());
            g.drawString(mc.font, text, w - mc.font.width(text) - 8, h - bar / 2 - 4, (int) (hint * 150) << 24 | 0xC8C8C8, false);
        }
    }

    static void onHand(RenderHandEvent event) {
        if (dying()) event.setCanceled(true);
    }

    /** The death screen waits until it is over. The news of a death can also be a moment ahead of the Ending itself. */
    static void onScreen(ScreenEvent.Opening event) {
        if (letThrough || event.isCanceled() || !(event.getNewScreen() instanceof DeathScreen screen) || !ClientConfig.DEATH_VIEW.get()) return;
        Minecraft mc = Minecraft.getInstance();
        Scene s = mine();
        if (s != null ? s.over() : mc.player == null || kept == null && mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(14), e -> e instanceof com.halcyon.entity.Titan || (e instanceof Paunch || e.distanceToSqr(mc.player) < 64) && (e instanceof com.halcyon.entity.Cast || e instanceof Paunch || e instanceof com.halcyon.entity.Cud || e instanceof com.halcyon.entity.Weaverling || e instanceof BroodMother || e instanceof Crawler || e instanceof Lodger || e instanceof com.halcyon.entity.Hollow || e instanceof Guise || e instanceof Frost || e instanceof Outgrowth || e instanceof Likeness || e instanceof Seeper || e instanceof Viper || e instanceof Echo || e instanceof Inkhound || e instanceof Swallower)).isEmpty()) return;
        if (kept == null) {
            kept = screen;
            waited = 0;
        }
        event.setCanceled(true);
    }

    /** The Ending has their body now. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity().isDeadOrDying() && BY_OWNER.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }
}
