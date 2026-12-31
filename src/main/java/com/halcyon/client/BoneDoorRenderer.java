package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.BoneDoor;
import com.halcyon.deco.BoneDoorEntity;
import com.halcyon.deco.BoneSawItem;
import com.halcyon.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A doorway grown shut (deco/BoneDoor), made by art/creatures/bone_door.py, and the arm that saws at it. */
public final class BoneDoorRenderer implements BlockEntityRenderer<BoneDoorEntity> {
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("bone_door"), PACK = InkhoundRenderer.Types.pack("bone_door", Halcyon.id("textures/entity/bone_door.png"));
    private static final net.minecraft.resources.ResourceLocation TEXTURE = Halcyon.id("textures/entity/bone_door.png");
    private static final String[] GROUPS = {"flesh", "bar0", "bar1", "bar2"};
    private static HoundMesh mesh;
    private static HoundPose pose;

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) BoneDoorRenderer::reload));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerBlockEntityRenderer(ModBlocks.GROWN.get(), c -> new BoneDoorRenderer()));
        NeoForge.EVENT_BUS.addListener(BoneDoorRenderer::onHighlight);
        NeoForge.EVENT_BUS.addListener(BoneDoorRenderer::onTick);
        NeoForge.EVENT_BUS.addListener(BoneDoorRenderer::onHand);
    }

    private static void reload(ResourceManager resources) {
        try {
            mesh = HoundMesh.load(resources, Halcyon.id("creature/bone_door.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        pose = new HoundPose(mesh);
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/bone_door" + map), Halcyon.id("textures/entity/bone_door" + map + ".png"));
    }

    private static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockState(event.getTarget().getBlockPos()).is(ModBlocks.BONE_DOOR.get())) event.setCanceled(true);
    }

    // ---- the door
    private static void put(String bone, float x, float y, float z, float pitch, float yaw, float roll) {
        int i = mesh.bone.get(bone);
        pose.globalPosition[i].set(mesh.rest[i]).add(x, y, z);
        pose.globalRotation[i].rotationYXZ(yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    @Override
    public void render(BoneDoorEntity door, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        if (mesh == null || door.getLevel() == null || !HdTexture.ready(TEXTURE)) return;
        float t = door.getLevel().getGameTime() % 100000 + partial + (door.getBlockPos().asLong() & 63), torn = door.torn(partial), cry = door.cry(partial), alive = 1 - .7f * torn;
        for (int i = 0; i < mesh.boneCount; i++) {
            pose.globalRotation[i].identity();
            pose.globalPosition[i].set(mesh.rest[i]);
        }
        float[] cut = {door.cut(0, partial), door.cut(1, partial), door.cut(2, partial)}, part = new float[3], out = new float[3];
        for (int k = 0; k < 3; k++) {
            part[k] = .012f + .012f * Mth.sin(t * .055f + k * .8f) + .055f * cut[k] + cry * .012f * Mth.sin(t * 1.3f + k) + 1.20f * torn;
            out[k] = alive * (.030f * Mth.sin(t * .055f + k * .9f) + cry * (.035f + .016f * Mth.sin(t * 2.3f + k * 2)));
        }
        for (int m = 1; m >= -1; m -= 2) {
            String s = m > 0 ? "_l" : "_r";
            for (int k = 0; k < 3; k++) {
                put("r" + k + s, m * part[k], 0, out[k] + (k == 2 ? .10f : -.06f) * torn, 0, 0, 0);
                float gap = .030f * cut[k] + .045f * CureRenderer.ramp(cut[k], .97f, 1), shake = cry * .006f * Mth.sin(t * 2.9f + k * 2 + m);
                put("b" + k + s, m * (gap + 1.27f * torn), shake, out[k] * .6f - .10f * torn, 0, -m * (5 * cut[k]) * (1 - torn), -m * 3 * CureRenderer.ramp(cut[k], .97f, 1));
            }
            float jaw = 3 + 3 * Mth.sin(t * .055f + 1) * alive + 17 * cry, up = Mth.lerp(.35f, part[1], part[2]) * .60f, low = Mth.lerp(.5f, part[0], part[1]) * .56f;
            put("front" + s, m * up, 0, Mth.lerp(.35f, out[1], out[2]) * .6f, jaw * m, 0, 0);
            put("back" + s, m * low, 0, Mth.lerp(.5f, out[0], out[1]) * .56f, -jaw * m, 0, 0);
        }
        int hall = LevelRenderer.getLightColor(door.getLevel(), BoneDoor.step(door.getBlockPos(), door.facing(), 1, 1, -1));
        light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(hall)), Math.max(LightTexture.sky(light), LightTexture.sky(hall)));
        stack.pushPose();
        var middle = door.middle().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(door.getBlockPos()));
        stack.translate(middle.x, middle.y, middle.z);
        stack.mulPose(Axis.YP.rotationDegrees(-door.facing().toYRot()));
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        var to = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        for (int g = 0; g < GROUPS.length; g++) { // what has been sawn at is red with it
            float red = g == 0 ? 0 : .55f * Math.min(1, cut[g - 1] * 1.6f);
            mesh.draw(GROUPS[g], to, light, 0xFF000000 | (int) (255 * (1 - .28f * red)) << 16 | (int) (255 * (1 - red)) << 8 | (int) (255 * (1 - red)));
        }
        stack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(BoneDoorEntity door) {
        return AABB.ofSize(door.middle().add(0, 1.5, 0), 4, 3.4, 4);
    }

    @Override
    public int getViewDistance() {
        return 72;
    }

    // ---- the saw
    private static float stroke, strokeOld, held, heldOld;

    private static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        strokeOld = stroke;
        heldOld = held;
        if (player == null) return;
        boolean saws = BoneSawItem.saws(player);
        held = Mth.clamp(held + (saws ? .2f : -.2f), 0, 1);
        if (saws) stroke += .52f * BoneSawItem.hard(player);
    }

    /** Carried it is drawn like any other thing. Against the bone it stands across it, teeth away, and goes up and down with the arm behind it. */
    private static void onHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        float partial = event.getPartialTick(), k = Mth.lerp(partial, heldOld, held);
        if (player == null || event.isCanceled() || k <= 0) return;
        InteractionHand hand = player.isUsingItem() ? player.getUsedItemHand() : player.getMainHandItem().getItem() instanceof BoneSawItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (event.getHand() != hand || !(event.getItemStack().getItem() instanceof BoneSawItem)) return;
        event.setCanceled(true);
        k = k * k * (3 - 2 * k);
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        float at = Mth.sin(Mth.lerp(partial, strokeOld, stroke)), bite = Mth.cos(Mth.lerp(partial, strokeOld, stroke));
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        if (!right) poses.scale(-1, 1, 1);
        Quaternionf turn = new Quaternionf().rotationYXZ(22 * Mth.DEG_TO_RAD, (-20 + 3 * bite) * Mth.DEG_TO_RAD, 38 * Mth.DEG_TO_RAD);
        Vector3f axis = new Vector3f(0, 1, 0).rotate(turn), grip = new Vector3f(.30f, -.36f, -.74f).add(new Vector3f(axis).mul(.105f * at)).add(.35f * (1 - k), -.55f * (1 - k), .15f * (1 - k));
        poses.pushPose();
        poses.translate(grip.x, grip.y, grip.z);
        poses.mulPose(turn);
        poses.scale(.80f, .80f, .80f);
        poses.translate(0, .28f, .02f); // held by its handle
        Minecraft.getInstance().getItemRenderer().renderStatic(event.getItemStack(), ItemDisplayContext.NONE, event.getPackedLight(), OverlayTexture.NO_OVERLAY, poses, event.getMultiBufferSource(), player.level(), 0);
        poses.popPose();
        Vector3f elbow = new Vector3f(grip).add(.34f, -.46f, .52f), reach = new Vector3f(grip).sub(elbow).normalize();
        new CureRenderer.Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), !right).wiping(new Vector3f(grip).add(new Vector3f(reach).mul(.07f)), elbow, new Vector3f(-1, .3f, 0), .72f, 1.35f, null, 0);
        poses.popPose();
    }

    /** What others see of it. */
    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        if (!BoneSawItem.saws(who)) return;
        boolean right = (who.getMainArm() == HumanoidArm.RIGHT) == (who.getUsedItemHand() == InteractionHand.MAIN_HAND);
        ModelPart arm = right ? model.rightArm : model.leftArm, other = right ? model.leftArm : model.rightArm;
        float s = right ? 1 : -1, at = Mth.sin((who.tickCount + partial) * .52f);
        arm.xRot = -1.30f + .26f * at + model.head.xRot * .6f;
        arm.yRot = -.30f * s + model.head.yRot;
        arm.zRot = .10f * s;
        other.xRot = -1.15f + model.head.xRot * .5f;
        other.yRot = .42f * s + model.head.yRot;
        other.zRot = 0;
        model.body.yRot += .05f * at * s;
    }
}
