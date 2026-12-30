package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.network.RepairPayload;
import com.halcyon.network.RepairTouchPayload;
import com.halcyon.repair.Pipes;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * The panels of com.halcyon.repair. The world stays in sight round them, and any key for walking steps away. The pictures come from art/gui/repair.py,
 * and everything here is counted in the units of those: a panel is 480 by 300 of them.
 */
public final class RepairScreen extends Screen {
    private static final int W = 480, H = 300, WATER = 0x45D9B8, BONE = 0xD8D2B8, RED = 0xFF3A22, AMBER = 0xFFB030, GREEN = 0x58FF9A;
    private static final String[] PICTURES = {"panel_pipes", "panel_pressure", "panel_breakers", "panel_signal", "pipes_dry", "pipes_rust", "pipes_water", "wheel", "needle", "breaker_on", "breaker_off", "breaker_main", "knob", "lamp", "glow"};
    private static boolean loaded;

    private RepairPayload now;
    private int[] was;
    private long arrived, wrongAt = -10000, frame = Util.getMillis(), seizedAt = -10000, doneAt = -1;
    private final long opened = Util.getMillis();
    private boolean closing, holding;
    private final Set<Integer> stuck = new HashSet<>(); // keys that were down before it opened do not count
    private float ox, oy, k = 1;
    // pipes
    private final float[] wet = new float[64], turned = new float[64];
    // pressure
    private float wheel;
    // signal
    private int dial = -1;
    private float dialAt;

