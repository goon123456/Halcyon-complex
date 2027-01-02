package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.dive.Diving;
import com.halcyon.item.SurgeonOutfit;
import com.halcyon.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The mad surgeon's outfit, worn and carried. Scrubs, gloves and boots are armor textures on boxes closer to the body than the game's own. The face
 * with its lenses, the apron and the part of it over the legs are meshes from art/creatures/outfit.py, each made about the joint of its limb.
 */
final class SurgeonLook implements IClientItemExtensions {
    private static final ModelLayerLocation TOP = new ModelLayerLocation(Halcyon.id("surgeon"), "top"), LEGS = new ModelLayerLocation(Halcyon.id("surgeon"), "legs"), FEET = new ModelLayerLocation(Halcyon.id("surgeon"), "feet");
    private static final ResourceLocation OUTER = Halcyon.id("textures/models/armor/surgeon_layer_1.png"), INNER = Halcyon.id("textures/models/armor/surgeon_layer_2.png");
    private static final Map<String, Mesh> MESHES = new HashMap<>();
    private static final SurgeonLook LOOK = new SurgeonLook();
    private final Map<ModelLayerLocation, HumanoidModel<LivingEntity>> models = new HashMap<>();
    private BlockEntityWithoutLevelRenderer carried;

    private static final class Mesh {
        final HoundMesh mesh;
        final HoundPose pose;
        final RenderType wet, pack;

        Mesh(ResourceManager resources, String name) {
            String id = "surgeon_" + name;
            try {
                mesh = HoundMesh.load(resources, Halcyon.id("creature/" + id + ".hmdl"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            pose = new HoundPose(mesh);
            ResourceLocation texture = Halcyon.id("textures/entity/" + id + ".png");
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + id + map), Halcyon.id("textures/entity/" + id + map + ".png"));
            wet = InkhoundRenderer.Types.flesh(id);
            pack = InkhoundRenderer.Types.pack(id, texture);
        }

        /** left and right: how far forward each half of it is pushed, in degrees. */
        void draw(PoseStack stack, MultiBufferSource buffers, int light, float left, float right) {
            pose.clip("idle", 0, 1);
            if (left != 0) pose.turn("l", left, 0, 0);
            if (right != 0) pose.turn("r", right, 0, 0);
            pose.solve();
            Matrix4f at = new Matrix4f(stack.last().pose());
            mesh.skin(pose, at, new Matrix3f().set(at).normal());
            mesh.draw("body", buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : wet), light);
        }
    }

