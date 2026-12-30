package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Anaconda;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Gullet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * No two of them do it the same way. The Anaconda has no room in there: it squeezes, and something breaks every time. The Gullet has
 * rings of teeth all the way down, and takes people from the feet up. In the Glutton are the others, who want company. This is what
 * that looks like from the inside, for Gut and for the part of Ending.Kind.DIGEST in there; the times are on the server in Ending.
 * Everything here is in the space of Gut: on their back, head at -Z.
 */
enum Digestion {
    SNAKE("tube", 78), TEETH("shaft", 92), CROWD("gut", 78);

    /** When the view leaves their eyes. */
    final float cut;
    final RenderType flesh, pack;
    HoundMesh walls;
    HoundPose still;
    private final String name;

    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    private static final RenderType RING = InkhoundRenderer.Types.flesh("ring"), RING_PACK = InkhoundRenderer.Types.pack("ring", Halcyon.id("textures/entity/ring.png"));
    private static final RenderType ARM = InkhoundRenderer.Types.flesh("arm"), ARM_PACK = InkhoundRenderer.Types.pack("arm", Halcyon.id("textures/entity/arm.png"));
    private static HoundMesh ring, arm;
    private static HoundPose ringPose, armPose;

    Digestion(String name, float cut) {
        this.name = name;
        this.cut = cut;
        flesh = InkhoundRenderer.Types.flesh(name);
        pack = InkhoundRenderer.Types.pack(name, Halcyon.id("textures/entity/" + name + ".png"));
    }

    static Digestion of(@Nullable Entity by) {
        return by instanceof Anaconda ? SNAKE : by instanceof Gullet ? TEETH : CROWD;
    }

