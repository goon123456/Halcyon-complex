package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.dive.Diving;
import com.halcyon.entity.Worn;
import com.halcyon.mixin.LayersAccessor;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What somebody has on, for wherever this mod draws their body itself: armor, whatever other mods hang on people, and the diving gear.
 * The game's own layers draw it once, on a model that stands to attention with its limbs far apart, and what they draw is written down
 * instead of shown. Taken together again it lies over {@link Hide}, bends where that bends, and goes wherever that is sent.
 * Every new scene that draws a person through {@link EndingRenderer} should pass one of these.
 */
final class Armor {
    static final Armor NONE = new Armor(List.of(), Set.of(), false);
    /** How far apart the limbs are while it is written down, in blocks, and which of them is where. */
    private static final float APART = 64;
    /** Where each of Hide.PARTS turns, in pixels of the game's own model, measured down from the neck. */
    private static final float[][] PIVOT = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-2, 12, 0}, {2, 12, 0}};
    private static final int[][] AWAY = {{0, -1}, {0, 0}, {-1, 0}, {1, 0}, {-1, 1}, {1, 1}};
    /** No side of a face is longer than this, so that it can bend. */
    private static final float STEP = 1.5f * Hide.U;

    /** Moves skinned vertices that belong together so many at a time. rest: where on the body they are. */
    interface Run {
        void move(float[] rest, float[] v, int together);
    }

    /** All of it that is drawn in one way. corners: how many of them make a face. */
    private static final class Piece {
        RenderType type;
        int corners;
        /** Which of Hide.PARTS each face is on. */
        int[] part;
        /** Where it is, and then the place on the body that it covers, with normal and texture. */
        float[] at, rest, skinned;
        int[] color, overlay, light;
    }

    private final List<Piece> pieces;
    /** Parts of the body of which only the skin itself is drawn, because the clothes on it would come through. */
    final Set<String> bare;
    /** There is a helmet about the head that has no room for it. */
    final boolean enclosed;

    private Armor(List<Piece> pieces, Set<String> bare, boolean enclosed) {
        this.pieces = pieces;
        this.bare = bare;
        this.enclosed = enclosed;
    }

    /** The same body, with what is on it left to be drawn some other time. */
    Armor off() {
        return new Armor(List.of(), bare, enclosed);
    }

    // ------------------------------------------------------------------ whose it is

    private record Seen(Armor armor, int tick) {}

    private static final Map<Entity, Seen> SEEN = new WeakHashMap<>();
    private static final Map<Entity, AbstractClientPlayer> DOLLS = new WeakHashMap<>();
    private static boolean broken;

    /** What they have on now. */
    static Armor of(@Nullable Player who) {
        return who instanceof AbstractClientPlayer p ? of(p, p, 4) : NONE;
    }

    /** For a body, or a piece of one: what they had on when they died. */
    static Armor dead(Entity body, @Nullable UUID owner, CompoundTag worn) {
        if (owner == null || worn.isEmpty() || !(body.level() instanceof ClientLevel level)) return NONE;
        AbstractClientPlayer doll = DOLLS.get(body);
        if (doll == null) {
            doll = new GuiseRenderer.Borrowed(level, new GameProfile(owner, "body"));
            try {
                Worn.dress(doll, worn);
            } catch (RuntimeException e) {
                Halcyon.LOGGER.error("Could not dress a body", e);
            }
            DOLLS.put(body, doll);
        }
        doll.setPos(body.position());
        return of(body, doll, 40);
    }

    /** For something that came off somebody who is still alive: what was on it the first time it was seen. */
    static Armor kept(Entity piece, @Nullable UUID owner) {
        Seen s = SEEN.get(piece);
        if (s == null) SEEN.put(piece, s = new Seen(owner == null ? NONE : of(piece.level().getPlayerByUUID(owner)), 0));
        return s.armor;
    }

    /** Whatever it held is gone, and the next one may be somebody else's. */
    static void forget(Entity piece) {
        SEEN.remove(piece);
    }

    private static Armor of(Entity key, AbstractClientPlayer who, int lasts) {
        Seen s = SEEN.get(key);
        if (s != null && Math.abs(key.tickCount - s.tick) < lasts) return s.armor;
        Armor a = NONE;
        if (!broken) try {
            a = take(who);
        } catch (RuntimeException | LinkageError e) { // somebody else's layer. The body can still be seen without it
            broken = true;
            Halcyon.LOGGER.error("Could not see what somebody has on", e);
        }
        SEEN.put(key, new Seen(a, key.tickCount));
        return a;
    }

    // ------------------------------------------------------------------ writing it down

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Armor take(AbstractClientPlayer who) {
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getSkinMap().get(who.getSkin().model());
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelPart[][] parts = {{model.head, model.hat}, {model.body, model.jacket}, {model.rightArm, model.rightSleeve}, {model.leftArm, model.leftSleeve}, {model.rightLeg, model.rightPants}, {model.leftLeg, model.leftPants}};
        PartPose[][] was = new PartPose[6][2];
        float[][] size = new float[12][];
        boolean[] shown = new boolean[12];
        boolean crouching = model.crouching, riding = model.riding, young = model.young;
        float attack = model.attackTime;
        Page page = new Page();
        try {
            model.crouching = model.riding = model.young = false;
            model.attackTime = 0;
            for (int i = 0; i < 6; i++) for (int j = 0; j < 2; j++) {
                ModelPart p = parts[i][j];
                was[i][j] = p.storePose();
                size[i * 2 + j] = new float[] {p.xScale, p.yScale, p.zScale};
                shown[i * 2 + j] = p.visible;
                p.loadPose(PartPose.offset(PIVOT[i][0] + AWAY[i][0] * APART * 16, PIVOT[i][1] + AWAY[i][1] * APART * 16, PIVOT[i][2]));
                p.xScale = p.yScale = p.zScale = 1;
                p.visible = true;
            }
            PoseStack stack = new PoseStack();
            for (RenderLayer layer : ((LayersAccessor) renderer).halcyon$layers()) {
                if (!(layer instanceof HumanoidArmorLayer || layer instanceof ElytraLayer || layer instanceof DivingGear.Layer || layer instanceof SurgeonLook.Layer || layer.getClass().getName().endsWith("curios.client.render.CuriosLayer"))) continue;
                stack.pushPose();
                layer.render(stack, page, 0, who, 0, 0, 1, who.tickCount, 0, 0); // in the dark, so that what has light of its own can be told
                stack.popPose();
            }
        } finally {
            for (int i = 0; i < 6; i++) for (int j = 0; j < 2; j++) if (was[i][j] != null) {
                ModelPart p = parts[i][j];
                p.loadPose(was[i][j]);
                p.xScale = size[i * 2 + j][0];
                p.yScale = size[i * 2 + j][1];
                p.zScale = size[i * 2 + j][2];
                p.visible = shown[i * 2 + j];
            }
            model.crouching = crouching;
            model.riding = riding;
            model.young = young;
            model.attackTime = attack;
        }
        List<Piece> pieces = new ArrayList<>();
        page.lines.forEach((type, line) -> {
            Piece p = line.n == 0 ? null : piece(type, line);
            if (p != null) pieces.add(p);
        });
        Set<String> bare = Sleeves.covered(who);
        boolean enclosed = Diving.suited(who) || SurgeonLook.masked(who);
        return pieces.isEmpty() && bare.isEmpty() && !enclosed ? NONE : new Armor(pieces, bare, enclosed);
    }

    /** Stands in for the screen. */
    private static final class Page implements MultiBufferSource {
        final Map<RenderType, Line> lines = new LinkedHashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            return lines.computeIfAbsent(type, t -> new Line());
        }
    }

    private static final class Line implements VertexConsumer {
        /** Position, texture, normal. */
        float[] f = new float[8 * 256];
        /** Color, overlay, light. */
        int[] k = new int[3 * 256];
        int n;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if ((n + 1) * 8 > f.length) {
                f = Arrays.copyOf(f, f.length * 2);
                k = Arrays.copyOf(k, k.length * 2);
            }
            f[n * 8] = x;
            f[n * 8 + 1] = y;
            f[n * 8 + 2] = z;
            k[n * 3] = -1;
            k[n * 3 + 1] = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
            n++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            k[n * 3 - 3] = a << 24 | r << 16 | g << 8 | b;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            f[n * 8 - 5] = u;
            f[n * 8 - 4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            k[n * 3 - 2] = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            k[n * 3 - 1] = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            f[n * 8 - 3] = x;
            f[n * 8 - 2] = y;
            f[n * 8 - 1] = z;
            return this;
        }
    }

    /** Limbs back where they belong, in the space of Hide, and in squares small enough to bend. */
    @Nullable
    private static Piece piece(RenderType type, Line line) {
        int corners = type.mode() == VertexFormat.Mode.QUADS ? 4 : type.mode() == VertexFormat.Mode.TRIANGLES ? 3 : 0;
        if (corners == 0) return null;
        List<float[]> made = new ArrayList<>(); // position, normal, texture
        List<int[]> how = new ArrayList<>(); // part, color, overlay, light
        for (int face = 0; face + corners <= line.n; face += corners) {
            float mx = 0, my = 0;
            for (int i = 0; i < corners; i++) {
                mx += line.f[(face + i) * 8] / corners;
                my += line.f[(face + i) * 8 + 1] / corners;
            }
            int ax = Math.round(mx / APART), ay = Math.round(my / APART), part = -1;
            for (int i = 0; i < 6; i++) if (AWAY[i][0] == ax && AWAY[i][1] == ay) part = i;
            if (part < 0) continue;
            float[][] c = new float[corners][8];
            for (int i = 0; i < corners; i++) {
                int at = (face + i) * 8;
                c[i] = new float[] {(line.f[at] - ax * APART) * 16 * Hide.U, -((line.f[at + 1] - ay * APART) * 16 - 8) * Hide.U, -line.f[at + 2] * 16 * Hide.U, line.f[at + 5], -line.f[at + 6], -line.f[at + 7], line.f[at + 3], line.f[at + 4]};
            }
            int[] h = {part, line.k[face * 3], line.k[face * 3 + 1], line.k[face * 3 + 2]};
            if (corners == 3) {
                for (float[] v : c) add(made, how, v, h);
                continue;
            }
            int wide = steps(c[0], c[1], c[3], c[2]), high = steps(c[0], c[3], c[1], c[2]);
            for (int i = 0; i < wide; i++) for (int j = 0; j < high; j++) {
                add(made, how, between(c, i / (float) wide, j / (float) high), h);
                add(made, how, between(c, (i + 1) / (float) wide, j / (float) high), h);
                add(made, how, between(c, (i + 1) / (float) wide, (j + 1) / (float) high), h);
                add(made, how, between(c, i / (float) wide, (j + 1) / (float) high), h);
            }
        }
        int n = made.size();
        if (n == 0) return null;
        Piece p = new Piece();
        p.type = type;
        p.corners = corners;
        p.part = new int[n / corners];
        p.at = new float[n * 3];
        p.rest = new float[n * 8];
        p.skinned = new float[n * 6];
        p.color = new int[n];
        p.overlay = new int[n];
        p.light = new int[n];
        for (int i = 0; i < n; i++) {
            float[] v = made.get(i);
            int[] h = how.get(i);
            p.part[i / corners] = h[0];
            System.arraycopy(v, 0, p.at, i * 3, 3);
            System.arraycopy(v, 0, p.rest, i * 8, 8);
            under(h[0], p.rest, i * 8);
            p.color[i] = h[1];
            p.overlay[i] = h[2];
            p.light[i] = h[3];
        }
        return p;
    }

    private static void add(List<float[]> made, List<int[]> how, float[] v, int[] h) {
        made.add(v);
        how.add(h);
    }

    private static int steps(float[] a, float[] b, float[] c, float[] d) {
        return Mth.clamp(Mth.ceil(Math.max(Vector3f.distance(a[0], a[1], a[2], b[0], b[1], b[2]), Vector3f.distance(c[0], c[1], c[2], d[0], d[1], d[2])) / STEP - 0.01f), 1, 16);
    }

    private static float[] between(float[][] c, float s, float t) {
        float[] v = new float[8];
        for (int i = 0; i < 8; i++) v[i] = Mth.lerp(t, Mth.lerp(s, c[0][i], c[1][i]), Mth.lerp(s, c[3][i], c[2][i]));
        return v;
    }

    /** The place on the body below it. The scenes tell an arm from the trunk by how far out it is, and those are the numbers they go by. */
    private static void under(int part, float[] v, int i) {
        float x = v[i], y = v[i + 1], z = v[i + 2], side = part % 2 == 0 ? -1 : 1;
        switch (part) {
            case 0 -> {
                x = Mth.clamp(x, -0.2343f, 0.2343f);
                y = Mth.clamp(y, 0.4690f, 0.9375f);
                z = Mth.clamp(z, -0.2343f, 0.2343f);
            }
            case 1 -> {
                x = Mth.clamp(x, -0.2343f, 0.2343f);
                y = Mth.clamp(y, -0.2343f, 0.4685f);
            }
            case 2, 3 -> {
                x = side * Mth.clamp(x * side, 0.2360f, 0.4687f);
                y = Mth.clamp(y, -0.2343f, 0.4685f);
            }
            default -> {
                x = side * Mth.clamp(x * side, 0.0005f, 0.2343f);
                y = Mth.clamp(y, -0.9375f, -0.2410f);
            }
        }
        v[i] = x;
        v[i + 1] = y;
        v[i + 2] = part == 0 ? z : Mth.clamp(z, -0.1171f, 0.1171f);
    }

    // ------------------------------------------------------------------ putting it back on

    /** Whether a part of them is not there. */
    interface Gone {
        boolean gone(String part);
    }

    /**
     * On a body in this pose. look: what has become of the skin below it. opens: whether it goes where the skin goes, or stays when that does not.
     * own: whether they look out of this body, so that nothing hangs in front of their eyes.
     */
    void draw(HoundPose pose, float pressed, Hide.Look look, boolean opens, PoseStack.Pose at, MultiBufferSource buffers, int light, Gone gone, boolean own, @Nullable Run run) {
        HoundMesh bones = EndingRenderer.bones;
        Vector3f p = new Vector3f(), q = new Vector3f(), n = new Vector3f(), m = new Vector3f(), rest = new Vector3f(), normal = new Vector3f();
        int[] first = new int[6], second = new int[6];
        for (int i = 0; i < 6; i++) {
            String part = Hide.PARTS[i], side = part.substring(part.length() - 2);
            first[i] = bones.bone.get(i == 1 ? "hips" : part);
            second[i] = i == 0 ? first[i] : bones.bone.get(i == 1 ? "chest" : (i < 4 ? "fore" : "shin") + side);
        }
        for (Piece piece : pieces) {
            float[] v = piece.skinned;
            int count = piece.color.length;
            for (int i = 0; i < count; i++) {
                int part = piece.part[i / piece.corners];
                float y = piece.at[i * 3 + 1], t = part == 0 ? 0 : SeeperAnimator.smooth(part == 1 ? (y + 0.02f) / 0.14f : ((part < 4 ? Hide.ELBOW : Hide.KNEE) + 0.05f - y) / 0.10f);
                rest.set(piece.at[i * 3], y, piece.at[i * 3 + 2]);
                normal.set(piece.rest[i * 8 + 3], piece.rest[i * 8 + 4], piece.rest[i * 8 + 5]);
                Hide.move(pose, bones, t < 1 ? first[part] : second[part], pressed, rest, normal, p, n);
                if (t > 0 && t < 1) {
                    Hide.move(pose, bones, second[part], pressed, rest, normal, q, m);
                    p.lerp(q, t);
                    n.lerp(m, t);
                    if (n.lengthSquared() > 1e-6f) n.normalize();
                }
                put(v, i * 6, p, n);
            }
            if (run != null) {
                float[] before = v.clone();
                run.move(piece.rest, v, piece.corners);
                for (int i = 0; i < count; i++) { // what lays the skin somewhere else lays this exactly in it
                    int s = i * 6, r = i * 8;
                    float far = Math.min(1, Mth.sqrt(Mth.square(v[s] - before[s]) + Mth.square(v[s + 1] - before[s + 1]) + Mth.square(v[s + 2] - before[s + 2])) / 0.25f);
                    if (far < 0.05f) continue;
                    float out = Math.min(0.05f, 0.006f + 0.6f * Vector3f.distance(piece.at[i * 3], piece.at[i * 3 + 1], piece.at[i * 3 + 2], piece.rest[r], piece.rest[r + 1], piece.rest[r + 2])) * far;
                    float l = Mth.sqrt(v[s + 3] * v[s + 3] + v[s + 4] * v[s + 4] + v[s + 5] * v[s + 5]);
                    if (l > 1e-3f) for (int k = 0; k < 3; k++) v[s + k] += v[s + 3 + k] / l * out;
                }
            }
            SeeperRenderer.place(v, at.pose(), at.normal());
            show(piece, look, opens, buffers, light, face -> {
                int part = piece.part[face];
                return gone.gone(Hide.PARTS[part]) || own && (part == 0 || part == 1 && piece.at[face * piece.corners * 3 + 1] > 0.40f);
            });
        }
    }

    /** One part of it by itself, stiff. half: above 0 only what is over the waist, below 0 only the rest. m and n take it from where Hide has it to where it should be. */
    void part(String name, int half, Matrix4f m, Matrix3f n, @Nullable Hide.Look look, MultiBufferSource buffers, int light) {
        int part = Arrays.asList(Hide.PARTS).indexOf(name);
        Vector3f p = new Vector3f(), q = new Vector3f();
        for (Piece piece : pieces) {
            for (int i = 0; i < piece.color.length; i++) {
                if (piece.part[i / piece.corners] != part) continue;
                m.transformPosition(p.set(piece.at[i * 3], piece.at[i * 3 + 1], piece.at[i * 3 + 2]));
                n.transform(q.set(piece.rest[i * 8 + 3], piece.rest[i * 8 + 4], piece.rest[i * 8 + 5]));
                if (q.lengthSquared() > 1e-6f) q.normalize();
                put(piece.skinned, i * 6, p, q);
            }
            show(piece, look, true, buffers, light, face -> {
                if (piece.part[face] != part) return true;
                float middle = 0;
                for (int i = 0; i < piece.corners; i++) middle += piece.at[(face * piece.corners + i) * 3 + 1];
                return half * middle < 0;
            });
        }
    }

    /** The same on one limb of the game's own models: stack is where that limb's joint is, with nothing of the limb's own turn left to do. */
    void limb(String name, int half, PoseStack.Pose stack, @Nullable Hide.Look look, MultiBufferSource buffers, int light) {
        if (pieces.isEmpty()) return;
        float[] at = PIVOT[Arrays.asList(Hide.PARTS).indexOf(name)];
        float k = 1 / (16 * Hide.U);
        Matrix4f m = new Matrix4f(stack.pose()).translate(-at[0] / 16, (8 - (half == 0 ? at[1] : name.equals("torso") ? 8 : at[1])) / 16, -at[2] / 16).scale(k, -k, -k);
        part(name, half, m, new Matrix3f(stack.normal()).scale(1, -1, -1), look, buffers, light);
    }

    private static void put(float[] v, int s, Vector3f p, Vector3f n) {
        v[s] = p.x;
        v[s + 1] = p.y;
        v[s + 2] = p.z;
        v[s + 3] = n.x;
        v[s + 4] = n.y;
        v[s + 5] = n.z;
    }

    private static void show(Piece piece, @Nullable Hide.Look look, boolean opens, MultiBufferSource buffers, int light, java.util.function.IntPredicate without) {
        VertexConsumer out = null;
        int c = piece.corners;
        for (int face = 0; face < piece.part.length; face++) {
            if (without.test(face)) continue;
            int r = face * c * 8;
            if (look != null && opens) {
                float x = 0, y = 0, z = 0;
                for (int i = 0; i < c; i++) {
                    x += piece.rest[r + i * 8] / c;
                    y += piece.rest[r + i * 8 + 1] / c;
                    z += piece.rest[r + i * 8 + 2] / c;
                }
                if (look.color(x, y, z) >>> 24 > 127) continue;
            }
            if (out == null) out = buffers.getBuffer(piece.type);
            for (int i = face * c; i < face * c + c; i++) {
                int s = i * 6, own = piece.light[i];
                out.addVertex(piece.skinned[s], piece.skinned[s + 1], piece.skinned[s + 2], look == null ? piece.color[i] : tint(piece.color[i], look.mark(piece.rest[i * 8], piece.rest[i * 8 + 1], piece.rest[i * 8 + 2])),
                        piece.rest[i * 8 + 6], piece.rest[i * 8 + 7], piece.overlay[i], own == 0 ? light : own, piece.skinned[s + 3], piece.skinned[s + 4], piece.skinned[s + 5]);
            }
        }
    }

    /** What Hide.Look has to say about a place, on something that only has a color: blood, ice, or iron. */
    private static int tint(int color, int mark) {
        float wet = (mark & 255) / 255f, ice = (mark >>> 24 & 127) / 127f, r, g, b;
        if (mark < 0) {
            float over = Math.min(1, ice * 2), cold = Mth.clamp(ice * 2 - 1, 0, 1);
            r = 1 - over * 0.75f * cold;
            g = 1 - over * Mth.lerp(cold, 0.55f, 0.78f);
            b = 1 - over * Mth.lerp(cold, 0.86f, 0.78f);
        } else {
            wet = Math.min(1, wet * 1.1f);
            r = (1 - 0.45f * wet) * (1 - 0.39f * ice);
            g = (1 - 0.90f * wet) * (1 - 0.23f * ice);
            b = (1 - 0.90f * wet) * (1 - 0.10f * ice);
        }
        return color & 0xFF000000 | (int) ((color >> 16 & 255) * r) << 16 | (int) ((color >> 8 & 255) * g) << 8 | (int) ((color & 255) * b);
    }
}