    private SurgeonLook() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) resources -> {
            for (String name : new String[] {"mask", "apron", "skirt"}) MESHES.put(name, new Mesh(resources, name));
            LOOK.models.clear();
        }));
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(TOP, () -> box(0.38f));
            e.registerLayerDefinition(LEGS, () -> box(0.30f));
            e.registerLayerDefinition(FEET, () -> box(0.46f));
        });
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(LOOK, ModItems.SURGEON_MASK.get(), ModItems.SURGEON_APRON.get(), ModItems.SURGEON_SCRUBS.get(), ModItems.SURGEON_BOOTS.get()));
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model kind : e.getSkins()) if (e.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
        });
    }

    private static LayerDefinition box(float out) {
        return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(out), 0), 64, 32);
    }

    /** The face has no room for a head under it, so that is not drawn, and neither is whatever another mod hangs about the head. */
    static boolean masked(LivingEntity who) {
        return SurgeonOutfit.has(who, EquipmentSlot.HEAD) && !Diving.suited(who);
    }

    private HumanoidModel<LivingEntity> model(EquipmentSlot slot) {
        return models.computeIfAbsent(slot == EquipmentSlot.LEGS ? LEGS : slot == EquipmentSlot.FEET ? FEET : TOP, l -> new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(l)));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Model getGenericArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        if (original.getClass() != HumanoidArmorModel.class) return original; // it wants one sleeve, see DivingSuitLook
        HumanoidModel<LivingEntity> own = model(slot);
        ((HumanoidModel<LivingEntity>) original).copyPropertiesTo(own);
        own.head.visible = own.hat.visible = false;
        own.body.visible = original.body.visible;
        own.rightArm.visible = original.rightArm.visible;
        own.leftArm.visible = original.leftArm.visible;
        own.rightLeg.visible = original.rightLeg.visible;
        own.leftLeg.visible = original.leftLeg.visible;
        return own;
    }

    static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (player.isInvisible() || player.isSpectator() || Diving.suited(player) || MESHES.isEmpty()) return;
            PlayerModel<AbstractClientPlayer> body = getParentModel();
            if (masked(player)) {
                at(body.head, stack, 0);
                MESHES.get("mask").draw(stack, buffers, light, 0, 0);
                stack.popPose();
            }
            if (!SurgeonOutfit.has(player, EquipmentSlot.CHEST)) return;
            at(body.body, stack, 0);
            MESHES.get("apron").draw(stack, buffers, light, 0, 0);
            stack.popPose();
            // from where the legs begin: of somebody who sneaks, that is not where the trunk ends. Armor takes the limbs far apart, and then only the trunk will do
            boolean apart = Math.abs(body.leftLeg.x) > 32;
            if (apart) at(body.body, stack, 0.75f);
            else {
                stack.pushPose();
                stack.translate(0, (body.leftLeg.y + body.rightLeg.y) / 32, (body.leftLeg.z + body.rightLeg.z) / 32);
                stack.scale(1, -1, -1);
            }
            MESHES.get("skirt").draw(stack, buffers, light, apart ? 0 : pushed(body.leftLeg), apart ? 0 : pushed(body.rightLeg));
            stack.popPose();
        }

        /** A leg takes its half of the apron with it forwards. Backwards it goes alone. */
        private static float pushed(ModelPart leg) {
            return Math.min(0, leg.xRot) * (180 / (float) Math.PI);
        }

        /** To the joint of a limb, or below it, and the right way up. Whoever calls this takes it off the stack again. */
        private static void at(ModelPart limb, PoseStack stack, float below) {
            stack.pushPose();
            float x = limb.xScale, y = limb.yScale, z = limb.zScale;
            if (x < 0.01f) limb.xScale = limb.yScale = limb.zScale = 1; // DivingGear has put the head away
            limb.translateAndRotate(stack);
            limb.xScale = x;
            limb.yScale = y;
            limb.zScale = z;
            stack.translate(0, below, 0);
            stack.scale(1, -1, -1); // models are upside down
        }
    }

    // ------------------------------------------------------------------ carried

    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (carried == null) carried = new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()) {
            @Override
            public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
                if (!(stack.getItem() instanceof ArmorItem item) || MESHES.isEmpty()) return;
                poses.pushPose();
                poses.translate(0.5f, 0.5f, 0.5f);
                switch (item.getType()) {
                    case HELMET -> {
                        poses.scale(1.35f, 1.35f, 1.35f);
                        poses.translate(0, -0.23f, 0);
                        MESHES.get("mask").draw(poses, buffers, light, 0, 0);
                    }
                    case CHESTPLATE -> {
                        poses.scale(0.72f, 0.72f, 0.72f);
                        poses.translate(0, 0.66f, 0);
                        MESHES.get("apron").draw(poses, buffers, light, 0, 0);
                        poses.translate(0, -0.75f, 0);
                        MESHES.get("skirt").draw(poses, buffers, light, 0, 0);
                    }
                    default -> {
                        boolean feet = item.getType() == ArmorItem.Type.BOOTS;
                        HumanoidModel<LivingEntity> m = model(item.getEquipmentSlot());
                        float size = feet ? 1.45f : 0.85f;
                        poses.scale(size, -size, -size);
                        poses.translate(0, feet ? -1.28f : -0.97f, 0);
                        for (ModelPart leg : new ModelPart[] {m.leftLeg, m.rightLeg}) {
                            leg.resetPose();
                            leg.visible = true;
                            if (feet) leg.x *= 1.35f;
                            leg.render(poses, buffers.getBuffer(RenderType.armorCutoutNoCull(feet ? OUTER : INNER)), light, OverlayTexture.NO_OVERLAY);
                        }
                        m.body.resetPose();
                        m.body.visible = true;
                        if (!feet) m.body.render(poses, buffers.getBuffer(RenderType.armorCutoutNoCull(INNER)), light, OverlayTexture.NO_OVERLAY);
                    }
                }
                poses.popPose();
            }
        };
        return carried;
    }
}