    static void load(ResourceManager resources) {
        Function<String, HoundMesh> read = what -> {
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + what + map), Halcyon.id("textures/entity/" + what + map + ".png"));
            try {
                return HoundMesh.load(resources, Halcyon.id("creature/" + what + ".hmdl"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
        for (Digestion d : values()) {
            d.walls = read.apply(d.name);
            d.still = new HoundPose(d.walls);
            d.still.solve();
        }
        ringPose = new HoundPose(ring = read.apply("ring"));
        ringPose.solve();
        armPose = new HoundPose(arm = read.apply("arm"));
    }

    private static float ramp(float t, float a, float b) {
        return LastMoments.ramp(t, a, b);
    }

    private static float between(float t, float[] at, float[] v) {
        if (t <= at[0]) return v[0];
        for (int i = 1; i < at.length; i++) if (t < at[i]) return Mth.lerp((t - at[i - 1]) / (at[i] - at[i - 1]), v[i - 1], v[i]);
        return v[v.length - 1];
    }

    // ------------------------------------------------------------------ the body

    /** dying: t is the time of the Ending; otherwise it is any clock, and hurt says how near that is. */
    void lie(HoundPose pose, float t, boolean dying, float hurt) {
        switch (this) {
            case SNAKE -> squeezed(pose, t, dying, hurt);
            case TEETH -> ground(pose, t, dying, hurt);
            case CROWD -> held(pose, t, dying, hurt);
        }
    }

    /** 0 to 1: how hard it is tightening. */
    static float tight(float t, boolean dying) {
        if (!dying) return 0.55f * (float) Math.pow(0.5 + 0.5 * Mth.sin(t * 0.11f), 4);
        float k = 0;
        for (int at : Ending.CRACKS) k = Math.max(k, ramp(t, at - 5, at + 1) * (1 - 0.8f * ramp(t, at + 6, at + 18)));
        return k;
    }

    /** 0 to 1: whether this has broken yet: the arm, the leg, the ribs, the back, the neck. */
    private static float broken(int i, float t, boolean dying) {
        return dying ? ramp(t, Ending.CRACKS[i], Ending.CRACKS[i] + 2) : 0;
    }

    static float pressed(float t) {
        return 0.45f * broken(2, t, true) + 0.40f * broken(3, t, true);
    }

    private static void squeezed(HoundPose pose, float t, boolean dying, float hurt) {
        for (Quaternionf q : pose.rotation) q.identity();
        float arm = broken(0, t, dying), leg = broken(1, t, dying), ribs = broken(2, t, dying), back = broken(3, t, dying), neck = broken(4, t, dying), tight = tight(t, dying);
        float kick = (1 - 0.6f * ribs) * (1 - back) * (1 - 0.6f * tight), twitch = back * (1 - neck) * Mth.sin(t * 2.1f);
        pose.root.set(0.02f * kick * Mth.sin(t * 0.5f), -0.21f + 0.012f * Mth.sin(t * 0.09f) + 0.03f * back, -0.22f - 0.05f * back);
        pose.turn("hips", -82 + 3 * kick * Mth.sin(t * 0.63f) + 16 * back, 5 * kick * Mth.sin(t * 0.41f), 5 * kick * Mth.sin(t * 0.47f + 1) + 12 * back);
        pose.turn("chest", 5 + 3 * kick * Mth.sin(t * 0.8f) - 30 * back, 4 * kick * Mth.sin(t * 0.5f), -20 * back); // it is folding them
        pose.turn("head", 22 - 9 * kick * Math.max(0, Mth.sin(t * 0.37f)) - 8 * tight + 12 * back, 8 * kick * Mth.sin(t * 0.56f) + 96 * neck, 14 * neck + 3 * twitch);
        pose.turn("jaw", 15 + 5 * kick * Mth.sin(t * 2.2f) + 8 * tight, 0, 0);
        for (int s = 1; s >= -1; s -= 2) {
            String l = s > 0 ? "_l" : "_r";
            float beat = Mth.sin(t * 0.72f + (s > 0 ? 0 : 2.4f)), off = s > 0 ? leg : back;
            pose.turn("leg" + l, -9 + 6 * kick * beat * (1 - off) - (s > 0 ? 26 * leg : 54 * back), 0, 2 * s - (s > 0 ? 10 * leg : 0));
            pose.turn("shin" + l, 17 - 12 * kick * beat * (1 - off) - (s > 0 ? 74 * leg : -40 * back), 0, s > 0 ? -28 * leg : 24 * back); // the wrong way
            pose.turn("arm" + l, 6 * tight, 0, 3 * s);
            pose.turn("fore" + l, -8, 0, 0);
        }
        pose.solve();
        float roof = 0.17f - 0.13f * tight;
        LastMoments.hand(pose, false, -0.15f + 0.012f * Mth.sin(t * 2.1f), roof + 0.02f * Mth.sin(t * 0.9f), -0.18f + 0.04f * Mth.sin(t * 0.55f), 1 - 0.25f * ribs); // the only one that is free
        LastMoments.hand(pose, true, 0.27f, -0.18f, 0.02f, 1);
        if (arm > 0) {
            int b = EndingRenderer.bones.bone.get("fore_r");
            pose.globalRotation[b].rotateX(64 * arm * Mth.DEG_TO_RAD).rotateZ((26 + 6 * Mth.sin(t * 1.7f) * (1 - back)) * arm * Mth.DEG_TO_RAD); // it bends there, only not like this
        }
    }

    /** Where the first ring of teeth is. */
    private static final float FIRST = 0.60f;
    private static final float[] WHEN = {0, 26, 34, 62, 72, 92, 116, 142}, LINE = {-0.86f, -0.66f, -0.56f, -0.36f, -0.24f, -0.10f, 0.34f, 1.06f};

    /** How far up the body the teeth have come, from the soles at -0.94 to the crown at 0.94. */
    static float line(float t, boolean dying, float hurt) {
        return dying ? between(t, WHEN, LINE) + 0.018f * Mth.sin(t * 0.8f) : -1.03f + 0.17f * hurt * hurt;
    }

    private static void ground(HoundPose pose, float t, boolean dying, float hurt) {
        for (Quaternionf q : pose.rotation) q.identity();
        float g = line(t, dying, hurt), limp = dying ? ramp(t, 96, 116) : 0, kick = 1 - limp, shake = (dying ? 1 : 0.3f + 0.7f * hurt) * (1 - 0.5f * limp);
        pose.root.set(0.03f * shake * Mth.sin(t * 1.9f), -0.20f + 0.02f * shake * Mth.sin(t * 2.3f), FIRST + Math.min(g, 0.9f) + 0.02f * shake * Mth.sin(t * 1.4f));
        pose.turn("hips", -80 + 3 * shake * Mth.sin(t * 1.7f), 6 * shake * Mth.sin(t * 1.1f), 7 * shake * Mth.sin(t * 0.9f + 1));
        pose.turn("chest", 14 * kick + 4 * kick * Mth.sin(t * 0.8f), 7 * kick * Mth.sin(t * 0.5f), 0);
        pose.turn("head", 30 * kick - 9 * kick * Math.max(0, Mth.sin(t * 0.37f)), 9 * kick * Mth.sin(t * 0.56f) + 24 * limp, 10 * limp + 4 * shake * Mth.sin(t * 2.6f));
        pose.turn("jaw", 17 + 5 * kick * Mth.sin(t * 2.2f), 0, 0);
        for (int s = 1; s >= -1; s -= 2) {
            String l = s > 0 ? "_l" : "_r";
            float beat = Mth.sin(t * 0.9f + (s > 0 ? 0 : 2.4f)), free = dying ? 1 - ramp(t, 0, 20) : 1;
            pose.turn("leg" + l, -13 - (3 + 13 * free) * Math.max(0, beat), 0, 3 * s);
            pose.turn("shin" + l, 8 + 24 * free * Math.max(0, beat), 0, 0);
            pose.turn("arm" + l, -14 * limp, 0, (10 + 30 * limp) * s);
            pose.turn("fore" + l, -20, 0, 0);
        }
        pose.solve();
        // first at the walls, then at what has their legs, and that has their hands as well
        float hold = dying ? ramp(t, 14, 30) * (1 - ramp(t, 98, 112)) : 0.35f * hurt, slip = 0.04f * Mth.sin(t * 1.3f);
        for (int s = 1; s >= -1; s -= 2) {
            LastMoments.hand(pose, s > 0, s * (0.50f + slip * s), 0.12f + 0.05f * Mth.sin(t * 0.7f + s), pose.root.z - 0.30f + 0.07f * Mth.sin(t * 0.45f + s * 2), (1 - hold) * kick);
            LastMoments.hand(pose, s > 0, s * 0.24f, 0.10f + 0.03f * Mth.sin(t * 2 + s), FIRST - 0.07f + slip * s, hold);
        }
    }

    private static void held(HoundPose pose, float t, boolean dying, float hurt) {
        float grip = dying ? ramp(t, 0, 22) : 0.6f * hurt, fight = dying ? 1 - 0.75f * ramp(t, 60, 120) : 1;
        Gut.lie(pose, t, fight, 1 - grip, 0, dying ? ramp(t, 82, 114) : 0);
        float sink = dying ? 0.17f * ramp(t, 18, 104) + 0.10f * ramp(t, 128, 148) : 0;
        for (Vector3f p : pose.globalPosition) p.y -= sink;
        for (int s = 1; s >= -1; s -= 2) LastMoments.hand(pose, s > 0, s * (0.47f + 0.03f * Mth.sin(t * 1.1f + s)), -0.24f - sink + 0.05f * fight * Mth.sin(t * 0.8f + s), -0.12f + 0.04f * Mth.sin(t * 0.6f), grip);
    }

    // ------------------------------------------------------------------ what it does to them

    Hide.Look look(float t, boolean dying, float hurt, boolean inner) {
        float g = line(t, dying, hurt), cover = front(t, dying, hurt), blue = dying ? 0.85f * ramp(t, 4, 80) : 0.35f * hurt, mouth = dying ? ramp(t, Ending.CRACKS[2], Ending.CRACKS[2] + 14) : 0;
        return new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                float gone = switch (Digestion.this) {
                    case SNAKE -> {
                        float skin = dying ? (t - 60 - LastMoments.Scene.late(x, y)) / 60 : hurt * (15 - LastMoments.Scene.late(x, y) * 1.6f) / 62;
                        yield !inner ? skin : skin < 0.06f ? 1 : (t - 116 - LastMoments.Scene.late(x, y) * 0.5f) / 44; // it is broader than the skin in places
                    }
                    case TEETH -> {
                        float far = past(x, y, z) - g;
                        yield inner ? far > 0.38f ? 1 : (0.05f - far) / 0.06f : (0.15f - far) / 0.13f;
                    }
                    case CROWD -> inner ? 0 : 0.11f * ramp(cover, y - 0.2f, y + 0.5f); // it blisters where the wall has been on it
                };
                return (int) (255 * Mth.clamp(gone, 0, 1)) << 24 | (int) (255 * (x * 0.5f + 0.5f)) << 16 | (int) (255 * (y * 0.5f + 0.5f)) << 8 | (int) (255 * (z * 0.5f + 0.5f));
            }

            @Override
            public int mark(float x, float y, float z) {
                float wet = switch (Digestion.this) {
                    case SNAKE -> 1.6f * mouth * (float) Math.exp(-Mth.sqrt(x * x + Mth.square(y - 0.52f) + Mth.square(z - 0.235f)) / 0.12f);
                    case TEETH -> 1.6f * (float) Math.exp(-Math.max(0, past(x, y, z) - g) / 0.17f);
                    case CROWD -> 0;
                };
                float choked = Digestion.this == SNAKE ? blue * (y > 0.4687f ? 1 : 0.6f) : 0;
                return (int) (255 * Mth.clamp(wet, 0, 1)) | (int) (255 * choked) << 16;
            }
        };
    }

