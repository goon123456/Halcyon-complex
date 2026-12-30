package com.halcyon.client;

import com.halcyon.hunt.Stamina;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;

/** A thin line above the food that shows how much running is left. It is only there when it has something to say. */
public final class SprintBar {
    /** As wide as the food below it. */
    private static final float WIDE = 81;
    /** Ticks it stays after filling up. */
    private static final int LINGER = 15;

    private static float left = 1, shown = 1, old = 1, alpha, alphaOld;
    private static boolean winded;
    private static int full = LINGER;

    private SprintBar() {}

    public static void set(float amount, boolean out) {
        left = amount;
        winded = out;
    }

    /** Too out of breath to run. */
    public static boolean winded() {
        return winded;
    }

    static float left() {
        return left;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            left = shown = old = 1;
            alpha = alphaOld = 0;
            winded = false;
            full = LINGER;
            return;
        }
        if (mc.isPaused()) return;
        old = shown;
        shown += (left - shown) * 0.4f;
        if (Math.abs(left - shown) < 0.002f) shown = left;
        full = shown >= 1 ? full + 1 : 0;
        alphaOld = alpha;
        boolean wanted = full < LINGER && mc.player.isAlive() && PromptHud.current() == null; // a timed prompt needs the eyes more
        alpha = Mth.clamp(alpha + (wanted ? 0.25f : -0.12f), 0, 1);
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer() || !ClientConfig.SPRINT_BAR.get()) return;
        float partial = delta.getGameTimeDeltaPartialTick(true), a = Mth.lerp(partial, alphaOld, alpha);
        if (a <= 0.01f) return;
        // the next free row on the right: above the food, and above the air when there is any
        float y = g.guiHeight() - mc.gui.rightHeight + 5.5f, right = g.guiWidth() / 2f + 91, x = right - WIDE;
        mc.gui.rightHeight += 10;
        float fill = Mth.lerp(partial, old, shown), t = mc.player.tickCount + partial;
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        PromptHud.line(to, m, x - 1, y, right + 1, y, 4.4f, 0x050404, 0.55f * a);
        PromptHud.line(to, m, x, y, right, y, 1.6f, PromptHud.BONE, 0.2f * a);
        int rgb = winded ? PromptHud.RED : PromptHud.mixed(PromptHud.BONE, PromptHud.RED, Mth.clamp((0.35f - fill) / 0.25f, 0, 1));
        float lit = winded ? 0.7f + 0.3f * Mth.sin(t * 0.45f) : 1;
        if (fill > 0) PromptHud.line(to, m, right - WIDE * fill, y, right, y, 2.2f, rgb, lit * a); // it runs out towards the right, as the food does
        if (winded) { // this far and you can run again
            float mark = right - WIDE * Stamina.RECOVERED;
            PromptHud.line(to, m, mark, y - 2.6f, mark, y + 2.6f, 1, PromptHud.BONE, 0.9f * a);
        }
    }
}
