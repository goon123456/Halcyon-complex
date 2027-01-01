package com.halcyon.client;

import static com.halcyon.client.Operating.*;

import com.halcyon.Halcyon;
import com.halcyon.entity.Surgery;
import com.halcyon.hunt.Clutch;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** What there is to see on a table: the line on their own skin, the hole that is cut in it, the eggs in there, the tool, the dish and the monitor. */
final class Chest {
    private static final int LONG = 44, IN = 10, SIDE = 5, ROWS = IN + 2 * SIDE;
    private static final float DEEP = 0.075f;
    private static final Map<String, RenderType> TYPES = new HashMap<>();
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private final Matrix4f chest;
    private final Matrix3f turn;
    private final MultiBufferSource buffers;
    private final int light;
    private final HoundPose pose;
    private final float t;

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon", () -> {}, () -> {});
        }

        static RenderType of(ResourceLocation texture) {
            return RenderType.create("halcyon_chest", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 16, true, true,
                    RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(texture, true, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }

    static RenderType type(String name) {
        return TYPES.computeIfAbsent(name, n -> Types.of(n.equals("white") ? WHITE : Halcyon.id("textures/surgery/" + n + ".png")));
    }

    Chest(HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light, float t, boolean behind) {
        int b = EndingRenderer.bones.bone.get("chest");
        Vector3f rest = EndingRenderer.bones.rest[b];
        chest = new Matrix4f(at.pose()).translate(pose.globalPosition[b]).rotate(pose.globalRotation[b]).translate(-rest.x, -rest.y, -rest.z);
        turn = new Matrix3f(at.normal()).rotate(pose.globalRotation[b]);
        if (behind) { // the same places, on the other side of them
            chest.rotateY(Mth.PI);
            turn.rotateY(Mth.PI);
        }
        this.pose = pose;
        this.buffers = buffers;
        this.light = light;
        this.t = t;
    }

    /** Between places in the units of the pictures and the body as it was made. */
    static float px(float restY) { return (MIDDLE - restY) / SIZE; }
    static float restY(float x) { return MIDDLE - x * SIZE; }

    /** How far it is pulled apart here, for the hole that the skin has under the picture. */
    static float gone(float open, float x, float y, float z) {
        if (open <= 0.03f || z < 0.04f) return 0;
        float u = px(y), v = x / SIZE, w = Operating.wide(u) * open - 0.02f;
        return u < -1 || u > 1.09f || w <= 0 ? 0 : Mth.clamp((w - Math.abs(v - Operating.middle(u))) * 30, 0, 1);
    }

    private Vector3f at(float x, float y, float up) {
        return chest.transformPosition(new Vector3f(y * SIZE, restY(x), SKIN + up));
    }

    private void vertex(VertexConsumer out, Vector3f p, float u, float v, int color, int light, Vector3f n) {
        out.addVertex(p.x, p.y, p.z, color, u, v, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
    }

    private Vector3f normal(float x, float y, float z) {
        return new Vector3f(x, y, z).mul(turn).normalize();
    }

    /** For a picture that nothing is pulled apart in. */
    private static final float WHOLE = -1;

    /** One of the big pictures over the chest, as far as the place to, with its wound held apart this far. */
    private void sheet(String name, float to, float open, float alpha, float over) {
        sheet(name, -1.5f, to, open, alpha, over);
    }

    private void sheet(String name, float from, float to, float open, float alpha, float over) {
        VertexConsumer out = buffers.getBuffer(type(name));
        float apart = open < 0 ? 1 : open;
        int color = (int) (255 * alpha) << 24 | 0xFFFFFF;
        Vector3f up = normal(0, 0, 1);
        Vector3f[] last = null;
        float[][] lastUv = null;
        for (int i = 0; i <= LONG; i++) {
            float x = Mth.clamp(Mth.lerp(i / (float) LONG, -1.5f, 1.32f), from, Math.max(from, to)), m = Operating.middle(x), w = Math.max(0.012f, Operating.wide(x)), edge = 0.86f;
            Vector3f[] now = new Vector3f[ROWS + 1];
            float[][] uv = new float[ROWS + 1][];
            for (int j = 0; j <= ROWS; j++) {
                float y, real; // where it is in the picture, and where that has been pulled to
                float deep = 0;
                if (j < SIDE) {
                    float f = j / (float) SIDE;
                    y = Mth.lerp(f, -edge, m - w);
                    real = Mth.lerp(f, -edge, m - w * apart);
                } else if (j > SIDE + IN) {
                    float f = (j - SIDE - IN) / (float) SIDE;
                    y = Mth.lerp(f, m + w, edge);
                    real = Mth.lerp(f, m + w * apart, edge);
                } else {
                    float f = 2 * (j - SIDE) / (float) IN - 1;
                    y = m + w * f;
                    real = m + w * apart * f;
                    deep = Math.max(0, open) * DEEP * Math.min(1, w / 0.2f) * Mth.sqrt(Math.max(0, 1 - f * f * f * f));
                }
                now[j] = at(x, real, over - deep);
                uv[j] = new float[] {(x * 400 + 640) / 1280, (360 - y * 400) / 720};
            }
            boolean beside = open >= 0 && name.equals("gashes"); // they end where the hole begins
            if (last != null) for (int j = 0; j < ROWS; j++) {
                if (beside && j >= SIDE && j < SIDE + IN && Math.abs(x) < 1.05f) continue;
                vertex(out, last[j], lastUv[j][0], lastUv[j][1], color, light, up);
                vertex(out, now[j], uv[j][0], uv[j][1], color, light, up);
                vertex(out, now[j + 1], uv[j + 1][0], uv[j + 1][1], color, light, up);
                vertex(out, last[j + 1], lastUv[j + 1][0], lastUv[j + 1][1], color, light, up);
            }
            last = now;
            lastUv = uv;
            if (x >= to) break;
        }
    }

    /** A small picture, size units across, flat on the body. */
    private void flat(String name, float x, float y, float size, float up, float angle, float alpha) {
        VertexConsumer out = buffers.getBuffer(type(name));
        Vector3f n = normal(0, 0, 1);
        float c = Mth.cos(angle) * size / 2, s = Mth.sin(angle) * size / 2;
        float[][] at = {{-1, 1, 0, 0}, {-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}};
        for (float[] a : at) vertex(out, at(x + a[0] * c - a[1] * s, y + a[0] * s + a[1] * c, up), a[2], a[3], (int) (255 * alpha) << 24 | 0xFFFFFF, light, n);
    }

    /** Where the blade went that it should not have. */
    private void scratches(Operating hand) {
        VertexConsumer out = buffers.getBuffer(type("white"));
        Vector3f n = normal(0, 0, 1);
        for (float[] a : hand.scratches) {
            float fx = Float.isNaN(a[2]) ? a[0] - 0.012f : a[2], fy = Float.isNaN(a[2]) ? a[1] : a[3], dx = a[0] - fx, dy = a[1] - fy, l = Math.max(0.001f, Mth.sqrt(dx * dx + dy * dy));
            for (int i = 0; i < 2; i++) { // raw, and darker in the middle
                float w = i == 0 ? 0.013f : 0.005f, sx = -dy / l * w, sy = dx / l * w, up = 0.0012f + 0.0004f * i;
                int c = i == 0 ? 0xFF9C1A16 : 0xFF3A0606;
                vertex(out, at(fx + sx, fy + sy, up), 0, 0, c, light, n);
                vertex(out, at(a[0] + sx, a[1] + sy, up), 0, 1, c, light, n);
                vertex(out, at(a[0] - sx, a[1] - sy, up), 1, 1, c, light, n);
                vertex(out, at(fx - sx, fy - sy, up), 1, 0, c, light, n);
            }
        }
    }

    void draw(Surgery s, @Nullable Operating hand, float partial, HoundMesh clutch, RenderType wet) {
        float cut = Math.max(s.cut(), hand == null ? 0 : hand.cut), open = cut < 1 ? 0 : s.open(partial), beat = Mth.sin(t * 0.26f);
        boolean empty = s.ready();
        if (s.wound()) gashes(open);
        if (cut < 1) {
            sheet("line", 9, WHOLE, 1, 0);
            if (cut > 0) {
                float from = Mth.lerp(hand == null ? s.from() : hand.from(), A0, A1), to = from + cut * (A1 - A0);
                sheet("cut", from < A0 + 0.01f ? -1.5f : from, to, WHOLE, 1, 0.0010f);
            }
            if (hand != null) scratches(hand);
        } else if (empty && open < 0.12f) sheet("cut", 9, WHOLE, 1, 0);
        else {
            sheet(s.behind() ? "spine" : "open", 9, open, 1, 0);
            if (!s.behind()) for (int i = 0; i < VESSELS.length; i++) {
                float[] v = VESSELS[i];
                boolean shut = s.clamped(i);
                float vy = Operating.middle(v[0]) + (v[1] - Operating.middle(v[0])) * open;
                flat("vessel", v[0], Operating.middle(v[0]) + (v[1] - Operating.middle(v[0])) * open, 0.34f * open * (shut ? 0.92f : 1 + (s.wound() ? 0.17f : 0.09f) * Math.max(0, beat)), -DEEP * open + 0.034f, 0, 1);
                if (shut) flat("clamp", v[0], vy, 0.34f * open, -DEEP * open + 0.040f, 0, 1);
                else if (hand != null && hand.pinching == i) flat("clamp", hand.x, hand.y, 0.34f * open * (1.25f - 0.25f * Math.min(1, hand.pinched / Operating.PINCH)), -DEEP * open + 0.040f, 0, 0.8f);
            }
        }
        int lies = 0;
        dish();
        if (s.part() != com.halcyon.graft.Graft.NONE) {
            part(s, hand, cut, open);
            if (s.behind() && cut >= 1 && open > 0.05f) cords(s, hand, open);
        } else for (int i = 0; i < EGGS.length; i++) {
            if (s.nothing(i)) continue;
            boolean out = s.out(i) || hand != null && hand.gone == i, held = hand != null && hand.holding == i;
            if (!out && (cut < 1 || open < 0.05f)) continue;
            float x = EGGS[i][0], y = Operating.middle(x) + (EGGS[i][1] - Operating.middle(x)) * open, up = -DEEP * open + 0.024f, size = open;
            if (held) {
                x = hand.x;
                y = hand.y;
                up = 0.018f;
            } else if (out) {
                x = 1.44f + 0.12f * Mth.cos(lies * 1.257f);
                y = 0.12f * Mth.sin(lies * 1.257f);
                up = 0.022f;
                size = 0.85f;
                lies++;
            }
            float wild = held ? 0.25f * Mth.sin(t * 0.7f) : 0.09f * Mth.sin(t * (0.10f + 0.02f * i) + i * 2);
            if (s.wound()) { // a tooth, or what is left of a claw
                if (out) flat("tooth" + i / 2, x, y, 0.32f, up, 1.2f + i, 1);
                else flat("tooth" + i / 2, x, y, 0.36f * size, up + 0.012f, 0.5f + i * 0.9f + (held ? 0.12f * Mth.sin(t * 0.5f) : 0), 1);
                continue;
            }
            Vector3f middle = out ? chest.transformPosition(new Vector3f(y * SIZE, restY(x), SKIN + up)) : at(x, y, up);
            clutch.drawAt("egg" + i, new Matrix4f().translation(middle).mul(new Matrix4f(turn)).rotateZ(wild).scale(1 + 0.05f * Mth.sin(t * 0.3f + i), 1, 1), new Matrix3f(turn), EGG * SIZE * size, buffers.getBuffer(wet), light);
        }
        if (empty && cut >= 1 && open < 0.5f) for (int i = 0; i < MARKS.length; i++) {
            if (s.closed(i)) flat("staple", MARKS[i], Operating.path(MARKS[i]), 0.24f, 0.003f, 0, 1);
            else mark(MARKS[i], Operating.path(MARKS[i]));
        }
        if (hand != null) tool(hand, empty);
    }

    /** What put them down, in their own skin. */
    void gashes(float open) {
        sheet("gashes", 9, open < 0.03f ? WHOLE : open, 1, -0.0006f);
    }

    /** The piece of a boss, in the dish, in the forceps, or where it is to stay. */
    private void part(Surgery s, @Nullable Operating hand, float cut, float open) {
        boolean done = s.out(0) || hand != null && hand.gone == 0, held = hand != null && hand.holding == 0, inside = done == s.putsIn();
        if (!held && inside && (cut < 1 || open < 0.05f)) return;
        float in = Operating.middle(PLACE);
        Vector3f middle = held ? at(hand.x, hand.y, 0.030f) : inside ? at(PLACE + 0.12f, in, -DEEP * open + 0.030f) : chest.transformPosition(new Vector3f(0, restY(1.44f), SKIN + 0.042f));
        GraftRenderer.small(s.part(), new Matrix4f().translation(middle).mul(new Matrix4f(turn)).rotateZ(held ? 0.2f * Mth.sin(t * 0.7f) : 0.4f).scale(1, 1, 0.75f), new Matrix3f(turn), held ? 0.085f : inside ? 0.10f * open : 0.095f, buffers, light);
    }

    private static final Tube CORD = new Tube(16, 7);

    /** Where something in the hole is, for as far as that is held apart. */
    private Vector3f within(float[] p, float open, float up) {
        return at(p[0], Operating.middle(p[0]) + (p[1] - Operating.middle(p[0])) * open, -DEEP * open + up * open);
    }

    /** The cords of the arm, and the ones they are tied to. What belongs together swells together. */
    private void cords(Surgery s, @Nullable Operating hand, float open) {
        int[] to = Operating.match(s);
        boolean in = s.putsIn() ? s.out(0) || hand != null && hand.gone == 0 : !s.out(0) && (hand == null || hand.holding != 0 && hand.gone != 0);
        for (int i = 0; i < NERVES.length; i++) {
            float beat = Operating.beat(i, t);
            float[] nerve = NERVES[to[i]], root = {nerve[0] - 0.05f, nerve[1] * 0.42f};
            boolean done = s.out(i + 1) || hand != null && hand.gone == i + 1, tied = done == s.putsIn(), held = hand != null && hand.holding == i + 1;
            cord(within(root, open, 0.030f), within(new float[] {nerve[0] - 0.03f, nerve[1] * 0.8f}, open, 0.052f), within(nerve, open, 0.040f), open, beat, 1.25f, 0xFFF0D8A8);
            if (!in) continue;
            float y = (i - 1.5f) * -0.055f;
            Vector3f from = within(new float[] {PLACE + 0.10f, Operating.middle(PLACE) + y}, open, 0.045f), end;
            if (held) end = at(hand.x, hand.y, 0.012f);
            else if (tied) end = within(nerve, open, 0.043f);
            else end = within(new float[] {LOOSE[i][0] + 0.012f * Mth.sin(t * 0.13f + i * 2), LOOSE[i][1] + 0.014f * Mth.sin(t * 0.17f + i)}, open, 0.050f);
            Vector3f half = new Vector3f(from).lerp(end, 0.55f).add(normal(0, 0, 1).mul(held || tied ? 0.012f : 0.022f));
            cord(from, half, end, open, beat, 1, 0xFFE8A89A);
        }
    }

    /** From here over there to there, with a beat that runs along it and ends in a knot. */
    private void cord(Vector3f a, Vector3f b, Vector3f c, float open, float beat, float thick, int color) {
        int n = CORD.rings;
        for (int i = 0; i < n; i++) {
            float k = i / (n - 1f);
            CORD.line[i].set(new Vector3f(a).mul((1 - k) * (1 - k))).add(new Vector3f(b).mul(2 * k * (1 - k))).add(new Vector3f(c).mul(k * k));
            CORD.thick[i] = 0.0046f * thick * open * (1 + 0.95f * beat * (0.35f + 0.65f * k) + (k > 0.86f ? 0.55f : 0)) * (i == n - 1 ? 0.35f : 1);
            CORD.light[i] = light;
        }
        CORD.draw(n, 4, 0, color, new PoseStack().last(), buffers.getBuffer(GraftRenderer.sinew()));
    }

    /** Four dots of the same pen, two either side of where a staple goes. */
    private void mark(float x, float y) {
        VertexConsumer out = buffers.getBuffer(type("white"));
        Vector3f n = normal(0, 0, 1);
        for (int i = 0; i < 4; i++) {
            float cx = x + (i % 2 * 2 - 1) * 0.03f, cy = y + (i / 2 * 2 - 1) * 0.085f;
            for (int j = 0; j < 2; j++) for (float[] a : new float[][] {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}}) vertex(out, at(cx + a[0] * (0.018f - 0.007f * j), cy + a[1] * (0.018f - 0.007f * j), 0.003f + 0.0006f * j), 0, 0, j == 0 ? 0xA0DCD6E6 : 0xF02C1266, light, n);
        }
    }

    /** A steel bowl on their belly. */
    private void dish() {
        VertexConsumer out = buffers.getBuffer(type("white"));
        float[][] rim = {{0, 0.004f}, {0.17f, 0.004f}, {0.255f, 0.034f}, {0.285f, 0.037f}, {0.27f, 0.028f}, {0.18f, -0.004f}};
        int[] shade = {150, 168, 226, 238, 120, 90};
        for (int i = 0; i < 24; i++) for (int j = 0; j < rim.length - 1; j++) for (int c = 0; c < 4; c++) {
            int r = j + (c == 1 || c == 2 ? 1 : 0), e = i + (c > 1 ? 1 : 0);
            float a = e * Mth.TWO_PI / 24, g = shade[r] * (0.80f + 0.2f * Mth.sin(a * 2 + 0.6f + j)), slope = j < 1 ? 0 : -0.5f;
            Vector3f p = chest.transformPosition(new Vector3f(rim[r][0] * SIZE * Mth.sin(a), restY(1.44f + rim[r][0] * Mth.cos(a)), SKIN - 0.004f + rim[r][1]));
            vertex(out, p, 0, 0, 0xFF000000 | (int) g << 16 | (int) g << 8 | (int) Math.min(255, g * 1.04f), light, normal(slope * Mth.sin(a), -slope * Mth.cos(a), 1));
        }
    }

    /** The picture of it stands in the air with its point on the body, turned to whoever holds it, and drawn nearer so that nothing is in front of it. */
    private void tool(Operating hand, boolean empty) {
        String name = hand.cutting() ? "scalpel" : empty ? "stapler" : hand.holding >= 0 || hand.down ? "forceps_shut" : "forceps_open";
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f right = new Vector3f(camera.getLeftVector()).negate(), top = new Vector3f(camera.getUpVector());
        Vector3f tip = at(hand.x, hand.y, (hand.down ? 0.002f : 0.016f) - (hand.holding >= 0 || !hand.cutting() && !empty ? 0 : 0));
        float near = 0.45f, size = 1.10f * SIZE * near;
        tip.mul(near);
        Vector3f corner = tip.sub(new Vector3f(right).mul(30 / 660f * size)).add(new Vector3f(top).mul(78 / 660f * size));
        VertexConsumer out = buffers.getBuffer(type(name));
        Vector3f n = normal(0, 0, 1);
        for (float[] a : new float[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}})
            vertex(out, new Vector3f(corner).add(new Vector3f(right).mul(a[0] * size)).sub(new Vector3f(top).mul(a[1] * size)), a[0], a[1], -1, light, n);
    }

    // ------------------------------------------------------------------ the monitor

    /** On an arm at the edge of the table that is away from whoever has the scalpel: the heart, the blood that is left, and how long the eggs need. */
    static void monitor(Surgery s, PoseStack stack, MultiBufferSource buffers, int light, float t, int side, boolean own) {
        stack.pushPose();
        Vector3f at = own ? new Vector3f(-0.40f, 0.36f, 0.02f) : new Vector3f(-0.50f * side, 0.42f, -0.12f), eye = own ? new Vector3f(0, 0.81f, -0.26f) : new Vector3f(0.45f * side, 0.95f, -0.32f);
        VertexConsumer out = buffers.getBuffer(type("white"));
        box(stack.last(), out, at.x - 0.008f, -0.02f, at.z - 0.008f, at.x + 0.008f, at.y, at.z + 0.008f, 0xFF8A8C8E, light);
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f(eye.x - at.x, 0, eye.z - at.z).normalize()));
        stack.mulPose(new Quaternionf().rotationX(-(float) Math.atan2(eye.y - at.y, Math.hypot(eye.x - at.x, eye.z - at.z)) * 0.8f));
        float w = 0.15f, h = 0.10f;
        box(stack.last(), out, -w - 0.012f, -h - 0.012f, -0.05f, w + 0.012f, h + 0.012f, -0.002f, 0xFFB9B6AA, light);
        PoseStack.Pose p = stack.last();
        float left = s.vitals(), rate = 0.030f + 0.035f * (1 - left), sweep = t * 0.016f % 1;
        int color = left > 0.5f ? 0x52E07A : left > 0.25f ? 0xE6C04A : 0xF0503C;
        quad(p, out, -w, -h, w, h, 0, 0xFF07100C);
        float was = 0;
        for (int i = 0; i < 90; i++) {
            float x = i / 90f, old = (sweep - x + 1) % 1, b = (((t - old / 0.016f) * rate) % 1 + 1) % 1;
            float v = 0.12f * Mth.sin(Math.min(1, b * 8) * Mth.PI) + (b > 0.20f && b < 0.32f ? Mth.sin((b - 0.20f) / 0.12f * Mth.TWO_PI) : 0) + (b > 0.45f && b < 0.65f ? 0.22f * Mth.sin((b - 0.45f) / 0.2f * Mth.PI) : 0);
            float y = 0.045f + v * 0.036f * (0.3f + 0.7f * left), x0 = -w + 0.008f + x * (2 * w - 0.016f);
            int a = (int) (255 * Math.max(0, 1 - old * 1.1f));
            if (i > 0 && a > 8) quad(p, out, x0, Math.min(was, y) - 0.0012f, x0 + 0.0034f, Math.max(was, y) + 0.0012f, 0.001f, a << 24 | color);
            was = y;
        }
        quad(p, out, -w + 0.01f, -0.020f, w - 0.01f, -0.010f, 0.001f, 0xFF1E2A22);
        quad(p, out, -w + 0.01f, -0.020f, -w + 0.01f + (2 * w - 0.02f) * left, -0.010f, 0.002f, 0xFF000000 | color);
        if (s.occupant() != null && Clutch.has(s.occupant())) {
            Font font = Minecraft.getInstance().font;
            String text = Clutch.clock(Clutch.left(s.occupant())).toString();
            stack.translate(0, -0.032f, 0.002f);
            stack.scale(0.0065f, -0.0065f, 0.0065f);
            font.drawInBatch(text, -font.width(text) / 2f, 0, 0xFF000000 | color, false, stack.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        }
        stack.popPose();
    }

    private static void quad(PoseStack.Pose p, VertexConsumer out, float x0, float y0, float x1, float y1, float z, int color) {
        for (float[] a : new float[][] {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}})
            out.addVertex(p, a[0], a[1], z).setColor(color).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
    }

    private static void box(PoseStack.Pose p, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
        float[][][] f = {{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}, {0, 0, 1}}, {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {0, 0, -1}}, {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {1, 0, 0}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}, {-1, 0, 0}}, {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}, {0, 1, 0}}, {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {0, -1, 0}}};
        for (float[][] q : f) for (int i = 0; i < 4; i++)
            out.addVertex(p, q[i][0], q[i][1], q[i][2]).setColor(color).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, q[4][0], q[4][1], q[4][2]);
    }

    /** From the camera to the body as it is drawn. */
    Matrix4f chest() {
        return chest;
    }
}
