package com.halcyon.client;

import com.halcyon.entity.Hollow;
import com.halcyon.entity.Hollow.State;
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
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;

/** What it is like for whoever it is putting on. */
final class HollowView {
    private HollowView() {}

    @Nullable
    private static Hollow wearing(@Nullable Entity who) {
        return who != null && who.isAlive() && who.getVehicle() instanceof Hollow h ? h : null;
    }

    static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        Hollow h = wearing(player);
        if (h == null || Minecraft.getInstance().isPaused() || h.state() != State.WEAR) return;
        player.setYRot(player.getYRot() + Mth.wrapDegrees(h.yBodyRot - h.yBodyRotO)); // where the legs go they go
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Hollow h = wearing(Minecraft.getInstance().player);
        if (h == null || !ClientConfig.SHAKE.get()) return;
        float partial = (float) event.getPartialTick(), t = h.tickCount + partial, jerk = Math.max(0, 1 - (h.clientFlinchAge + partial) / 9), tug = h.state() == State.GRAB ? 1 : 0.25f + jerk;
        event.setRoll(event.getRoll() + 2.4f * tug * Mth.sin(t * 0.7f));
        event.setPitch(event.getPitch() + 1.6f * tug * Mth.sin(t * 0.9f + 1));
    }

    static void onHand(RenderHandEvent event) {
        if (wearing(Minecraft.getInstance().player) != null) event.setCanceled(true);
    }

    /** HollowRenderer draws them, as much of them as there is to see. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (wearing(event.getEntity()) != null) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && wearing(p) != null) event.setCanRender(TriState.FALSE);
    }

    /** There is not much light in there. */
    static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Hollow h = wearing(mc.player);
        if (h == null || LastMoments.dying() || !mc.options.getCameraType().isFirstPerson()) return;
        float in = LastMoments.ramp(h.on(event.getPartialTick().getGameTimeDeltaPartialTick(false)), 1.9f, 2.4f);
        if (in <= 0) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), y = g.guiHeight(), bands = 12;
        for (int i = 0; i < bands; i++) {
            int a = Math.round(w * 0.3f * i / bands), b = Math.round(w * 0.3f * (i + 1) / bands), dark = (int) (170 * in * (1 - i / (float) bands)) << 24 | 0x140604;
            g.fill(a, 0, b, y, dark);
            g.fill(w - b, 0, w - a, y, dark);
        }
    }
}
