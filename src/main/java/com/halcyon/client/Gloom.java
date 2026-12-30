package com.halcyon.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Darkness and fog. By day the world is nearly normal. At night, underground, or with a hound close, it closes in. */
public final class Gloom {
    private static float dread; // 0 by day in the open, 1 in the dark
    private static float shown;

    private Gloom() {}

    static void tick(LocalPlayer player, ClientLevel level) {
        float target = 0;
        if (level.dimension() == com.halcyon.lift.Lift.ANNEX) target = 1;
        else if (level.dimensionType().hasSkyLight()) {
            float night = 1 - Mth.clamp((level.getSkyDarken(1f) - 0.22f) / 0.5f, 0, 1);
            float cover = 1 - level.getBrightness(LightLayer.SKY, BlockPos.containing(player.getEyePosition())) / 15f;
            target = Math.max(night, Mth.clamp(cover * 1.25f - 0.25f, 0, 1));
        }
        dread += (target - dread) * 0.04f;
        shown = dread;
    }

    static void reset() {
        dread = 0;
    }

    public static float dread() {
        return shown;
    }

    /** One pixel of the light table. Bright light is untouched, dim light falls away to nothing. */
    public static int darken(int abgr) {
        float k = ClientConfig.SPEC.isLoaded() ? ClientConfig.DARKNESS.get().floatValue() : 0;
        LocalPlayer player = Minecraft.getInstance().player;
        if (k <= 0 || player == null || player.isSpectator() || player.hasEffect(MobEffects.NIGHT_VISION)) return abgr;
        float b = (abgr >> 16 & 255) / 255f, g = (abgr >> 8 & 255) / 255f, r = (abgr & 255) / 255f;
        float lum = Math.max(r, Math.max(g, b));
        float f = Mth.clamp((lum - 0.045f) / 0.50f, 0, 1);
        f = Mth.lerp(k, 1f, Math.max(0.05f, f * f * (3 - 2 * f)));
        return 0xFF000000 | (int) (b * f * 255) << 16 | (int) (g * f * 255) << 8 | (int) (r * f * 255);
    }

    static void onFog(ViewportEvent.RenderFog event) {
        Camera camera = event.getCamera();
        if (event.getType() != FogType.NONE || camera.getFluidInCamera() != FogType.NONE) return;
        if (camera.getEntity() instanceof LocalPlayer p && (p.isSpectator() || p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS))) return;
        float inside = Senses.inside((float) event.getPartialTick());
        if (inside > 0.02f) { // nothing to see but what else is in there with you
            event.setFarPlaneDistance(Mth.lerp(inside, Math.min(event.getFarPlaneDistance(), 24), 2.6f));
            event.setNearPlaneDistance(Mth.lerp(inside, 4, -0.4f));
            event.setCanceled(true);
            return;
        }
        float wrapped = Senses.wrapped((float) event.getPartialTick());
        if (wrapped > 0.02f) { // nothing past the wings
            event.setFarPlaneDistance(Mth.lerp(wrapped, Math.min(event.getFarPlaneDistance(), 24), 3.4f));
            event.setNearPlaneDistance(Mth.lerp(wrapped, 4, 0.2f));
            event.setCanceled(true);
            return;
        }
        float k = ClientConfig.FOG.get().floatValue() * Math.max(dread, 0.10f);
        float hunted = Senses.threat() * ClientConfig.FOG.get().floatValue();
        float far = Mth.lerp(k, event.getFarPlaneDistance(), Math.min(event.getFarPlaneDistance(), 46));
        far = Mth.lerp(hunted * dread, far, Math.min(far, 27));
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(event.getMode() == FogRenderer.FogMode.FOG_SKY ? 0 : Mth.lerp(k, event.getNearPlaneDistance(), 0.5f));
        event.setCanceled(true);
    }

    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float k = dread * ClientConfig.FOG.get().floatValue();
        event.setRed(Mth.lerp(k, event.getRed(), 0.013f));
        event.setGreen(Mth.lerp(k, event.getGreen(), 0.016f));
        event.setBlue(Mth.lerp(k, event.getBlue(), 0.020f));
        float inside = Senses.inside((float) event.getPartialTick());
        event.setRed(Mth.lerp(inside, event.getRed(), 0.022f));
        event.setGreen(Mth.lerp(inside, event.getGreen(), 0.105f));
        event.setBlue(Mth.lerp(inside, event.getBlue(), 0.145f));
        float wrapped = Senses.wrapped((float) event.getPartialTick());
        event.setRed(Mth.lerp(wrapped, event.getRed(), 0.115f));
        event.setGreen(Mth.lerp(wrapped, event.getGreen(), 0.092f));
        event.setBlue(Mth.lerp(wrapped, event.getBlue(), 0.088f));
    }
}
