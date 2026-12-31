package com.halcyon.client;

import com.halcyon.Halcyon;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.server.packs.resources.ResourceManager;

/** The camera the whole thing is seen through. The look itself is only there in the Annex. What is done to someone (blood, venom, the infection) shows anywhere. */
public final class Film {
    private static PostChain chain;
    private static int width, height;
    private static boolean broken;

    private Film() {}

    public static void reload(ResourceManager resources) {
        if (chain != null) chain.close();
        chain = null;
        broken = false;
    }

    public static void process(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (broken || mc.player == null || !ClientConfig.SPEC.isLoaded()) return;
        float strength = ClientConfig.FILM.get().floatValue() * Gloom.dread();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float infection = Senses.infectionShown(partial), gore = Senses.goreShown(partial);
        if (strength <= 0 && infection < 0.01f && gore < 0.01f && Senses.ringing(partial) < 0.01f && Senses.venom(partial) < 0.01f && Senses.scent(partial) < 0.01f && LastMoments.faint(partial) < 0.01f && CureRenderer.rush(partial) < 0.01f) return;
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, Halcyon.id("shaders/post/film.json"));
                width = 0;
            }
            if (width != main.width || height != main.height) {
                width = main.width;
                height = main.height;
                chain.resize(width, height);
            }
        } catch (Exception e) {
            Halcyon.LOGGER.error("The film look could not be loaded, so it is off", e);
            broken = true;
            return;
        }
        chain.setUniform("Strength", strength);
        chain.setUniform("Dread", Gloom.dread());
        chain.setUniform("Threat", Senses.threat());
        chain.setUniform("Infection", infection);
        chain.setUniform("Gore", gore);
        chain.setUniform("Ringing", Senses.ringing(partial));
        chain.setUniform("Venom", Senses.venom(partial));
        chain.setUniform("Scent", Senses.scent(partial));
        chain.setUniform("Faint", LastMoments.faint(partial));
        chain.setUniform("Rush", CureRenderer.rush(partial));
        chain.setUniform("Clock", (mc.player.tickCount % 24000 + partial) / 20f);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(delta.getGameTimeDeltaTicks());
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
    }
}