    /** How long this point has before the teeth reach it. Hands are held out to them, so they go before their turn. */
    private static float past(float x, float y, float z) {
        boolean limb = Math.abs(x) > 0.2345f && y < 0.4687f;
        return (limb ? 0.12f + (y + 0.234f) * 0.55f : y) + 0.030f * Mth.sin(x * 31 + z * 17) + 0.018f * Mth.sin(x * 67 - z * 43 + 1);
    }

    /** Whether there is anything of their skin left to draw, and whether what is under it shows. */
    boolean skin(float t) {
        return this != SNAKE || t < 128;
    }

    boolean raw(float t) {
        return this != CROWD;
    }

    boolean bare(float t) {
        return this == SNAKE && t > 106;
    }

    // ------------------------------------------------------------------ the walls

    /** Moves the walls, from where they were made to where they are now. */
    void breathe(float[] v, float t, float clock, boolean dying, float hurt, HoundPose pose, float lift) {
        float tight = tight(t, dying), shrunk = this == SNAKE && dying ? 0.12f * ramp(t, 60, 120) : 0;
        for (int i = 0; i < v.length; i += 6) {
            float x = v[i], y = v[i + 1], z = v[i + 2], mid = 0.05f * Mth.sin(z * 1.6f), a = (float) Mth.atan2(y - mid, x), k;
            switch (this) {
                case SNAKE -> { // rings of muscle, one after another, from the feet to the head
                    float wave = (float) Math.pow(0.5 + 0.5 * Mth.sin(z * 4.4f + clock * 0.16f), 3), near = (float) Math.exp(-Mth.square((z + 0.25f) / 0.75f));
                    k = 1 - 0.17f * wave * (1 - 0.5f * tight) - (0.24f + 0.06f * Mth.sin(z * 11 + clock * 0.5f)) * tight * near * (dying && t > cut ? 0.55f : 1) - shrunk * near - 0.025f * Mth.sin(a * 3 + clock * 0.07f + z * 3);
                }
                case TEETH -> {
                    float wave = (float) Math.pow(0.5 + 0.5 * Mth.sin(z * 3 - clock * 0.30f), 3);
                    k = 1 - 0.10f * wave * (z > 0.4f ? 0.5f : 1) - 0.03f * Mth.sin(a * 3 + clock * 0.09f + z * 4) - 0.02f * Mth.sin(a * 7 - clock * 0.2f);
                }
                default -> {
                    float wave = (float) Math.pow(0.5 + 0.5 * Mth.sin(z * 2.6f + clock * 0.13f), 3), all = 0.5f + 0.5f * Mth.sin(clock * 0.075f);
                    a = (float) Mth.atan2(y, x);
                    k = 1 - 0.15f * wave - 0.05f * all - 0.035f * Mth.sin(a * 3 + clock * 0.06f + z * 3) - 0.02f * Mth.sin(a * 5 - clock * 0.09f);
                }
            }
            v[i] = x * k;
            v[i + 1] = lift + (mid + (y - mid) * k) * (this == CROWD ? Gut.FLAT : 1);
        }
        if (this == CROWD) cover(v, t, clock, front(t, dying, hurt), pose, lift);
    }

