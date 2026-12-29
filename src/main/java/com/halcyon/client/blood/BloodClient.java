package com.halcyon.client.blood;

import com.halcyon.Halcyon;
import com.halcyon.client.HdTexture;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Connects the blood to the game. */
@EventBusSubscriber(modid = Halcyon.MODID, value = Dist.CLIENT)
final class BloodClient {
    private static Object level;

    private BloodClient() {}

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level;
            BloodSim.clear();
        }
        if (mc.level != null && !mc.isPaused()) BloodSim.tick(mc.level);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BloodSim.clear();
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            Wounds.frame.clear();
            Wounds.inWorld = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            Wounds.inWorld = false;
            BloodRender.render(event);
        }
    }

    @EventBusSubscriber(modid = Halcyon.MODID, value = Dist.CLIENT)
    static final class Setup {
        @SubscribeEvent
        static void onConstruct(FMLConstructModEvent event) {
            ModLoadingContext.get().getActiveContainer().registerConfig(ModConfig.Type.CLIENT, BloodConfig.SPEC, "halcyon-blood.toml");
        }

        @SubscribeEvent
        static void onShaders(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), Halcyon.id("blood"), DefaultVertexFormat.NEW_ENTITY), s -> BloodRender.shader = s);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @SubscribeEvent
        static void onLayers(EntityRenderersEvent.AddLayers event) {
            HdTexture.register(BloodRender.MAPS, Halcyon.id("textures/blood/blood.png"));
            for (var type : event.getEntityTypes()) if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> r) add(r);
            for (var skin : event.getSkins()) if (event.getSkin(skin) instanceof LivingEntityRenderer<?, ?> r) add(r);
        }

        private static <T extends LivingEntity, M extends EntityModel<T>> void add(LivingEntityRenderer<T, M> renderer) {
            renderer.addLayer(new Layer<>(renderer));
        }
    }

    private static final class Layer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        Layer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, T body, float swing, float amount, float partial, float age, float yaw, float pitch) {
            Wounds.render(body, partial, light, 4, out -> getParentModel().renderToBuffer(stack, out, light, OverlayTexture.NO_OVERLAY));
        }
    }
}
