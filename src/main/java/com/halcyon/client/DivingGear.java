package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.dive.Diving;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** What a diver has on over the suit, as real shapes: the helmet about the head, and on the trunk the cylinder with its plate, hoses, harness and lead. */
final class DivingGear {
    private static final String[] PARTS = {"dive_helmet", "dive_helmet_lamp", "air_tank"};

    private DivingGear() {}

    static void onModels(ModelEvent.RegisterAdditional event) {
        for (String part : PARTS) event.register(model(part));
    }

    static void onLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model kind : event.getSkins()) if (event.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
    }

    /** The wearer's own head would stick out of the helmet at its corners, so it is drawn at no size while the suit is on. */
    static void onBefore(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (Diving.suited(event.getEntity())) size(event.getRenderer().getModel(), 0.001f);
    }

    static void onAfter(net.neoforged.neoforge.client.event.RenderPlayerEvent.Post event) {
        size(event.getRenderer().getModel(), 1);
    }

    private static void size(PlayerModel<?> model, float s) {
        for (ModelPart part : new ModelPart[] {model.head, model.hat}) part.xScale = part.yScale = part.zScale = s;
    }

    private static ModelResourceLocation model(String part) {
        return ModelResourceLocation.standalone(Halcyon.id("block/" + part));
    }

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (!Diving.suited(player) || player.isInvisible()) return;
            // the models are in blocks with y up and look north; a limb of the player is in blocks too, with y down, and its joint at nothing
            on(getParentModel().head, stack, 0.25f, () -> {
                draw("dive_helmet", stack, buffers, light);
                draw("dive_helmet_lamp", stack, buffers, player.isEyeInFluid(FluidTags.WATER) ? LightTexture.FULL_BRIGHT : light);
            });
            on(getParentModel().body, stack, 0.75f, () -> draw("air_tank", stack, buffers, light));
        }

        /** below: how far under its joint the limb's box ends, which is the models' ground. */
        private static void on(ModelPart limb, PoseStack stack, float below, Runnable what) {
            stack.pushPose();
            float was = limb.xScale;
            limb.xScale = limb.yScale = limb.zScale = 1;
            limb.translateAndRotate(stack);
            limb.xScale = limb.yScale = limb.zScale = was;
            stack.mulPose(Axis.ZP.rotationDegrees(180));
            stack.translate(-0.5f, -below, -0.5f);
            if (below < 0.5f) stack.translate(0, 0.25f, 0); // the helmet is built about a head from 0 to a half, and the head's joint is its neck
            what.run();
            stack.popPose();
        }

        private static void draw(String part, PoseStack stack, MultiBufferSource buffers, int light) {
            Minecraft mc = Minecraft.getInstance();
            mc.getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null, mc.getModelManager().getModel(model(part)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        }
    }
}