    private RepairScreen(RepairPayload p) {
        super(Component.translatable("halcyon.repair." + p.game().name().toLowerCase(Locale.ROOT)));
        now = p;
        was = p.state();
        arrived = opened;
        if (!loaded) for (String s : PICTURES) HdTexture.register(picture(s), Halcyon.id("textures/gui/repair/" + s + ".png"));
        loaded = true;
        Minecraft mc = Minecraft.getInstance();
        for (KeyMapping key : away()) if (key.getKey().getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getKey().getValue())) stuck.add(key.getKey().getValue());
    }

    private static ResourceLocation picture(String name) {
        return Halcyon.id("hd/repair/" + name);
    }

    private static KeyMapping[] away() {
        var o = Minecraft.getInstance().options;
        return new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyInventory, o.keyShift};
    }

    public static void on(RepairPayload p) {
        Minecraft mc = Minecraft.getInstance();
        RepairScreen open = mc.screen instanceof RepairScreen s ? s : null;
        if (p.what() == RepairPayload.What.OPEN) {
            if (open != null) open.closing = true; // the server knows already
            if (mc.screen == null || open != null) mc.setScreen(new RepairScreen(p));
            else PacketDistributor.sendToServer(new RepairTouchPayload(p.id(), RepairTouchPayload.LEAVE, 0));
            return;
        }
        if (open == null || open.now.id() != p.id()) return;
        if (p.what() == RepairPayload.What.CLOSE) {
            open.closing = true;
            mc.setScreen(null);
        } else open.take(p);
    }

    private void take(RepairPayload p) {
        long t = Util.getMillis();
        was = now.state();
        if (p.game() == com.halcyon.repair.Repairs.Game.PIPES) for (int i = first(); i < p.state().length; i++) {
            int a = was[i] & 15, b = p.state()[i] & 15;
            if (a != b) turned[i - first()] = Pipes.turn(a) == b ? -90 : 90;
        }
        now = p;
        arrived = t;
        if (p.what() == RepairPayload.What.WRONG) wrongAt = t;
        if (p.what() == RepairPayload.What.DONE && doneAt < 0) doneAt = t;
    }

    private void touch(int part, int value) {
        if (doneAt < 0) PacketDistributor.sendToServer(new RepairTouchPayload(now.id(), part, value));
    }

    @Override
    public void removed() {
        if (!closing) PacketDistributor.sendToServer(new RepairTouchPayload(now.id(), RepairTouchPayload.LEAVE, 0));
        closing = true;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {} // they had better see what comes

    // ---- hands
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (stuck.contains(key)) return true;
        for (KeyMapping m : away()) if (m.matches(key, scan)) { onClose(); return true; }
        if (key == GLFW.GLFW_KEY_SPACE) { hold(true); return true; }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        stuck.remove(key);
        if (key == GLFW.GLFW_KEY_SPACE) hold(false);
        return super.keyReleased(key, scan, modifiers);
    }

    private void hold(boolean on) {
        if (now.game() != com.halcyon.repair.Repairs.Game.PRESSURE || holding == on) return;
        holding = on;
        touch(0, on ? 1 : 0);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        float x = (float) (mx - ox) / k, y = (float) (my - oy) / k;
        int[] s = now.state();
        switch (now.game()) {
            case PRESSURE -> hold(true);
            case PIPES -> {
                int at = tile(x, y);
                if (at < 0 || s[first() + at] == 0) return true;
                if ((s[first() + at] & Pipes.SEIZED) != 0) {
                    seizedAt = Util.getMillis();
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_HIT, .6f, .8f));
                } else touch(at, button == 1 ? 1 : 0);
            }
            case BREAKERS -> {
                for (int i = 0; i < s[0]; i++) { float[] b = breaker(i, s[0]); if (x >= b[0] && x <= b[0] + 56 && y >= b[1] && y <= b[1] + 63) touch(i, 0); }
            }
            case SIGNAL -> {
                for (int i = 0; i < s[0]; i++) if (Math.abs(x - knob(i, s[0])) < 62 && Math.abs(y - 236) < 32) { dial = i; dialAt = s[1 + i]; }
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        hold(false);
        dial = -1;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dial >= 0) set(dial, dialAt + (float) (dx - dy) / k * .45f);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sideways, double up) {
        if (now.game() != com.halcyon.repair.Repairs.Game.SIGNAL) return true;
        float x = (float) (mx - ox) / k;
        for (int i = 0; i < now.state()[0]; i++) if (Math.abs(x - knob(i, now.state()[0]) - 20) < 66) set(i, now.state()[1 + i] + (float) up * 2);
        return true;
    }

    private void set(int i, float value) {
        value = Mth.clamp(value, 0, 100);
        if (i == dial) dialAt = value;
        if (Math.round(value) == now.state()[1 + i]) return;
        now.state()[1 + i] = Math.round(value); // shown at once, and the server says the same a moment later
        touch(i, Math.round(value));
    }

    /** For the checks: does what the hint says with the mouse, the way a person would. */
    void work(int[] hint) {
        if (doneAt >= 0) return;
        int[] s = now.state();
        switch (now.game()) {
            case PRESSURE -> { // looks a little ahead
                float to = s[0] + (s[0] - was[0]) * 9;
                if (to < (s[1] + s[2]) / 2f) mouseClicked(ox + 350 * k, oy + 153 * k, 0); else mouseReleased(ox + 350 * k, oy + 153 * k, 0);
            }
            case PIPES -> { if (hint != null) { float c = cell(); mouseClicked(ox + (left() + (hint[0] % s[0] + .5f) * c) * k, oy + (top() + (hint[0] / s[0] + .5f) * c) * k, 0); } }
            case BREAKERS -> { if (hint != null) { float[] b = breaker(hint[0], s[0]); mouseClicked(ox + (b[0] + 28) * k, oy + (b[1] + 30) * k, 0); } }
            case SIGNAL -> {
                if (hint == null) { mouseReleased(0, 0, 0); return; }
                double x = ox + knob(hint[0], s[0]) * k, y = oy + 236 * k;
                if (dial != hint[0]) { mouseReleased(x, y, 0); mouseClicked(x, y, 0); }
                mouseDragged(x, y, 0, Mth.clamp((hint[1] - dialAt) / .45f, -14, 14) * k, 0);
            }
        }
    }

    boolean done() { return doneAt >= 0; }
    boolean wrong() { return Util.getMillis() - wrongAt < 2000; }

    // ---- where things are
    private int first() { return 4 + now.state()[3]; }
    private float cell() { return Math.min(Math.min(424f / (now.state()[0] + 2), 214f / now.state()[1]), 60); }
    private float left() { return 240 - now.state()[0] * cell() / 2; }
    private float top() { return 155 - now.state()[1] * cell() / 2; }

    private int tile(float x, float y) {
        int a = Mth.floor((x - left()) / cell()), b = Mth.floor((y - top()) / cell());
        return a < 0 || b < 0 || a >= now.state()[0] || b >= now.state()[1] ? -1 : b * now.state()[0] + a;
    }

    private static float[] breaker(int i, int many) {
        int row = (many + 1) / 2, in = i < row ? row : many - row, at = i < row ? i : i - row;
        return new float[] {182 - in * 38f + at * 76 + 10, i < row ? 56 : 172};
    }

    private static float knob(int i, int many) { return 240 + (i - (many - 1) / 2f) * 138 - 22; }

    // ---- eyes
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long t = Util.getMillis();
        float dt = Math.min(.1f, (t - frame) / 1000f), in = Mth.clamp((t - opened) / 160f, 0, 1), since = (t - wrongAt) / 1000f;
        frame = t;
        in = 1 - (1 - in) * (1 - in);
        k = Math.min(width / (W + 24f), (height - 42) / (H + 24f)); // their hearts stay in sight as well
        ox = (width - W * k) / 2;
        oy = (height - 42 - (H + 16) * k) / 2;
        g.fill(0, 0, width, height, (int) (in * 90) << 24);
        g.flush();
        float shake = since < .45f ? (1 - since / .45f) * 5 : 0;
        g.pose().pushPose();
        g.pose().translate(ox + Mth.sin(t * .09f) * shake * k, oy + Mth.cos(t * .073f) * shake * k + (1 - in) * 40 * k, 0);
        g.pose().scale(k, k, 1);
        float x = (mouseX - ox) / k, y = (mouseY - oy) / k;
        String name = now.game().name().toLowerCase(Locale.ROOT);
        draw(g, "panel_" + name, 0, 0, W, H, 0xFFFFFF, in);
        PromptHud.write(g, title.getString(), 240, 21.5f, 1.55f, BONE, in * .95f);
        switch (now.game()) {
            case PIPES -> pipes(g, x, y, dt);
            case PRESSURE -> pressure(g, t, dt);
            case BREAKERS -> breakers(g, x, y, t);
            case SIGNAL -> signal(g, t);
        }
        boolean done = doneAt >= 0, seized = t - seizedAt < 1200;
        String say = done ? "halcyon.repair.done" : since < 1.6f ? "halcyon.repair." + name + ".wrong" : seized ? "halcyon.repair.seized" : "halcyon.repair." + name + ".how";
        PromptHud.write(g, Component.translatable(say).getString(), 240, 281.5f, .92f, done ? GREEN : since < 1.6f || seized ? RED : BONE, in * .9f);
        PromptHud.write(g, Component.translatable("halcyon.repair.leave").getString(), 240, H + 9, .8f, BONE, in * .6f);
        g.flush();
        g.pose().popPose();
        if (since < .3f) g.fill(0, 0, width, height, (now.game() == com.halcyon.repair.Repairs.Game.PRESSURE ? 0xFFFFFF : 0xFFE0A0) | (int) ((1 - since / .3f) * 120) << 24); // a flash over all of it
    }

    private void pipes(GuiGraphics g, float mx, float my, float dt) {
        int[] s = now.state();
        int w = s[0], h = s[1], in = s[2], first = first(), over = tile(mx, my);
        int[] tiles = java.util.Arrays.copyOfRange(s, first, s.length), far = Pipes.flow(w, h, in, tiles);
        float c = cell(), x0 = left(), y0 = top();
        float[] before = wet.clone();
        for (int i = 0; i < tiles.length; i++) { // it takes a moment to get there
            boolean fed = far[i] == 0;
            if (far[i] > 0) for (int d = 0; d < 4; d++) { int n = Pipes.next(w, h, i, d); fed |= n >= 0 && far[n] == far[i] - 1 && (tiles[i] >> d & 1) != 0 && before[n] > .6f; }
            wet[i] = Mth.clamp(wet[i] + (fed ? 14 : -7) * dt, 0, 1);
            turned[i] *= (float) Math.exp(-dt * 22);
        }
        pipe(g, "pipes_dry", 10, x0 - c, y0 + in * c, c, 0, 1);
        pipe(g, "pipes_water", 10, x0 - c, y0 + in * c, c, 0, 1);
        for (int i = 0; i < tiles.length; i++) {
            float x = x0 + i % w * c, y = y0 + i / w * c;
            boolean rust = (tiles[i] & Pipes.SEIZED) != 0;
            box(g, x + .8f, y + .8f, x + c - .8f, y + c - .8f, i == over && tiles[i] != 0 && !rust && doneAt < 0 ? 0xD8E8E0 : 0, i == over && tiles[i] != 0 && !rust ? .16f : .20f);
            if (tiles[i] == 0) continue;
            pipe(g, rust ? "pipes_rust" : "pipes_dry", tiles[i] & 15, x, y, c, turned[i], 1);
            if (wet[i] > .01f) pipe(g, "pipes_water", tiles[i] & 15, x, y, c, turned[i], wet[i] * (.86f + .14f * Mth.sin(frame * .006f - far[i])));
        }
        for (int o = 0; o < s[3]; o++) {
            int row = s[4 + o], end = row * w + w - 1;
            float x = x0 + w * c, y = y0 + row * c;
            boolean on = wet[end] > .6f && (tiles[end] & 2) != 0;
            pipe(g, "pipes_dry", 10, x, y, c, 0, 1);
            if (on) pipe(g, "pipes_water", 10, x, y, c, 0, 1);
            lamp(g, x + c / 2, y + c / 2, c * .42f, on ? WATER : RED, on ? 1 : .55f + .25f * Mth.sin(frame * .005f));
        }
    }

    private void pipe(GuiGraphics g, String sheet, int mask, float x, float y, float c, float turn, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x + c / 2, y + c / 2, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(turn));
        float u = mask % 4 / 4f, v = mask / 4 / 4f, e = .5f / 576;
        quad(g, sheet, -c / 2, -c / 2, c, c, u + e, v + e, u + .25f - e, v + .25f - e, 0xFFFFFF, alpha);
        g.pose().popPose();
    }

    private void lamp(GuiGraphics g, float x, float y, float size, int rgb, float how) {
        draw(g, "lamp", x - size / 2, y - size / 2, size, size, 0xFFFFFF, 1);
        draw(g, "glow", x - size * .7f, y - size * .7f, size * 1.4f, size * 1.4f, rgb, how);
    }

    private float between(int i) {
        return Mth.lerp(Mth.clamp((frame - arrived) / 50f, 0, 1), was[i], now.state()[i]) / 1000f;
    }

    private void pressure(GuiGraphics g, long t, float dt) {
        float cx = 170, cy = 153, p = between(0), lo = between(1), hi = between(2), full = between(3);
        boolean inside = p >= lo && p <= hi;
        arc(g, cx, cy, 58, 74, lo, hi, 0x12806A, inside ? .85f : .6f);
        arc(g, cx, cy, 72, 74, lo, hi, 0x0A4A3C, .9f);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(135 + p * 270 + (p > .85f ? Mth.sin(t * .08f) * 1.5f : 0)));
        draw(g, "needle", -84, -84, 168, 168, 0xFFFFFF, 1);
        g.pose().popPose();
        boolean turning = now.state()[4] != 0;
        wheel += (turning ? 170 : p > .02f ? -110 : 0) * dt;
        g.pose().pushPose();
        g.pose().translate(350, 153, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(wheel));
        draw(g, "wheel", -64, -64, 128, 128, turning ? 0xFFFFFF : 0xC8C8C8, 1);
        g.pose().popPose();
        float top = Mth.lerp(full, 249, 60);
        box(g, 428, top, 444, 250, 0x1E8C76, .95f);
        box(g, 430, top, 434, 250, WATER, .55f);
        box(g, 428, top, 444, top + 1.6f, 0xB8FFF0, .9f);
        if (p > .85f) lamp(g, 436, 47, 16, RED, t / 120 % 2 == 0 ? 1 : .2f);
        else lamp(g, 436, 47, 16, inside ? GREEN : AMBER, inside ? 1 : .35f);
    }

    private void breakers(GuiGraphics g, float mx, float my, long t) {
        int[] s = now.state();
        for (int i = 0; i < s[0]; i++) {
            float[] b = breaker(i, s[0]);
            boolean on = (s[3] >> i & 1) != 0, over = mx >= b[0] && mx <= b[0] + 56 && my >= b[1] && my <= b[1] + 63;
            draw(g, on ? "breaker_on" : "breaker_off", b[0], b[1], 56, 63, over ? 0xFFFFFF : 0xDCDCDC, 1);
            PromptHud.write(g, s[4 + i] + " A", b[0] + 28, b[1] + 73, 1.45f, on ? AMBER : BONE, 1);
        }
        boolean trip = t - wrongAt < 900, blink = t / 110 % 2 == 0;
        PromptHud.write(g, trip ? "---" : String.valueOf(s[2]), 406, 86, 3.1f, doneAt >= 0 ? GREEN : trip ? RED : AMBER, trip && blink ? .25f : 1);
        PromptHud.write(g, String.valueOf(s[1]), 406, 150, 3.1f, doneAt >= 0 ? GREEN : RED, 1);
        draw(g, "breaker_main", 374, 186, 64, 72, trip && blink ? 0xFFFFFF : 0xB0B0B0, 1);
        lamp(g, 406, 200, 15, trip ? RED : GREEN, trip ? (blink ? 1 : .1f) : .75f);
    }

    private void signal(GuiGraphics g, long t) {
        int[] s = now.state();
        float go = t * .0011f, noise = .5f + now.hard() * .7f;
        boolean near = s[7] > 0 || doneAt >= 0;
        trace(g, s[4], s[5], s[6], go, noise, t, AMBER, .22f, 5);
        trace(g, s[4], s[5], s[6], go, noise, t, AMBER, .60f, 1.6f);
        trace(g, s[1], s[2], s[3], go, .3f, t + 77, near ? 0xC8FFE0 : GREEN, .25f, 5);
        trace(g, s[1], s[2], s[3], go, .3f, t + 77, near ? 0xE8FFF4 : GREEN, .95f, 1.5f);
        box(g, 160, 184, 320, 188, 0x0C3A28, .9f);
        box(g, 160, 184, 160 + 160 * (doneAt >= 0 ? 1 : s[7] / 100f), 188, GREEN, .95f);
        String[] names = {"often", "far", "start"};
        for (int i = 0; i < s[0]; i++) {
            float x = knob(i, s[0]);
            g.pose().pushPose();
            g.pose().translate(x, 236, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-135 + s[1 + i] * 2.7f));
            draw(g, "knob", -27, -27, 54, 54, dial == i ? 0xFFFFFF : 0xD0D0D0, 1);
            g.pose().popPose();
            PromptHud.write(g, Component.translatable("halcyon.repair.signal." + names[i]).getString(), x + 58, 236, 1.05f, BONE, .95f);
        }
    }

    /** One trace on the scope. The dials are how often it swings, how far, and where it starts. */
    private void trace(GuiGraphics g, int often, int far, int start, float go, float noise, long t, int rgb, float alpha, float thick) {
        float waves = 1.5f + often * .05f, high = 8 + far * .5f, from = start * .01f * Mth.TWO_PI;
        java.util.Random r = new java.util.Random(t / 60);
        BufferBuilder to = begin();
        Matrix4f m = g.pose().last().pose();
        float px = 0, py = 0;
        for (int i = 0; i <= 210; i++) {
            float x = 32 + i * 416f / 210, y = 116 - high * Mth.sin((x - 32) / 416 * waves * Mth.TWO_PI + from + go) + (r.nextFloat() - .5f) * noise * 2;
            if (i > 0) {
                float dx = x - px, dy = y - py, l = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / l * thick / 2, ny = dx / l * thick / 2;
                corner(to, m, px + nx, py + ny, rgb, alpha); corner(to, m, x + nx, y + ny, rgb, alpha); corner(to, m, x - nx, y - ny, rgb, alpha); corner(to, m, px - nx, py - ny, rgb, alpha);
            }
            px = x;
            py = y;
        }
        end(to);
    }

    // ---- the pen
    private static void draw(GuiGraphics g, String name, float x, float y, float w, float h, int rgb, float alpha) {
        quad(g, name, x, y, w, h, 0, 0, 1, 1, rgb, alpha);
    }

    private static void quad(GuiGraphics g, String name, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int rgb, float alpha) {
        g.flush(); // whatever was written before lies under it
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, picture(name));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        int c = rgb | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24;
        Matrix4f m = g.pose().last().pose();
        BufferBuilder to = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        to.addVertex(m, x, y, 0).setUv(u0, v0).setColor(c);
        to.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(c);
        to.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(c);
        to.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(c);
        BufferUploader.drawWithShader(to.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    private static BufferBuilder begin() {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void corner(BufferBuilder to, Matrix4f m, float x, float y, int rgb, float alpha) {
        to.addVertex(m, x, y, 0).setColor(rgb | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24);
    }

    private static void end(BufferBuilder to) {
        BufferUploader.drawWithShader(to.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void box(GuiGraphics g, float x0, float y0, float x1, float y1, int rgb, float alpha) {
        g.flush();
        BufferBuilder to = begin();
        Matrix4f m = g.pose().last().pose();
        corner(to, m, x0, y0, rgb, alpha); corner(to, m, x0, y1, rgb, alpha); corner(to, m, x1, y1, rgb, alpha); corner(to, m, x1, y0, rgb, alpha);
        end(to);
    }

    /** Part of a ring on the dial, from and to as parts of what it can show. */
    private static void arc(GuiGraphics g, float cx, float cy, float r0, float r1, float from, float to, int rgb, float alpha) {
        g.flush();
        BufferBuilder b = begin();
        Matrix4f m = g.pose().last().pose();
        int n = 40;
        for (int i = 0; i < n; i++) {
            float a = (float) Math.toRadians(135 + 270 * Mth.lerp(i / (float) n, from, to)), c = (float) Math.toRadians(135 + 270 * Mth.lerp((i + 1) / (float) n, from, to));
            corner(b, m, cx + r0 * Mth.cos(a), cy + r0 * Mth.sin(a), rgb, alpha); corner(b, m, cx + r1 * Mth.cos(a), cy + r1 * Mth.sin(a), rgb, alpha);
            corner(b, m, cx + r1 * Mth.cos(c), cy + r1 * Mth.sin(c), rgb, alpha); corner(b, m, cx + r0 * Mth.cos(c), cy + r0 * Mth.sin(c), rgb, alpha);
        }
        end(b);
    }
}
