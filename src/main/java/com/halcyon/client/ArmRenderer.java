package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.limb.ArmJar;
import com.halcyon.limb.Arms;
import com.halcyon.limb.Body;
import com.halcyon.limb.Limb;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** An arm that is not on anybody, in a hand or in its jar, in its owner's own skin. And whoever it is not on. */
public final class ArmRenderer extends BlockEntityWithoutLevelRenderer {
    private static final String[] JAR = {"arm_jar", "arm_jar_fluid", "arm_jar_glass"};
    /** How much of the arm is still there. */
    private static final float LEFT = 0.24f;

    private static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private ArmRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new ArmRenderer();
            return renderer;
        }
    };

    private ArmRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> {
            for (String part : JAR) e.register(model(part));
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(com.halcyon.registry.ModEntities.ARM_JAR.get(), Jar::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(com.halcyon.registry.ModEntities.SURGEON.get(), SurgeonRenderer::new));
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(EXTENSIONS, com.halcyon.registry.ModItems.ARM.get(), com.halcyon.registry.ModItems.LEG.get()));
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model kind : e.getSkins()) if (e.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Stump(renderer));
        });
    }

    private static ModelResourceLocation model(String part) {
        return ModelResourceLocation.standalone(Halcyon.id("block/" + part));
    }

    static PlayerSkin skin(UUID who) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(who);
    }

    /** Its shoulder is at the origin, and the hand below. */
    private static void arm(Arms.Owner owner, PoseStack stack, MultiBufferSource buffers, int light) {
        UUID id = owner == null ? net.minecraft.Util.NIL_UUID : owner.id();
        EndingRenderer.wear(skin(id), owner == null ? "arm_l" : Limb.of(owner).part, new Vector3f(), new Quaternionf(), 1, stack.last(), buffers, light);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        if (EndingRenderer.bones == null) return;
        poses.pushPose();
        poses.translate(0.5f, 0.5f + 0.28f, 0.5f);
        arm(Arms.Owner.of(stack), poses, buffers, light);
        poses.popPose();
    }

    // ------------------------------------------------------------------ whoever has lost one

    private static ModelPart part(HumanoidModel<?> model, Limb l) {
        return switch (l) {
            case ARM_L -> model.leftArm;
            case ARM_R -> model.rightArm;
            case LEG_L -> model.leftLeg;
            case LEG_R -> model.rightLeg;
        };
    }

    private static ModelPart over(PlayerModel<?> model, Limb l) {
        return switch (l) {
            case ARM_L -> model.leftSleeve;
            case ARM_R -> model.rightSleeve;
            case LEG_L -> model.leftPants;
            case LEG_R -> model.rightPants;
        };
    }

    /**
     * After the game has put a model in place: what is missing from it is hardly there, and what is somebody else's is left out, for Stump to draw.
     * The same model is used for everybody, so it is put back too. What is visible the game sets again by itself.
     */
    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        Body body = Body.of(who);
        for (Limb l : Limb.values()) {
            ModelPart part = part(model, l);
            if (body.gone(l)) {
                part.yScale = LEFT;
                part.xRot *= 0.35f;
                if (!l.leg()) {
                    part.yRot = 0;
                    part.zRot = l.right() ? 0.12f : -0.12f;
                }
            } else if (part.yScale == LEFT) part.yScale = 1;
            if (body.other(l) != null && model instanceof PlayerModel<?> player) {
                part.visible = false;
                over(player, l).visible = false;
            }
        }
    }

    /** Somebody else's arm or leg, or both of those in the wrong place, in the skin of whoever it was cut off. */
    private static void sewn(PlayerModel<?> model, Limb where, Arms.Owner whose, PoseStack stack, MultiBufferSource buffers, int light) {
        Limb what = Limb.of(whose);
        ModelPart place = part(model, where);
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(skin(whose.id()).texture()));
        for (ModelPart p : new ModelPart[] {part(model, what), over(model, what)}) {
            PartPose was = p.storePose();
            float x = p.xScale, y = p.yScale, z = p.zScale;
            boolean seen = p.visible;
            p.copyFrom(place);
            p.visible = true;
            p.yScale = 1;
            if (where.leg() != what.leg()) { // an arm hangs from a little below its top, and to the side of it
                p.y += where.leg() ? 2 : -2;
                p.x += (what.leg() ? 1 : -1) * (where.right() ? -1 : 1);
            }
            p.render(stack, out, light, OverlayTexture.NO_OVERLAY);
            p.loadPose(was);
            p.xScale = x;
            p.yScale = y;
            p.zScale = z;
            p.visible = seen;
        }
    }

    /** Their own arm, as they see it, if it is not their own. False if it is. */
    public static boolean hand(PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, boolean right, PoseStack stack, MultiBufferSource buffers, int light) {
        Limb l = Limb.arm(right);
        Arms.Owner other = Body.of(player).other(l);
        if (other == null) return false;
        model.attackTime = 0;
        model.crouching = false;
        model.swimAmount = 0;
        model.setupAnim(player, 0, 0, 0, 0, 0);
        part(model, l).xRot = 0;
        sewn(model, l, other, stack, buffers, light);
        return true;
    }

    /** The same for somebody who lies there, and is drawn by our own means: what is left out of them, and then what is there instead. */
    static void lying(LivingEntity who, HoundPose pose, Runnable draw, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        Body body = Body.of(who);
        for (Limb l : Limb.values()) if (body.gone(l) || body.other(l) != null) EndingRenderer.without.add(l.part);
        draw.run();
        EndingRenderer.without.clear();
        for (Limb l : Limb.values()) {
            Arms.Owner other = body.other(l);
            if (!body.gone(l) && other == null) continue;
            int bone = EndingRenderer.bones.bone.get(l.part);
            Vector3f joint = new Vector3f(pose.globalPosition[bone]);
            Quaternionf turn = new Quaternionf(pose.globalRotation[bone]);
            if (other != null) EndingRenderer.wear(skin(other.id()), Limb.of(other).part, joint, turn, 1, at, buffers, light);
            EndingRenderer.scrap(joint, turn, l.leg() ? 0.30f : 0.26f, at, buffers, light);
        }
    }

    /** The end of what is left, and what has been sewn on to it. */
    private static final class Stump extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Stump(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            Body body = Body.of(player);
            if (body.slots().isEmpty() || player.isInvisible() || player.isSpectator()) return;
            for (Limb l : Limb.values()) {
                Arms.Owner other = body.other(l);
                boolean gone = body.gone(l);
                if (other == null && !gone) continue;
                if (other != null) sewn(getParentModel(), l, other, stack, buffers, light);
                stack.pushPose();
                part(getParentModel(), l).translateAndRotate(stack);
                if (gone) stack.scale(1, 1 / LEFT, 1);
                float middle = l.leg() ? 0 : (player.getSkin().model() == PlayerSkin.Model.SLIM ? 0.5f : 1) / 16, low = (l.leg() ? 12 : 10) / 16f * LEFT - 0.01f;
                stack.translate(l.right() ? -middle : middle, gone ? low : l.leg() ? 0.02f : -0.06f, 0);
                stack.scale(1, -1, -1); // models are upside down
                EndingRenderer.scrap(new Vector3f(), new Quaternionf(), gone ? 0.28f : 0.25f, stack.last(), buffers, light);
                stack.popPose();
            }
        }
    }

    // ------------------------------------------------------------------ the jar

    private static final class Jar extends EntityRenderer<ArmJar> {
        Jar(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.25f;
        }

        @Override
        public void render(ArmJar jar, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float age = jar.tickCount + partial, knock = jar.clientKnock + partial, hit = knock < 14 ? Mth.sin(knock * 1.35f) * (float) Math.exp(-knock * 0.22f) : 0;
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(180 - jar.getYRot()));
            stack.mulPose(Axis.ZP.rotationDegrees(1.6f * hit));
            stack.pushPose();
            if (EndingRenderer.bones != null) { // it stands on what it was cut off by, and the hand feels along the glass
                stack.translate(0.015f * Mth.sin(age * 0.07f), 0.17f + 0.02f * Mth.sin(age * 0.05f), 0.02f * Mth.cos(age * 0.06f) - 0.05f * hit);
                stack.mulPose(Axis.ZP.rotationDegrees(180 + 3 * Mth.sin(age * 0.06f)));
                stack.mulPose(Axis.XP.rotationDegrees(3 * Mth.cos(age * 0.045f) + 6 * hit));
                stack.mulPose(Axis.YP.rotationDegrees(20 * Mth.sin(age * 0.02f)));
                arm(jar.owner(), stack, buffers, light);
            }
            stack.popPose();
            stack.translate(-0.5f, 0, -0.5f);
            Minecraft mc = Minecraft.getInstance();
            for (String part : JAR) {
                RenderType type = part.equals("arm_jar") ? RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS) : Sheets.translucentCullBlockSheet();
                mc.getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(type), Blocks.GLASS.defaultBlockState(), mc.getModelManager().getModel(model(part)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            }
            stack.popPose();
            super.render(jar, yaw, partial, stack, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(ArmJar jar) {
            return InventoryMenu.BLOCK_ATLAS;
        }
    }
}