    // ---- the Glutton's grows over them

    /** How far up the body it has grown, like line(). */
    private static float front(float t, boolean dying, float hurt) {
        return dying ? Mth.lerp(ramp(t, 14, 116), -0.80f, 0.40f) + 0.75f * ramp(t, 112, 136) : -1.3f + 0.45f * hurt;
    }

    private static final String[] ON = {"hips", "chest", "head", "leg_l", "shin_l", "leg_r", "shin_r"};
    /** Along the body: from, to, how wide and how thick, all as it stands. */
    private static final float[][] PIECE = {{0, -0.22f, 0, 0.05f, 0.30f, 0.17f}, {0, 0.05f, 0, 0.42f, 0.31f, 0.17f}, {0, 0.55f, 0, 0.90f, 0.36f, 0.33f}, {0.117f, -0.25f, 0.117f, -0.55f, 0.17f, 0.155f}, {0.117f, -0.55f, 0.117f, -0.90f, 0.17f, 0.155f}, {-0.117f, -0.25f, -0.117f, -0.55f, 0.17f, 0.155f}, {-0.117f, -0.55f, -0.117f, -0.90f, 0.17f, 0.155f}};

    private static void cover(float[] v, float t, float clock, float front, HoundPose pose, float lift) {
        if (front < -0.95f) return;
        HoundMesh m = EndingRenderer.bones;
        int n = ON.length, head = m.bone.get("head");
        Vector3f[] a = new Vector3f[n], b = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            int bone = m.bone.get(ON[i]);
            a[i] = new Vector3f(PIECE[i][0], PIECE[i][1], 0).sub(m.rest[bone]).rotate(pose.globalRotation[bone]).add(pose.globalPosition[bone]);
            b[i] = new Vector3f(PIECE[i][2], PIECE[i][3], 0).sub(m.rest[bone]).rotate(pose.globalRotation[bone]).add(pose.globalPosition[bone]);
        }
        Quaternionf back = new Quaternionf(pose.globalRotation[head]).conjugate();
        Vector3f p = new Vector3f();
        float mouth = 0.055f + 0.02f * Mth.sin(t * 2.2f);
        for (int i = 0; i < v.length; i += 6) {
            float x = v[i], y = v[i + 1], z = v[i + 2];
            if (y > lift + 0.05f || Math.abs(x) > 0.62f || Math.abs(z) > 1.25f) continue;
            float top = -9, body = 0;
            for (int j = 0; j < n; j++) {
                float dx = b[j].x - a[j].x, dz = b[j].z - a[j].z, u = Mth.clamp(((x - a[j].x) * dx + (z - a[j].z) * dz) / Math.max(1e-5f, dx * dx + dz * dz), 0, 1);
                float ox = x - a[j].x - dx * u, oz = z - a[j].z - dz * u, d = Mth.sqrt(ox * ox + oz * oz), r = PIECE[j][4], q = d / r;
                float rise = Mth.lerp(u, a[j].y, b[j].y) + (q < 0.99f ? PIECE[j][5] * (float) Math.sqrt(Math.sqrt(1 - q * q * q * q)) : PIECE[j][5] * 0.44f - (d - r) * 1.9f);
                if (rise > top) {
                    top = rise;
                    body = Mth.lerp(u, PIECE[j][1], PIECE[j][3]);
                }
            }
            if (top < y) continue;
            float k = ramp(front - body, -0.05f, 0.16f);
            if (k <= 0) continue;
            p.set(x, top, z).sub(pose.globalPosition[head]).rotate(back);
            if (p.y > 0) { // a face, under it
                for (int s = -1; s <= 1; s += 2) top -= 0.055f * (float) Math.exp(-(Mth.square(p.x - s * 0.105f) + Mth.square(p.y - 0.25f)) / 0.0032f);
                top -= 0.13f * (float) Math.exp(-(Mth.square(p.x) + Mth.square((p.y - 0.09f) * 0.8f)) / (mouth * mouth));
            }
            top += 0.006f * Mth.sin(x * 40 + z * 23) + 0.008f * Mth.sin(z * 31 - clock * 0.2f);
            float up = (top - y) * k, slope = Mth.clamp(up * 3, 0, 1);
            v[i + 1] = y + up;
            float side = Mth.clamp(x / 0.25f, -1, 1);
            v[i + 3] = Mth.lerp(slope, v[i + 3], side * 0.75f);
            v[i + 4] = Mth.lerp(slope, v[i + 4], 1 - 0.4f * Math.abs(side));
        }
    }

    // ------------------------------------------------------------------ and what is in there with them

    void others(float t, float clock, boolean dying, float hurt, HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light, float lift, boolean plain) {
        if (this == TEETH) teeth(t, clock, dying, hurt, at, buffers.getBuffer(plain ? RING_PACK : RING), light, lift);
        if (this == TEETH && (dying || hurt > 0.45f)) scraps(t, dying ? ramp(t, 4, 30) : 0.4f * hurt, at, buffers, light, lift);
        if (this == CROWD) arms(t, clock, dying, hurt, pose, at, buffers.getBuffer(plain ? ARM_PACK : ARM), light, lift);
    }

    private static void teeth(float t, float clock, boolean dying, float hurt, PoseStack.Pose at, VertexConsumer out, int light, float lift) {
        for (int i = 0; i < 4; i++) {
            float z = FIRST + 0.05f + 0.29f * i, chew = 0.5f + 0.5f * Mth.sin(clock * 0.42f - i * 1.4f), wide = (0.70f - 0.045f * i) * (1.02f - (dying ? 0.17f : 0.03f + 0.09f * hurt) * chew);
            Matrix4f m = new Matrix4f(at.pose()).translate(0, lift + 0.05f * Mth.sin(z * 1.6f) * 1f - 0.03f, z + 0.05f * chew).rotateZ((i % 2 == 0 ? 1 : -1) * clock * (dying ? 0.105f : 0.045f) + i).scale(wide);
            ring.skin(ringPose, m, new Matrix3f(at.normal()).rotateZ((i % 2 == 0 ? 1 : -1) * clock * (dying ? 0.105f : 0.045f) + i));
            ring.draw("all", out, light, dying ? red(ramp(t, 8, 80)) : red(0.4f * hurt));
        }
    }

    private static int red(float k) {
        int less = (int) (255 * (1 - 0.62f * k));
        return 0xFF000000 | (int) (255 * (1 - 0.18f * k)) << 16 | less << 8 | less;
    }

    /** What comes off. */
    private static void scraps(float t, float much, PoseStack.Pose at, MultiBufferSource buffers, int light, float lift) {
        for (int i = 0; i < 16 * much; i++) {
            float life = t * 0.046f + i * 0.377f, u = life - Mth.floor(life), n = Mth.floor(life) * 1.7f + i * 2.4f, away = 0.55f + 0.45f * Mth.sin(n * 3.1f);
            Vector3f p = new Vector3f(0.22f * Mth.sin(n) + 0.38f * u * Mth.sin(n * 1.7f), lift - 0.12f + 0.20f * Mth.cos(n * 2.3f) + 0.75f * u - 1.45f * u * u, FIRST - 0.02f - 0.95f * away * u);
            if (p.y < lift - 0.62f) continue;
            EndingRenderer.scrap(p, new Quaternionf().rotationXYZ(n + t * 0.31f, n * 2, t * 0.23f), 0.12f + 0.14f * Math.abs(Mth.sin(n * 5)), at, buffers, light);
        }
    }

    /** Where they come out of the wall (degrees from the top towards the left, and how far along), what they are after, how big they are, and which way the elbow goes. */
    private static final float[][] ARMS = {{96, 0.06f, 0.36f, -0.12f, 0, 0.85f}, {-102, -0.02f, -0.36f, -0.10f, 0, 0.85f}, {122, 0.82f, 0.14f, -0.80f, 0.10f, 0.95f}, {-128, 0.66f, -0.14f, -0.60f, 0.10f, 1.0f}, {78, -0.42f, 0.22f, 0.16f, 0.10f, 0.95f},
            {-58, -0.92f, -0.10f, 0.70f, 0.26f, 1.1f}, {136, 0.34f, 0.12f, -0.36f, 0.13f, 0.9f}, {-146, -0.34f, -0.18f, 0.02f, 0.13f, 0.9f}, {14, -0.30f, 0.02f, 0.40f, 0.16f, 1.28f}, {-22, 0.52f, -0.10f, -0.30f, 0.14f, 1.25f}};
    private static final String[] AFTER = {"fore_l", "fore_r", "shin_l", "shin_r", "chest", "head", "leg_l", "hips", "chest", "leg_r"};
    private static final float[] Z = {-1.75f, -1.60f, -1.30f, -0.80f, -0.10f, 0.60f, 1.05f, 1.35f, 1.55f, 1.75f}, WIDE = {0.10f, 0.42f, 0.72f, 0.90f, 0.92f, 0.80f, 0.60f, 0.38f, 0.20f, 0.13f}, HIGH = {0.08f, 0.36f, 0.60f, 0.74f, 0.76f, 0.68f, 0.50f, 0.32f, 0.17f, 0.12f};

    private static void arms(float t, float clock, boolean dying, float hurt, HoundPose pose, PoseStack.Pose at, VertexConsumer out, int light, float lift) {
        HoundMesh m = EndingRenderer.bones;
        for (int i = 0; i < ARMS.length; i++) {
            if (i == 5 && (!dying || t < CROWD.cut)) continue; // it would be all they could see
            if (i == 8 && dying && t > CROWD.cut) continue; // and this would be in the way after that
            float[] w = ARMS[i];
            float a = w[0] * Mth.DEG_TO_RAD, z = w[1], in = 0.93f, size = w[5];
            Vector3f from = new Vector3f(Mth.sin(a) * between(z, Z, WIDE) * in, lift + (0.05f * Mth.sin(z * 1.6f) + Mth.cos(a) * between(z, Z, HIGH) * in) * Gut.FLAT, z);
            Vector3f inward = new Vector3f(-Mth.sin(a), -Mth.cos(a), 0);
            int bone = m.bone.get(AFTER[i]);
            Vector3f to = new Vector3f(w[2], w[3], w[4]).sub(m.rest[bone]).rotate(pose.globalRotation[bone]).add(pose.globalPosition[bone]);
            if (i == 5) to.lerp(new Vector3f(0.02f, 0.90f, 0.10f).sub(m.rest[bone]).rotate(pose.globalRotation[bone]).add(pose.globalPosition[bone]), dying ? 1 - ramp(t, CROWD.cut + 4, CROWD.cut + 22) : 1); // by the hair, and later by the face
            float grip = dying ? 0.45f + 0.55f * ramp(t, i * 1.5f, 10 + i * 1.5f) : Mth.clamp(hurt * 1.5f - 0.07f * i, 0, 0.9f), drop = dying ? ramp(t, 118 + i, 140 + i) : 0;
            Vector3f wander = new Vector3f(from).add(inward.x * 0.42f * size + 0.13f * Mth.sin(clock * 0.13f + i * 2), inward.y * 0.42f * size + 0.12f * Mth.sin(clock * 0.17f + i * 1.3f), 0.18f * Mth.sin(clock * 0.09f + i * 2.7f));
            to = wander.lerp(to, grip * (1 - drop));
            to.y -= 0.02f * (dying ? Math.max(0, Mth.sin(t * 0.5f + i)) : 0);
            from.lerp(new Vector3f(from).add(inward.x * -0.6f, inward.y * -0.6f, 0), Math.max(drop, dying ? 0 : 0.5f * (1 - ramp(hurt, 0.02f + 0.05f * i, 0.2f + 0.05f * i)))); // they come out one after another

            // the elbow
            float one = 0.40f * size, two = 0.41f * size;
            Vector3f along = new Vector3f(to).sub(from);
            float l = Mth.clamp(along.length(), 0.06f, (one + two) * 0.995f);
            along.normalize();
            Vector3f pole = i == 5 ? new Vector3f(0, 0.8f, -0.5f) : new Vector3f(-0.5f * inward.x, 0.25f, 0.9f), bend = new Vector3f(pole).sub(new Vector3f(along).mul(pole.dot(along))).normalize();
            float q = (one * one - two * two + l * l) / (2 * l), h = Mth.sqrt(Math.max(0, one * one - q * q));
            Vector3f joint = new Vector3f(along).mul(q).add(new Vector3f(bend).mul(h)), last = new Vector3f(along).mul(l).sub(joint);
            Vector3f up = new Vector3f(from).sub(to).normalize().add(0, 0.6f, 0); // the back of the hand
            
            armPose.globalPosition[0].zero();
            Quaternionf fore = armPose.globalRotation[1].set(facing(last, up));
            armPose.globalRotation[0].rotationTo(new Vector3f(0, 0, 1).rotate(fore), new Vector3f(joint).normalize()).mul(fore); // the skin of it does not wring at the elbow
            armPose.globalPosition[1].set(joint).div(size);
            Quaternionf hand = armPose.globalRotation[2].set(armPose.globalRotation[1]).rotateX((14 + 16 * grip) * Mth.DEG_TO_RAD);
            armPose.globalPosition[2].set(arm.rest[2]).sub(arm.rest[1]).rotate(armPose.globalRotation[1]).add(armPose.globalPosition[1]);
            for (int f = 3; f < arm.boneCount; f++) {
                float curl = (12 + 48 * grip * (1 - drop) + 10 * Mth.sin(clock * 0.23f + f * 1.1f + i)) * Mth.DEG_TO_RAD;
                armPose.globalPosition[f].set(arm.rest[f]).sub(arm.rest[2]).rotate(hand).add(armPose.globalPosition[2]);
                if (f < 7) armPose.globalRotation[f].set(hand).rotateX(curl);
                else armPose.globalRotation[f].set(hand).rotateX(curl * 0.8f).rotateY(curl * 0.6f);
            }
            arm.skin(armPose, new Matrix4f(at.pose()).translate(from).scale(size), at.normal());
            arm.draw("all", out, light);
        }
    }

    private static Quaternionf facing(Vector3f way, Vector3f up) {
        Vector3f z = new Vector3f(way).normalize(), y = new Vector3f(up).sub(new Vector3f(z).mul(up.dot(z)));
        if (y.lengthSquared() < 1e-6f) y.set(0, 1, 0.01f).sub(new Vector3f(z).mul(z.y));
        y.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(y).cross(z), y, z));
    }

    /** How high what dissolves them stands. */
    float level(float t, boolean dying) {
        return switch (this) {
            case SNAKE -> dying ? -0.36f + 0.10f * ramp(t, 60, 110) + 0.34f * ramp(t, Ending.UNDER - 6, Ending.OUT - 4) : -0.37f;
            case TEETH -> -0.60f;
            case CROWD -> dying ? -0.37f - 0.16f * ramp(t, 10, 60) : -0.37f;
        };
    }

    /** What the Gullet could not use, among the bones. */
    static void leavings(float t, Vector3f from, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        for (int i = 0; i < 11; i++) {
            float u = Mth.clamp((t - Ending.VOMIT - i * 1.1f) / 13, 0, 1), a = i * 2.4f, r = 0.16f + 0.055f * i;
            if (u <= 0) continue;
            Vector3f p = new Vector3f(from).lerp(new Vector3f(r * Mth.sin(a), 0.04f, 0.25f + r * Mth.cos(a)), u);
            p.y = Mth.lerp(u * u, from.y + 0.3f * u, 0.06f);
            EndingRenderer.scrap(p, new Quaternionf().rotationXYZ(a + (1 - u) * 5, a * 2 + (1 - u) * 3, a * 3), 0.26f + 0.20f * Math.abs(Mth.sin(a * 5)), at, buffers, light);
        }
    }

    // ------------------------------------------------------------------ watching

    /** What they look at while they can. */
    Vector3f at(float t) {
        return switch (this) {
            case SNAKE -> new Vector3f(-0.10f, 0.10f, 0.10f).lerp(new Vector3f(0.05f, -0.10f, 0.45f), ramp(t, Ending.CRACKS[0] + 12, Ending.CRACKS[1] - 2));
            case TEETH -> new Vector3f(0, -0.12f, FIRST + 0.05f);
            case CROWD -> new Vector3f(0.30f, 0.02f, 0.10f).lerp(new Vector3f(-0.25f, -0.02f, 0.15f), ramp(t, 12, 22)).lerp(new Vector3f(0, -0.20f, 0.45f), ramp(t, 32, 44));
        };
    }

    /** And from where it is seen after that: the place, and what it looks at. */
    Vector3f[] beside(float t) {
        float u = Mth.clamp((t - cut) / (Ending.OUT - cut), 0, 1);
        return switch (this) {
            case SNAKE -> new Vector3f[] {new Vector3f(Mth.lerp(u, 0.12f, 0.06f), Mth.lerp(u, 0.13f, 0.20f), Mth.lerp(u, 0.12f, -0.06f)), new Vector3f(0, -0.12f, -0.80f)};
            case TEETH -> new Vector3f[] {new Vector3f(Mth.lerp(u, 0.48f, 0.42f), 0.38f, Mth.lerp(u, -0.32f, 0.02f)), new Vector3f(-0.06f, -0.14f, Mth.lerp(u, 0.14f, 0.52f))};
            case CROWD -> new Vector3f[] {new Vector3f(Mth.lerp(u, 0.30f, 0.12f), Mth.lerp(u, 0.28f, 0.30f), Mth.lerp(u, 0.55f, 0.12f)), new Vector3f(0, Mth.lerp(u, -0.20f, -0.34f), -0.60f)};
        };
    }

    /** Whether this bone comes up again afterwards. */
    boolean spares(int bone) {
        return this != TEETH || bone < 6 && bone != 5; // it keeps the legs, and one arm
    }
}
