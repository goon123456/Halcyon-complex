package com.halcyon.client;

import com.halcyon.entity.Ending;
import com.halcyon.entity.Lodger;
import com.halcyon.entity.Lodger.State;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.util.TriState;

/** What it is like for whoever is being pulled into a locker. */
final class LodgerView {
    private LodgerView() {}

    @Nullable
    private static Lodger holder(@Nullable Entity who) {
        return who != null && who.isAlive() && who.getVehicle() instanceof Lodger l ? l : null;
    }

    /** They can look about, but most of what there is to look at is outside. */
    static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        Lodger l = holder(player);
        if (l == null || Minecraft.getInstance().isPaused()) return;
        float rate = l.state() == State.GRAB ? 0.45f : 0.05f, off = Mth.wrapDegrees(l.yBodyRot - player.getYRot());
        player.setYRot(player.getYRot() + off * rate);
        player.setXRot(Mth.lerp(rate, player.getXRot(), 0));
    }

    static void onHand(RenderHandEvent event) {
        if (holder(Minecraft.getInstance().player) != null) event.setCanceled(true);
    }

    /** LodgerRenderer draws them, bent and pressed as they are. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (holder(event.getEntity()) != null) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && holder(p) != null) event.setCanRender(TriState.FALSE);
    }

    /** It closes in from the sides as they go in. */
    static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Lodger l = holder(mc.player);
        if (l == null || LastMoments.dying() || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), deep = l.deep(partial) * l.brought(partial);
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight(), bands = 14;
        float in = 0.10f + 0.34f * deep + 0.012f * Mth.sin((l.tickCount + partial) * 0.33f);
        for (int i = 0; i < bands; i++) {
            int a = Math.round(w * in * i / bands), b = Math.round(w * in * (i + 1) / bands), dark = (int) (235 * deep * (1 - i / (float) bands)) << 24 | 0x120203;
            g.fill(a, 0, b, h, dark);
            g.fill(w - b, 0, w - a, h, dark);
        }
        g.fill(0, 0, w, h, (int) (150 * deep * deep) << 24);
    }

    /** The door shuts on them, and after that there are only the slits in it. */
    static void slats(GuiGraphics g, float t) {
        int w = g.guiWidth(), h = g.guiHeight();
        float shut = LastMoments.ramp(t, Ending.DOOR_SHUT - 4, Ending.DOOR_SHUT + 3), jolt = 0, gone = LastMoments.ramp(t, Ending.FOLDS[2] + 2, Ending.SEEN - 3);
        for (int f : Ending.FOLDS) jolt += LastMoments.ramp(t, f - 1, f) * (1 - LastMoments.ramp(t, f + 1, f + 8));
        g.fill(0, 0, w, h, (int) (110 * (1 - shut)) << 24 | 0x100000);
        if (shut <= 0) return;
        int edge = Math.round(w * (1 - shut)), move = Math.round(h * 0.035f * jolt * Mth.sin(t * 2.6f)), left = edge + Math.round(w * 0.24f), right = edge + Math.round(w * 0.76f), y = 0, n = 6;
        for (int i = 0; i < n; i++) { // black, but for the slits
            int top = Math.round(h * (0.30f + 0.075f * i)) + move, tall = Math.max(2, Math.round(h * 0.024f));
            g.fill(edge, y, w, top, 0xFF050404);
            g.fill(edge, top, left, top + tall, 0xFF050404);
            g.fill(right, top, w, top + tall, 0xFF050404);
            g.fillGradient(left, top, right, top + tall, 0xB0050404, 0x30050404);
            y = top + tall;
        }
        g.fill(edge, y, w, h, 0xFF050404);
        if (jolt > 0) g.fill(0, 0, w, h, (int) (150 * Math.min(1, jolt)) << 24 | 0x5A0606);
        if (gone > 0) g.fill(0, 0, w, h, (int) (255 * gone) << 24);
    }
}
