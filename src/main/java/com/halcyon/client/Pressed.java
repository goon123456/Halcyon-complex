package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Purge;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * What somebody sees who is still below when the week is over, once the walls have reached them: concrete from both sides and from above,
 * closer with every push, the gap between going red, and at each push something in them gives. The times are those of {@link Purge}.
 */
public final class Pressed {
    private static final ResourceLocation WALL = Halcyon.id("textures/block/annex_concrete.png"), STAINED = Halcyon.id("textures/block/stained_annex_concrete.png");
    /** Ticks since the walls touched them, or below nothing. */
    private static int age = -1;

    private Pressed() {}

    public static void begin() {
        age = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AbstractContainerScreen<?> && mc.player != null) mc.player.closeContainer();
    }

    public static void end() { age = -1; }

    static boolean playing() { return age >= 0; }

    private static float ramp(float t, float a, float b) { return Mth.clamp((t - a) / (b - a), 0, 1); }

    /** How far shut it is, 0 to 1: it comes on in pushes, and holds between them. */
    static float shut(float t) {
        float s = 0.30f * ramp(t, 0, 14);
        for (int i = 0; i < Purge.PUSHES.length; i++) s += (i == Purge.PUSHES.length - 1 ? 0.28f : 0.14f) * ramp(t, Purge.PUSHES[i], Purge.PUSHES[i] + 5);
        return Math.min(1, s);
    }

    /** The jolt of a push, 1 as it lands and gone half a second on. */
    private static float jolt(float t) {
        float j = 0;
        for (int push : Purge.PUSHES) if (t >= push) j = Math.max(j, 1 - ramp(t, push, push + 10));
        return j;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (age < 0) return;
        if (mc.level == null || mc.player == null) {
            age = -1;
            return;
        }
        if (!mc.isPaused() && ++age > Purge.PRESS + 60) age = -1; // they are awake somewhere else by now
    }

    static void onInput(MovementInputUpdateEvent event) {
        if (!playing()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!playing()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onScreen(ScreenEvent.Opening event) {
        if (playing() && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!playing()) return;
        float t = age + (float) event.getPartialTick(), s = shut(t), j = jolt(t);
        float shake = ClientConfig.SHAKE.get() ? 1 : 0.25f;
        // their head is turned by it, and forced back
        event.setRoll(event.getRoll() + 14 * s + shake * (j * 5 * Mth.sin(t * 2.9f) + 0.8f * s * Mth.sin(t * 1.3f)));
        event.setPitch(event.getPitch() - 26 * s * s + shake * j * 3 * Mth.sin(t * 3.7f + 1));
        event.setYaw(event.getYaw() + shake * j * 2 * Mth.sin(t * 2.3f + 2));
    }

    static void onFov(ViewportEvent.ComputeFov event) {
        if (!playing()) return;
        float t = age + (float) event.getPartialTick();
        event.setFOV(event.getFOV() * (1 - 0.30f * shut(t) + 0.06f * jolt(t)));
    }

    private static int see(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
    }

    /** A slab of the wall over part of the screen, darker towards its far edge. */
    private static void slab(GuiGraphics g, int x0, int y0, int x1, int y1, int moved, float wet) {
        if (x1 <= x0 || y1 <= y0) return;
        int tile = 96;
        g.enableScissor(x0, y0, x1, y1);
        for (int x = Math.floorDiv(x0 - moved, tile) * tile + moved; x < x1; x += tile) for (int y = Math.floorDiv(y0, tile) * tile; y < y1; y += tile) {
            g.blit(WALL, x, y, 0, 0, tile, tile, tile, tile);
            if (wet > 0.02f) {
                g.setColor(1, 1, 1, Math.min(1, wet));
                g.blit(STAINED, x, y, 0, 0, tile, tile, tile, tile);
                g.setColor(1, 1, 1, 1);
            }
        }
        g.fill(x0, y0, x1, y1, see(0x000000, 0.62f)); // it is as dark as the place is
        g.disableScissor();
    }

    static void layer(GuiGraphics g, DeltaTracker delta) {
        if (!playing()) return;
        float t = age + delta.getGameTimeDeltaPartialTick(false), s = shut(t), j = jolt(t);
        int w = g.guiWidth(), h = g.guiHeight();
        float last = ramp(t, Purge.PUSHES[Purge.PUSHES.length - 1], Purge.PUSHES[Purge.PUSHES.length - 1] + 5);
        // the gap that is left: red comes into it as they do
        float red = ramp(t, Purge.PUSHES[0], Purge.PUSHES[Purge.PUSHES.length - 1]);
        g.fill(0, 0, w, h, see(0x5a0606, 0.55f * red + 0.25f * j));
        int side = (int) (w * 0.5f * (0.10f + 0.90f * s)), top = (int) (h * 0.5f * Math.max(0, s - 0.25f) / 0.75f * 0.9f);
        int jerk = (int) (6 * j * Mth.sin(t * 2.1f));
        float wet = 0.9f * red;
        slab(g, 0, 0, side + jerk, h, side, wet);
        slab(g, w - side - jerk, 0, w, h, -side, wet);
        slab(g, side + jerk, 0, w - side - jerk, top, 0, wet);
        // the edges of the gap, where it runs
        if (red > 0) {
            g.fill(side + jerk, top, side + jerk + 3, h, see(0x3a0000, red));
            g.fill(w - side - jerk - 3, top, w - side - jerk, h, see(0x3a0000, red));
        }
        // each push: everything white for a moment, as when a bone goes
        g.fill(0, 0, w, h, see(0xffe8e0, 0.5f * Math.max(0, j - 0.7f) / 0.3f));
        // and then nothing
        g.fill(0, 0, w, h, see(0x000000, 0.35f * s + last));
    }
}
