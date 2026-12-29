package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Swallower;
import com.halcyon.hunt.Prompts.Action;
import com.halcyon.hunt.Prompts.Kind;
import com.halcyon.hunt.Prompts.Outcome;
import com.halcyon.network.PressPayload;
import com.halcyon.network.PromptPayload;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/** Shows the timed prompt the server is asking for, and tells it which keys were pressed. */
public final class PromptHud {
    private static final ResourceLocation FONT = Halcyon.id("prompt");
    static final int BONE = 0xE6DFCF, RED = 0xC2281C;
    private static final int FADE = 9;
    private static final float RADIUS = 21;

    @Nullable private static PromptPayload now, last;
    private static int age, lastAge;
    private static float loose, looseShown, looseOld, lastFill;
    private static Outcome outcome = Outcome.GONE;
    /** Keys already counted as pressed, so that one press is never two. */
    private static final Set<Action> down = EnumSet.noneOf(Action.class);

    private PromptHud() {}

    @Nullable
    static PromptPayload current() {
        return now;
    }

    static int age() {
        return age;
    }

    /** How the last one went. */
    static Outcome outcome() {
        return outcome;
    }

    public static void show(PromptPayload prompt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer(); // no time for that now
        now = prompt;
        age = 0;
        loose = looseShown = looseOld = 0;
        play(ModSounds.PROMPT.get(), 1f, 0.7f);
    }

    public static void end(int id, Outcome how) {
        if (now == null || now.id() != id) return;
        lastFill = fill(1);
        last = now;
        lastAge = 0;
        outcome = how;
        now = null;
        if (how == Outcome.GOOD) play(ModSounds.PROMPT_GOOD.get(), 1f, 0.8f);
        else if (how == Outcome.BAD) play(ModSounds.PROMPT_BAD.get(), 1f, 0.9f);
    }

    public static void loose(float amount) {
        loose = amount;
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ keys

    static KeyMapping key(Action action) {
        Options o = Minecraft.getInstance().options;
        return switch (action) {
            case LEFT -> o.keyLeft;
            case RIGHT -> o.keyRight;
            case FORWARD -> o.keyUp;
            case BACK -> o.keyDown;
            case JUMP -> o.keyJump;
            case SNEAK -> o.keyShift;
            case ATTACK -> o.keyAttack;
            case USE -> o.keyUse;
        };
    }

    static void onKey(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS || Minecraft.getInstance().screen != null) return;
        for (Action a : Action.values()) if (key(a).matches(event.getKey(), event.getScanCode())) pressed(a);
    }

