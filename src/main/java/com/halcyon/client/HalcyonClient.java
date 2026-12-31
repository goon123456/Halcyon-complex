package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModParticles;
import com.halcyon.item.FlareItem;
import com.halcyon.item.FlashlightItem;
import com.halcyon.item.RadioItem;
import com.halcyon.network.FlashlightPayload;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only setup. Never loaded on a dedicated server. */
@Mod(value = Halcyon.MODID, dist = Dist.CLIENT)
public class HalcyonClient {
    /** Works with a gun in the hands, when the flashlight itself is only carried. Not B, C, G, H, O, T, V or Z: TaCZ and Fracture Point have those. */
    static final KeyMapping FLASHLIGHT = new KeyMapping("key.halcyon.flashlight", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.halcyon");
    /** Held to talk on the radio. The key left of 1, which nothing else uses and which can be held while walking. */
    static final KeyMapping RADIO = new KeyMapping("key.halcyon.radio", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, "key.categories.halcyon");

    public HalcyonClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.INKHOUND.get(), InkhoundRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.SEEPER.get(), SeeperRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.MOTH.get(), MothRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.ECHO.get(), EchoRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.VIPER.get(), ViperRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.ROSEMAW.get(), RosemawRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.NOCTURNAL.get(), c -> new ButcherRenderer<>(c, "nocturnal", 0.6f)));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.REEF.get(), c -> new ButcherRenderer<>(c, "reef", 0.9f)));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.ANACONDA.get(), c -> new SerpentRenderer<>(c, "anaconda")));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.GULLET.get(), c -> new SerpentRenderer<>(c, "gullet")));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.HOLLOW.get(), HollowRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.LODGER.get(), LodgerRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.GLUTTON.get(), GluttonRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.GUISE.get(), GuiseRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.LIKENESS.get(), LikenessRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.REMAINS.get(), RemainsRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.ENDING.get(), EndingRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.VENT_RAT.get(), RatRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.OUTGROWTH.get(), OutgrowthRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.FROST.get(), FrostRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.FLARE.get(), Flares.Renderer::new));
        modBus.addListener(Flares::onModels);
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(Flares.EXTENSIONS, ModItems.FLARE.get()));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(ModItems.FLARE.get(), Halcyon.id("lit"), (stack, level, by, seed) -> FlareItem.lit(stack) ? 1 : 0)));
        NeoForge.EVENT_BUS.addListener(Flares::onTick);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.FATHOM.get(), FathomRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.CLINGER.get(), ClingerRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> e.registerLayerDefinition(DivingSuitLook.LAYER, DivingSuitLook::layer));
        modBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent e) -> e.registerItem(new DivingSuitLook(), com.halcyon.registry.ModItems.DIVING_SUIT.get()));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.CALLUS.get(), c -> new ButcherRenderer<>(c, "callus", 1f)));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.CAST.get(), CastRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(ModEntities.PAUNCH.get(), PaunchRenderer::new);
            e.registerEntityRenderer(ModEntities.CUD.get(), CudRenderer::new);
            e.registerEntityRenderer(ModEntities.LITTER.get(), LitterRenderer::new);
            e.registerEntityRenderer(ModEntities.DOG.get(), LitterRenderer.OnTheirOwn::new);
            e.registerEntityRenderer(ModEntities.MOLT.get(), MoltRenderer::new);
            e.registerEntityRenderer(ModEntities.HUSK.get(), MoltRenderer.Skins::new);
            e.registerEntityRenderer(ModEntities.WARD.get(), WardRenderer::new);
            e.registerEntityRenderer(ModEntities.PATIENT.get(), WardRenderer.OnTheirOwn::new);
            e.registerEntityRenderer(ModEntities.HURLED.get(), WardRenderer.Thrown::new);
            e.registerEntityRenderer(ModEntities.LONG_MAN.get(), LongManRenderer::new);
            e.registerEntityRenderer(ModEntities.PASSING.get(), LongManRenderer.PassingBy::new);
            e.registerEntityRenderer(ModEntities.GOB.get(), GobRenderer::new);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.WEAVER.get(), WeaverRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.WEAVERLING.get(), WeaverlingRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.COCOON.get(), BoundRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.SURGERY.get(), BoundRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.FALLEN.get(), BoundRenderer::new));
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) SurgeryView::reload));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.BROOD_MOTHER.get(), BroodMotherRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.CRAWLER.get(), CrawlerRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.BROOD_HOST.get(), HostRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.QUARTERMASTER.get(), QuartermasterRenderer::new));
        modBus.addListener(Lump::onLayers);
        modBus.addListener(DivingGear::onLayers);
        modBus.addListener(DivingGear::onModels);
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(ModItems.BANG_STICK.get(), Halcyon.id("loaded"), (stack, level, by, seed) -> com.halcyon.dive.BangStickItem.loaded(stack) ? 1 : 0)));
        ArmRenderer.register(modBus);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.SEVERED.get(), PartingView.Off::new));
        NeoForge.EVENT_BUS.addListener(BoardingView::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BoardingView::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BoardingView::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BoardingView::onHand);
        NeoForge.EVENT_BUS.addListener(BoardingView::onStage);
        NeoForge.EVENT_BUS.addListener(PartingView::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PartingView::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PartingView::onUse);
        NeoForge.EVENT_BUS.addListener(PartingView::onShoot);
        NeoForge.EVENT_BUS.addListener(PartingView::onScreen);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PartingView::onHand);
        NeoForge.EVENT_BUS.addListener(PartingView::onName);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PartingView::onPlayer);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PartingView::afterPlayer);
        NeoForge.EVENT_BUS.addListener(PartingView::onStage);
        NeoForge.EVENT_BUS.addListener(PartingView::onGui);
        GraftRenderer.register(modBus);
        TrialView.register(modBus);
        DecoRenderers.register(modBus);
        modBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(ModParticles.MOTE.get(), sprites -> new DustParticle.Provider(sprites, false));
            e.registerSpriteSet(ModParticles.HAZE.get(), sprites -> new DustParticle.Provider(sprites, true));
            e.registerSpriteSet(ModParticles.FLAKE.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> new DustParticle(level, x, y, z, dx, dy, dz, sprites, false).cold());
            e.registerSpriteSet(ModParticles.BREATH.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> new DustParticle(level, x, y, z, dx, dy, dz, sprites, true).cold());
            e.registerSpriteSet(ModParticles.FLARE_SPARK.get(), sprites -> new FlareParticle.Provider(sprites, false));
            e.registerSpriteSet(ModParticles.FLARE_SMOKE.get(), sprites -> new FlareParticle.Provider(sprites, true));
            e.registerSpriteSet(ModParticles.EMBER.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> new DustParticle(level, x, y, z, dx, dy, dz, sprites, false).hot());
            e.registerSpriteSet(ModParticles.STEAM.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> new DustParticle(level, x, y, z, dx, dy, dz, sprites, true).steam());
            e.registerSpriteSet(ModParticles.PETAL.get(), PetalParticle.Provider::new);
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) Film::reload));
        BoneDoorRenderer.register(modBus);
        AirdropRenderer.register(modBus);
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) CureRenderer::reload));
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) Gobbets::reload));
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(CureRenderer.EXTENSIONS, ModItems.CURE.get(), ModItems.ADRENALINE.get()));
        modBus.addListener(HalcyonClient::onShaders);
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.CROSSHAIR, Halcyon.id("prompt"), PromptHud::draw));
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.CROSSHAIR, Halcyon.id("annex_end"), Daylight::race));
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(Halcyon.id("annex_pressed"), Pressed::layer));
        NeoForge.EVENT_BUS.addListener(DivingGear::onBefore);
        NeoForge.EVENT_BUS.addListener(DivingGear::onAfter);
        Donors.register(modBus);
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(ModItems.BLOOD_BAG.get(), Halcyon.id("blood"), (stack, level, by, seed) -> com.halcyon.donor.BloodBag.type(stack) / 8f)));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Donors::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Donors::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Donors::onHand);
        NeoForge.EVENT_BUS.addListener(Donors::onHighlight);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Donors::onPlayer); // last, so that nobody can call the drawing off between the two
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Donors::afterPlayer);
        Machines.register(modBus);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Machines::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Machines::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Machines::onFrame);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Machines::onScroll);
        NeoForge.EVENT_BUS.addListener(Machines::onHighlight);
        NeoForge.EVENT_BUS.addListener(Pressed::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Pressed::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pressed::onUse);
        NeoForge.EVENT_BUS.addListener(Pressed::onCamera);
        NeoForge.EVENT_BUS.addListener(Pressed::onFov);
        NeoForge.EVENT_BUS.addListener(Pressed::onScreen);
        NeoForge.EVENT_BUS.addListener(Daylight::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Daylight::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Daylight::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Daylight::onHand);
        NeoForge.EVENT_BUS.addListener(Daylight::onCamera);
        NeoForge.EVENT_BUS.addListener(Daylight::onGui);
        NeoForge.EVENT_BUS.addListener(Daylight::onScreen);
        NeoForge.EVENT_BUS.addListener(PromptHud::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PromptHud::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PromptHud::onUse);
        NeoForge.EVENT_BUS.addListener(PromptHud::onShoot);
        NeoForge.EVENT_BUS.addListener(PromptHud::onMelee);
        NeoForge.EVENT_BUS.addListener(PromptHud::onScreen);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PromptHud::onCamera);
        NeoForge.EVENT_BUS.addListener(Panting::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, PromptHud::onKey);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, PromptHud::onMouse);
        NeoForge.EVENT_BUS.addListener(Senses::onTick);
        NeoForge.EVENT_BUS.addListener(Senses::onInput);
        NeoForge.EVENT_BUS.addListener(Senses::onCamera);
        NeoForge.EVENT_BUS.addListener(SeeperRenderer::onStage);
        NeoForge.EVENT_BUS.addListener(RosemawRenderer::onStage);
        NeoForge.EVENT_BUS.addListener(Torn::onTick);
        NeoForge.EVENT_BUS.addListener(Torn::onGui);
        NeoForge.EVENT_BUS.addListener(Torn::onHand);
        NeoForge.EVENT_BUS.addListener(Torn::onScreen);
        NeoForge.EVENT_BUS.addListener(Torn::onPlayer);
        NeoForge.EVENT_BUS.addListener(LastMoments::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Jammed::onName);
        NeoForge.EVENT_BUS.addListener(Jammed::onScreen);
        NeoForge.EVENT_BUS.addListener(LastMoments::onGui);
        NeoForge.EVENT_BUS.addListener(LastMoments::onHand);
        NeoForge.EVENT_BUS.addListener(LastMoments::onScreen);
        NeoForge.EVENT_BUS.addListener(LastMoments::onPlayer);
        NeoForge.EVENT_BUS.addListener(Gut::onStage);
        NeoForge.EVENT_BUS.addListener(Gut::onTick);
        NeoForge.EVENT_BUS.addListener(Gut::onHand);
        NeoForge.EVENT_BUS.addListener(Gut::onGui);
        NeoForge.EVENT_BUS.addListener(Gut::onLayer);
        // TaCZ's "[O] to interact": nothing tells people what to press
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) -> {
            if (e.getName().getNamespace().equals("tacz") && e.getName().getPath().equals("tac_interact_key_overlay")) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(Gut::onPlayer);
        NeoForge.EVENT_BUS.addListener(Gut::onName);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Goop::onHand);
        NeoForge.EVENT_BUS.addListener(GunWeight::onTick);
        NeoForge.EVENT_BUS.addListener(GunWeight::onShoot);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, GunWeight::onFov);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, GunWeight::beforeCrosshair);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, GunWeight::afterCrosshair);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Stall::onHand);
        NeoForge.EVENT_BUS.addListener(Goop::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Stall::onButton);
        NeoForge.EVENT_BUS.addListener(Stall::onTick);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.HIDEOUT.get(), HideView.Arms::new));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, HideView::onMouse);
        NeoForge.EVENT_BUS.addListener(HideView::onKey);
        NeoForge.EVENT_BUS.addListener(HideView::onShoot);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, HideView::onInput);
        NeoForge.EVENT_BUS.addListener(HideView::onTick);
        NeoForge.EVENT_BUS.addListener(HideView::onFrame);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, HideView::onHand);
        NeoForge.EVENT_BUS.addListener(HideView::onPlayer);
        NeoForge.EVENT_BUS.addListener(HideView::onName);
        NeoForge.EVENT_BUS.addListener(HideView::onLayer);
        NeoForge.EVENT_BUS.addListener(HideView::onGui);
        NeoForge.EVENT_BUS.addListener(HollowView::onTick);
        NeoForge.EVENT_BUS.addListener(HollowView::onCamera);
        NeoForge.EVENT_BUS.addListener(HollowView::onHand);
        NeoForge.EVENT_BUS.addListener(HollowView::onPlayer);
        NeoForge.EVENT_BUS.addListener(HollowView::onName);
        NeoForge.EVENT_BUS.addListener(HollowView::onGui);
        NeoForge.EVENT_BUS.addListener(LodgerView::onTick);
        NeoForge.EVENT_BUS.addListener(LodgerView::onCamera);
        NeoForge.EVENT_BUS.addListener(LodgerView::onHand);
        NeoForge.EVENT_BUS.addListener(LodgerView::onPlayer);
        NeoForge.EVENT_BUS.addListener(LodgerView::onName);
        NeoForge.EVENT_BUS.addListener(LodgerView::onGui);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onTick);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onHand);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, SurgeryView::onMouse);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onInput);
        NeoForge.EVENT_BUS.addListener(Holding::onInput);
        NeoForge.EVENT_BUS.addListener(Holding::onFrame);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, Holding::onHand);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onFov);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onLayer);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onPlayer);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onName);
        NeoForge.EVENT_BUS.addListener(SurgeryView::onGui);
        NeoForge.EVENT_BUS.addListener(SurgeonView::onTick);
        NeoForge.EVENT_BUS.addListener(SurgeonView::onCamera);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SurgeonView::onHand);
        NeoForge.EVENT_BUS.addListener(SurgeonView::onPlayer);
        NeoForge.EVENT_BUS.addListener(SurgeonView::onName);
        NeoForge.EVENT_BUS.addListener(SurgeonView::onGui);
        NeoForge.EVENT_BUS.addListener(CureRenderer::onTick);
        NeoForge.EVENT_BUS.addListener(CureRenderer::onHand);
        NeoForge.EVENT_BUS.addListener(CureRenderer::onCamera);
        NeoForge.EVENT_BUS.addListener(CureRenderer::onPlayer);
        NeoForge.EVENT_BUS.addListener(CureRenderer::afterPlayer);
        NeoForge.EVENT_BUS.addListener(Sickness::onInput);
        NeoForge.EVENT_BUS.addListener(Sickness::onUse);
        NeoForge.EVENT_BUS.addListener(Sickness::onCamera);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Sickness::onHand);
        NeoForge.EVENT_BUS.addListener(Sickness::onTick);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.SCAR.get(), FleshRenderer.Closed::new));
        NeoForge.EVENT_BUS.addListener(FleshRenderer::onTick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, FleshRenderer::onStage); // after Lights has said which there are
        NeoForge.EVENT_BUS.addListener(Gobbets::onTick);
        NeoForge.EVENT_BUS.addListener(Gobbets::onStage);
        NeoForge.EVENT_BUS.addListener(Gloom::onFog);
        NeoForge.EVENT_BUS.addListener(Gloom::onFogColor);
        NeoForge.EVENT_BUS.addListener(Lump::onArm);
        NeoForge.EVENT_BUS.addListener(Vents::onInput);
        NeoForge.EVENT_BUS.addListener(Vents::onMove);
        NeoForge.EVENT_BUS.addListener(Vents::onTick);
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(FLASHLIGHT));
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(RADIO));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(ModItems.RADIO.get(), Halcyon.id("channel"), (stack, level, by, seed) -> RadioItem.on(stack) ? RadioItem.channel(stack) / 10f : 0)));
        NeoForge.EVENT_BUS.addListener(RadioKey::onTick);
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(ModItems.FLASHLIGHT.get(), Halcyon.id("lit"), (stack, level, by, seed) -> FlashlightItem.lit(stack) ? 1 : 0)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            while (FLASHLIGHT.consumeClick()) PacketDistributor.sendToServer(new FlashlightPayload());
        });
        modBus.addListener(LiftRide::onScreens);
        modBus.addListener(LiftRide::onEffects);
        NeoForge.EVENT_BUS.addListener(LiftRide::onTick);
        NeoForge.EVENT_BUS.addListener(LiftRide::onLeave);
        NeoForge.EVENT_BUS.addListener(LiftRide::onCamera);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LiftRide::beforeGui);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LiftRide::afterGui);
        NeoForge.EVENT_BUS.addListener(Lights::onTick);
        NeoForge.EVENT_BUS.addListener(Lights::onStage);
        NeoForge.EVENT_BUS.addListener(Lights::onFire);
        NeoForge.EVENT_BUS.addListener(Lights::onSound);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Lights::onHand);
        modBus.addListener(ShrunkTextures::onPacks);
        NeoForge.EVENT_BUS.addListener(HdTexture::onJoin);
        NeoForge.EVENT_BUS.addListener(HdTexture::onTick);
        String shots = System.getProperty("halcyon.shots");
        if (shots != null) DevShots.start(shots);
    }

    private static void onShaders(RegisterShadersEvent event) {
        Lights.init();
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("flesh"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> InkhoundRenderer.fleshShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("living"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> FleshRenderer.shader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("gel"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> SeeperRenderer.gelShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("velvet"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> MothRenderer.velvetShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("rose"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> RosemawRenderer.roseShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("hide"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> EndingRenderer.hideShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("melt"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> EndingRenderer.meltShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("ice"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> FrostRenderer.iceShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("membrane"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> Membrane.shader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("acid"), DefaultVertexFormat.NEW_ENTITY),
                    shader -> Gut.acidShader = shader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
