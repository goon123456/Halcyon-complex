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

    /** What each renderer of players draws besides the suit, kept here while a diver is drawn without it. */
    private static final java.util.Map<Object, java.util.List<RenderLayer<?, ?>>> COVERED = new java.util.IdentityHashMap<>();

    /**
     * SurgeonLook's face goes over the head the same way, and there the armor stays.
     * The suit is one piece over the whole body, so nothing else that is worn shows while it is on: no helmet, boots or leggings, and nothing
     * from the slots other mods add (masks, headsets, backpacks), all of which stuck out through the helmet and the set on the back. The
     * wearer's own head would stick out of the helmet at its corners as well, so it is drawn at no size.
     */
    static void onBefore(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        uncover(event.getRenderer());
        boolean suited = Diving.suited(event.getEntity());
        if (!suited && !SurgeonLook.masked(event.getEntity())) return;
        size(event.getRenderer().getModel(), 0.001f);
        java.util.List<RenderLayer<?, ?>> layers = ((com.halcyon.mixin.LayersAccessor) event.getRenderer()).halcyon$layers(), off = new java.util.ArrayList<>();
        for (RenderLayer<?, ?> layer : layers) if (suited ? covered(layer) : layer instanceof net.minecraft.client.renderer.entity.layers.CustomHeadLayer || others(layer)) off.add(layer);
        if (off.isEmpty()) return;
        COVERED.put(event.getRenderer(), new java.util.ArrayList<>(layers));
        layers.removeAll(off);
    }

    static void onAfter(net.neoforged.neoforge.client.event.RenderPlayerEvent.Post event) {
        size(event.getRenderer().getModel(), 1);
        uncover(event.getRenderer());
    }

    private static void uncover(PlayerRenderer renderer) {
        java.util.List<RenderLayer<?, ?>> all = COVERED.remove(renderer);
        if (all == null) return;
        java.util.List<RenderLayer<?, ?>> layers = ((com.halcyon.mixin.LayersAccessor) renderer).halcyon$layers();
        layers.clear();
        layers.addAll(all);
    }

    private static boolean covered(RenderLayer<?, ?> layer) {
        return layer instanceof net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer || layer instanceof net.minecraft.client.renderer.entity.layers.CustomHeadLayer
                || layer instanceof net.minecraft.client.renderer.entity.layers.CapeLayer || layer instanceof net.minecraft.client.renderer.entity.layers.ElytraLayer
                || others(layer);
    }

    /** Masks, headsets, backpacks. */
    private static boolean others(RenderLayer<?, ?> layer) {
        return layer.getClass().getName().startsWith("top.theillusivec4.curios.");
    }

    private static void size(PlayerModel<?> model, float s) {
        for (ModelPart part : new ModelPart[] {model.head, model.hat}) part.xScale = part.yScale = part.zScale = s;
    }

    private static ModelResourceLocation model(String part) {
        return ModelResourceLocation.standalone(Halcyon.id("block/" + part));
    }

    static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private static final net.minecraft.resources.ResourceLocation SUIT = Halcyon.id("textures/models/armor/diving_layer_1.png");
        private final net.minecraft.client.model.HumanoidModel<AbstractClientPlayer> suit;

        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
            suit = new net.minecraft.client.model.HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(DivingSuitLook.LAYER));
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (!Diving.suited(player) || player.isInvisible()) return;
            // the suit itself, which the armor layer would draw if it were not put away with everything else that is worn
            getParentModel().copyPropertiesTo(suit);
            suit.setAllVisible(true);
            suit.head.visible = suit.hat.visible = false;
            suit.renderToBuffer(stack, buffers.getBuffer(net.minecraft.client.renderer.RenderType.armorCutoutNoCull(SUIT)), light, OverlayTexture.NO_OVERLAY);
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