    static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != GLFW.GLFW_PRESS || Minecraft.getInstance().screen != null) return;
        for (Action a : Action.values()) if (key(a).matchesMouse(event.getButton())) pressed(a);
    }

    private static void pressed(Action action) {
        down.add(action);
        if (now != null) PacketDistributor.sendToServer(new PressPayload(now.id(), action, age + partial()));
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            now = last = null;
            down.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Action a : Action.values()) { // keys that do not come from a keyboard or a mouse, such as a controller's
            boolean is = key(a).isDown();
            if (is && !down.contains(a)) pressed(a);
            else if (!is) down.remove(a);
        }
        age++;
        lastAge++;
        looseOld = looseShown;
        looseShown += (loose - looseShown) * 0.45f;
        if (last != null && lastAge > FADE) last = null;
        if (now != null && now.look().kind() == Kind.MASH && ClientConfig.HOLD_TO_STRUGGLE.get() && age % 4 == 0 && key(now.look().action()).isDown()) pressed(now.look().action());
    }

    // ------------------------------------------------------------------ drawing

    /** How much of the ring is lit. */
    private static float fill(float partial) {
        if (now == null) return 0;
        if (now.look().kind() == Kind.MASH) return Mth.lerp(partial, looseOld, looseShown);
        float t = Mth.clamp((age + partial) / Math.max(1, now.ticks()), 0, 1);
        return now.look().kind() == Kind.TIMING ? t : 1 - t;
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Player me = Minecraft.getInstance().player;
        Swallower maw = me != null && me.getVehicle() instanceof Swallower w && w.state() == Swallower.State.JAWS && !me.isDeadOrDying() ? w : null;
        if (now == null && last == null && maw == null) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2f, g.guiHeight() * 0.68f, 0);
        float size = ClientConfig.PROMPT_SIZE.get().floatValue();
        pose.scale(size, size, 1);
        if (last != null && outcome != Outcome.GONE) ending(g, (lastAge + partial) / FADE);
        if (now != null) prompt(g, partial);
        if (maw != null) throat(g, maw, partial);
        pose.popPose();
    }

    private static void prompt(GuiGraphics g, float partial) {
        float t = age + partial, in = Mth.clamp(t / 3, 0, 1), left = now.ticks() == 0 ? 1 : 1 - Mth.clamp(t / now.ticks(), 0, 1);
        Kind kind = now.look().kind();
        PoseStack pose = g.pose();
        pose.pushPose();
        float shake = kind == Kind.MASH ? 0.5f : 0.3f + 1.1f * (1 - left); // nobody's hands are steady
        pose.translate(Mth.sin(t * 2.9f) * shake * 0.6f, Mth.sin(t * 3.7f + 1) * shake * 0.6f, 0);
        float grow = 1 + 0.35f * (1 - in) * (1 - in);
        pose.scale(grow, grow, 1);
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = pose.last().pose();
        disc(to, m, 40, 0.62f * in);
        float fill = fill(partial);
        arc(to, m, RADIUS, 0.8f, 0, 1, BONE, 0.28f * in);
        switch (kind) {
            case PRESS -> arc(to, m, RADIUS, 2.1f, 0, fill, mixed(BONE, RED, Mth.clamp((0.45f - left) / 0.3f, 0, 1)), in);
            case MASH -> arc(to, m, RADIUS, 2.6f, 0, fill, BONE, in);
            case TIMING -> {
                boolean inside = fill >= now.from() && fill <= now.to();
                arc(to, m, RADIUS, inside ? 4.2f : 3.2f, now.from(), now.to(), BONE, in * (inside ? 1 : 0.6f));
                arc(to, m, RADIUS, 0.9f, 0, fill, BONE, 0.55f * in);
                hand(to, m, fill, inside ? BONE : RED, in);
            }
        }
        float push = kind == Kind.MASH ? 0.5f + 0.5f * Mth.sin(t * 1.9f) : kind == Kind.TIMING ? 0 : 0.5f + 0.5f * Mth.sin(t * 0.7f);
        cap(g, now.look().action(), BONE, in, kind == Kind.MASH ? push : 0);
        chevron(g, now.look().action(), in, push);
        caption(g, now, BONE, in);
        pose.popPose();
    }

    /** How far down they are: the lips of it at the top, and at the bottom there is no more getting out. */
    private static void throat(GuiGraphics g, Swallower maw, float partial) {
        float t = maw.clientStateAge - 1 + partial, in = Mth.clamp(t / 5, 0, 1), deep = maw.deep(partial), bad = Mth.clamp((deep - 0.45f) / 0.35f, 0, 1);
        int rgb = mixed(BONE, RED, bad);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(-74 + bad * 0.8f * Mth.sin(t * 3.1f), 0, 0);
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = pose.last().pose();
        float top = -28, bottom = 28, y = Mth.lerp(deep, top, bottom);
        disc(to, m, 40, 0.5f * in);
        for (int i = 0; i < 14; i++) { // it narrows, and it is swallowing
            float a = i / 14f, b = (i + 1) / 14f, wa = wide(a, t), wb = wide(b, t);
            for (int s = -1; s <= 1; s += 2) line(to, m, s * wa, Mth.lerp(a, top, bottom), s * wb, Mth.lerp(b, top, bottom), 1.3f, BONE, 0.75f * in);
        }
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 2; i++) { // teeth
            float x = s * (7.2f - 3.4f * i);
            line(to, m, x + s * 1.3f, top - 1, x - s * 0.6f, top + 4.5f, 1.2f, BONE, 0.9f * in);
        }
        line(to, m, -4, bottom + 2, 4, bottom + 2, 1.6f, RED, in);
        g.pose().translate(0, y, 0);
        m = pose.last().pose();
        for (float r = 0.5f; r < 2.6f; r++) arc(to, m, r, 1.2f, 0, 1, rgb, in); // whoever it is, feet last
        line(to, m, 0, -2.5f, 0, -8, 2.6f, rgb, in);
        line(to, m, -0.6f, -8, -2, -13, 1.4f, rgb, in);
        line(to, m, 0.6f, -8, 2, -13, 1.4f, rgb, in);
        pose.popPose();
    }

    private static float wide(float at, float t) {
        return 9 - 4.5f * at + 0.9f * Mth.sin(at * 9 - t * 0.35f);
    }

    private static void ending(GuiGraphics g, float t) {
        if (t >= 1 || last == null) return;
        boolean good = outcome == Outcome.GOOD;
        float a = (1 - t) * (1 - t);
        PoseStack pose = g.pose();
        pose.pushPose();
        if (!good) pose.translate(Mth.sin(t * 34) * 4 * (1 - t), t * t * 7, 0);
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = pose.last().pose();
        if (now == null) disc(to, m, 40, 0.5f * a);
        if (good) arc(to, m, RADIUS + 15 * (1 - a), 2.6f * (1 - t) + 0.4f, 0, 1, BONE, a);
        else { // it breaks where it stopped
            arc(to, m, RADIUS, 2.2f, 0, Math.max(0.04f, lastFill), RED, a);
            arc(to, m, RADIUS + 5 * t, 1.2f, 0.62f, 0.80f, RED, a * 0.8f);
            arc(to, m, RADIUS + 9 * t, 1.2f, 0.14f, 0.30f, RED, a * 0.8f);
        }
        if (now == null) {
            cap(g, last.look().action(), good ? BONE : RED, a, good ? 1 : 0);
            caption(g, last, good ? BONE : RED, a);
        }
        pose.popPose();
    }

    private static Component text(String s) {
        return Component.literal(s.toUpperCase(Locale.ROOT)).withStyle(Style.EMPTY.withFont(FONT));
    }

    private static void write(GuiGraphics g, String s, float x, float y, float scale, int rgb, float alpha) {
        if (alpha < 0.05f) return; // the font takes nearly invisible for fully visible
        var font = Minecraft.getInstance().font;
        Component c = text(s);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c.getVisualOrderText(), -font.width(c) / 2f, -2.1f, rgb | (int) (alpha * 255) << 24, false);
        g.pose().popPose();
    }

    private static void caption(GuiGraphics g, PromptPayload p, int rgb, float alpha) {
        write(g, Component.translatable("halcyon.prompt." + p.look().caption()).getString(), 0, RADIUS + 12, 0.95f, rgb, alpha * 0.9f);
    }

    /** The key itself: a mouse with the right button lit, or a key with its name on it. */
    private static void cap(GuiGraphics g, Action action, int rgb, float alpha, float pushed) {
        KeyMapping key = key(action);
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        g.pose().pushPose();
        g.pose().translate(0, pushed * 1.6f, 0);
        Matrix4f m = g.pose().last().pose();
        int button = key.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE ? key.getKey().getValue() : -1;
        if (button >= 0 && button <= 2) {
            box(to, m, -7, -10, 7, 10, 6.5f, 1.2f, rgb, alpha);
            line(to, m, -7, -1.5f, 7, -1.5f, 1, rgb, alpha * 0.8f);
            line(to, m, 0, -10, 0, -1.5f, 1, rgb, alpha * 0.8f);
            if (button == 2) line(to, m, 0, -8, 0, -3.5f, 3.4f, rgb, alpha);
            else for (float y = -8.2f; y < -2.4f; y += 0.5f) { // the lit button follows the round shoulder
                float in = y > -4.5f ? 0 : 5.2f - (float) Math.sqrt(Math.max(0, 5.2f * 5.2f - (y + 4.0f) * (y + 4.0f)));
                float a = 1.2f, b = 5.9f - in;
                if (b > a) line(to, m, button == 0 ? -b : a, y, button == 0 ? -a : b, y, 0.6f, rgb, alpha);
            }
        } else {
            String name = key.getTranslatedKeyMessage().getString();
            var font = Minecraft.getInstance().font;
            float wide = font.width(text(name)), scale = wide <= 9 ? 1.5f : Math.min(1.1f, 24 / wide);
            float half = Math.max(9.5f, wide * scale / 2 + 3.5f);
            if (half > 14.5f) half = 14.5f;
            box(to, m, -half, -9, half, 9, 3, 1.1f, rgb, alpha);
            line(to, m, -half + 3, 7.1f - pushed, half - 3, 7.1f - pushed, 0.8f, rgb, alpha * 0.45f);
            write(g, name, 0, -0.5f, scale, rgb, alpha);
        }
        g.pose().popPose();
    }

    /** An arrow outside the ring on the side to go to, so that nobody has to read the key. */
    private static void chevron(GuiGraphics g, Action action, float alpha, float push) {
        float turn = switch (action) {
            case LEFT -> 180;
            case RIGHT -> 0;
            case FORWARD -> 270;
            case BACK -> 90;
            default -> -1;
        };
        if (turn < 0) return;
        g.pose().pushPose();
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(turn));
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < 2; i++) {
            float x = RADIUS + 6 + i * 4.5f + push * 2;
            line(to, m, x, -5, x + 4, 0, 1.6f, BONE, alpha * (i == 0 ? 0.95f : 0.5f));
            line(to, m, x + 4, 0, x, 5, 1.6f, BONE, alpha * (i == 0 ? 0.95f : 0.5f));
        }
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ shapes, with soft edges

    static int mixed(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), l = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | l;
    }

    private static void vertex(VertexConsumer to, Matrix4f m, float x, float y, int rgb, float alpha) {
        to.addVertex(m, x, y, 0).setColor(rgb | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24);
    }

    /** One strip of a shape, from the a side to the b side, drawn both ways round so that it is never culled. */
    private static void quad(VertexConsumer to, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int rgb, float ab, float cd) {
        boolean front = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax) < 0;
        if (front) {
            vertex(to, m, ax, ay, rgb, ab);
            vertex(to, m, bx, by, rgb, ab);
            vertex(to, m, cx, cy, rgb, cd);
            vertex(to, m, dx, dy, rgb, cd);
        } else {
            vertex(to, m, dx, dy, rgb, cd);
            vertex(to, m, cx, cy, rgb, cd);
            vertex(to, m, bx, by, rgb, ab);
            vertex(to, m, ax, ay, rgb, ab);
        }
    }

    /** Part of a ring, clockwise from the top, from and to as parts of the whole. */
    private static void arc(VertexConsumer to, Matrix4f m, float r, float wide, float from, float end, int rgb, float alpha) {
        if (end <= from) return;
        int n = Math.max(3, (int) (72 * (end - from)));
        float soft = 0.5f, h = wide / 2;
        for (int i = 0; i < n; i++) {
            double a = Mth.lerp(i / (float) n, from, end) * Mth.TWO_PI, b = Mth.lerp((i + 1) / (float) n, from, end) * Mth.TWO_PI;
            float ax = (float) Math.sin(a), ay = (float) -Math.cos(a), bx = (float) Math.sin(b), by = (float) -Math.cos(b);
            ring(to, m, ax, ay, bx, by, r - h - soft, r - h, rgb, 0, alpha);
            ring(to, m, ax, ay, bx, by, r - h, r + h, rgb, alpha, alpha);
            ring(to, m, ax, ay, bx, by, r + h, r + h + soft, rgb, alpha, 0);
        }
    }

    private static void ring(VertexConsumer to, Matrix4f m, float ax, float ay, float bx, float by, float r0, float r1, int rgb, float a0, float a1) {
        quad(to, m, ax * r0, ay * r0, bx * r0, by * r0, bx * r1, by * r1, ax * r1, ay * r1, rgb, a0, a1);
    }

    /** A patch of dark behind it all, so that it can be read in front of anything. */
    private static void disc(VertexConsumer to, Matrix4f m, float r, float alpha) {
        int n = 36, steps = 6;
        for (int i = 0; i < n; i++) {
            double a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            for (int k = 0; k < steps; k++) {
                float u = k / (float) steps, v = (k + 1) / (float) steps;
                ring(to, m, (float) Math.cos(a), (float) Math.sin(a), (float) Math.cos(b), (float) Math.sin(b), u * r, v * r, 0x050404, alpha * fall(u), alpha * fall(v));
            }
        }
    }

    private static float fall(float u) {
        float k = 1 - u * u;
        return k * k;
    }

    private static void hand(VertexConsumer to, Matrix4f m, float at, int rgb, float alpha) {
        float x = (float) Math.sin(at * Mth.TWO_PI), y = (float) -Math.cos(at * Mth.TWO_PI);
        line(to, m, x * (RADIUS - 5), y * (RADIUS - 5), x * (RADIUS + 5), y * (RADIUS + 5), 1.8f, rgb, alpha);
    }

    static void line(VertexConsumer to, Matrix4f m, float x0, float y0, float x1, float y1, float wide, int rgb, float alpha) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1e-4f) return;
        float nx = -dy / l, ny = dx / l, h = wide / 2, s = h + 0.4f;
        quad(to, m, x0 + nx * h, y0 + ny * h, x1 + nx * h, y1 + ny * h, x1 - nx * h, y1 - ny * h, x0 - nx * h, y0 - ny * h, rgb, alpha, alpha);
        quad(to, m, x0 + nx * h, y0 + ny * h, x1 + nx * h, y1 + ny * h, x1 + nx * s, y1 + ny * s, x0 + nx * s, y0 + ny * s, rgb, alpha, 0);
        quad(to, m, x0 - nx * h, y0 - ny * h, x1 - nx * h, y1 - ny * h, x1 - nx * s, y1 - ny * s, x0 - nx * s, y0 - ny * s, rgb, alpha, 0);
    }

    /** The outline of a box with round corners. */
    private static void box(VertexConsumer to, Matrix4f m, float x0, float y0, float x1, float y1, float r, float wide, int rgb, float alpha) {
        line(to, m, x0 + r, y0, x1 - r, y0, wide, rgb, alpha);
        line(to, m, x0 + r, y1, x1 - r, y1, wide, rgb, alpha);
        line(to, m, x0, y0 + r, x0, y1 - r, wide, rgb, alpha);
        line(to, m, x1, y0 + r, x1, y1 - r, wide, rgb, alpha);
        float[][] corners = {{x1 - r, y0 + r, 0}, {x1 - r, y1 - r, 0.25f}, {x0 + r, y1 - r, 0.5f}, {x0 + r, y0 + r, 0.75f}};
        for (float[] c : corners) {
            Matrix4f at = new Matrix4f(m).translate(c[0], c[1], 0);
            arc(to, at, r, wide, c[2], c[2] + 0.25f, rgb, alpha);
        }
    }
}
