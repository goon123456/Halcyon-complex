package com.halcyon.client;

import com.halcyon.entity.Butcher.State;
import com.halcyon.entity.Surgeon;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;

/** What it is like to be carried off, strapped down, and to come round afterwards. */
final class SurgeonView {
    /** How long somebody takes to come round, in ticks. */
    private static final int WAKING = 110;
    private static int since = 1000, out;

    private SurgeonView() {}

    @Nullable
    private static Surgeon holder(@Nullable Entity who) {
        return who != null && who.isAlive() && who.getVehicle() instanceof Surgeon s && (s.state() == State.DRAG || s.state() == State.OPERATE) ? s : null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            since = 1000;
            out = 0;
            return;
        }
        if (mc.isPaused()) return;
        since++;
        Surgeon s = holder(player);
        if (s == null) {
            if (out > Surgeon.OFF + 30 && player.isAlive()) since = 0; // it has gone away with it
            out = 0;
            return;
        }
        out = s.state() == State.OPERATE ? s.clientStateAge : 0;
        float yaw, pitch, rate;
        if (s.state() == State.DRAG) { // the floor, going away
            yaw = s.yBodyRot + 180;
            pitch = 24;
            rate = 0.14f;
        } else {
            int t = s.clientStateAge;
            boolean saw = t > Surgeon.BEGIN - 6 && t < Surgeon.OFF + 6;
            boolean shown = t >= Surgeon.OFF + 6;
            Vec3 at = saw ? s.toView(0.05, s.onFloor() ? 0.25 : 1.02, 0.50) : shown ? s.toView(s.rightArm() ? -0.2 : 0.2, s.onFloor() ? 0.75 : 1.55, 0.35) : s.headAt(), to = at.subtract(player.getEyePosition());
            yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            rate = t < 12 ? 0.35f : saw || shown ? 0.12f : 0.045f;
        }
        if (s.state() == State.OPERATE && s.clientStateAge > 40 && s.clientStateAge < Surgeon.BEGIN - 6 && Math.abs(Mth.wrapDegrees(yaw - player.getYRot())) < 80) return; // a head can still turn
        player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * rate);
        player.setXRot(Mth.lerp(rate, player.getXRot(), pitch));
    }

    /** Lying down, nothing is quite upright. */
    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || LastMoments.outside() || !ClientConfig.SHAKE.get()) return;
        float partial = (float) event.getPartialTick();
        Surgeon s = holder(player);
        if (s == null) {
            float up = 1 - LastMoments.ramp(since + partial, 20, WAKING);
            if (up > 0) event.setRoll(event.getRoll() + 16 * up * Mth.cos((since + partial) * 0.05f));
            return;
        }
        float t = s.clientStateAge + partial, age = s.tickCount + partial;
        if (s.state() == State.DRAG) {
            event.setRoll(event.getRoll() + 5 * Mth.sin(age * 0.29f));
            event.setPitch(event.getPitch() + 1.6f * Mth.sin(age * 0.58f));
            return;
        }
        float saw = t > Surgeon.BEGIN && t < Surgeon.OFF ? 1 : 0;
        event.setRoll(event.getRoll() + (s.rightArm() ? -14 : 14) * LastMoments.ramp(t, 0, Surgeon.LAY) + saw * 1.3f * Mth.sin(t * 2.4f));
        event.setPitch(event.getPitch() + saw * 0.9f * Mth.sin(t * 3.1f));
    }

    static void onHand(RenderHandEvent event) {
        if (holder(Minecraft.getInstance().player) != null || since < 45) event.setCanceled(true);
    }

    /** SurgeonRenderer draws them. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (holder(event.getEntity()) != null) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && holder(p) != null) event.setCanRender(TriState.FALSE);
    }

    /** Going under, and coming round. */
    static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || LastMoments.dying()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), dark, red = 0;
        Surgeon s = holder(mc.player);
        if (s != null && s.state() == State.OPERATE) {
            float t = s.clientStateAge + partial;
            dark = LastMoments.ramp(t, Surgeon.SHOW + 14, Surgeon.SHOW + 52);
            red = 0.35f * LastMoments.ramp(t, Surgeon.BEGIN, Surgeon.OFF) * (1 - dark) * (0.75f + 0.25f * Mth.sin(t * 0.7f));
            dark = Math.max(dark, 0.25f * LastMoments.ramp(t, Surgeon.OFF, Surgeon.SHOW + 6));
        } else if (since < WAKING) { // twice they nearly do
            float t = since + partial;
            dark = 1 - LastMoments.ramp(t, 16, 34) * 0.6f + 0.5f * LastMoments.ramp(t, 40, 52) - LastMoments.ramp(t, 58, WAKING) * 0.9f;
        } else return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (red > 0.01f) g.fill(0, 0, w, h, (int) (255 * red) << 24 | 0x5A0505);
        dark = Mth.clamp(dark, 0, 1);
        int lid = Math.round(h * 0.5f * dark * dark); // eyelids
        g.fill(0, 0, w, h, (int) (190 * dark) << 24);
        g.fillGradient(0, lid / 2, w, lid + h / 8, 0xFF000000, 0);
        g.fill(0, 0, w, lid / 2, 0xFF000000);
        g.fillGradient(0, h - lid - h / 8, w, h - lid / 2, 0, 0xFF000000);
        g.fill(0, h - lid / 2, w, h, 0xFF000000);
        if (dark > 0.98f) g.fill(0, 0, w, h, 0xFF000000);
    }
}
