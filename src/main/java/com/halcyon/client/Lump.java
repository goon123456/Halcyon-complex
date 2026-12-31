package com.halcyon.client;

import com.halcyon.hunt.Burrow;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;

/** The rat under the skin: a swelling the size of it that goes about the body in the wearer's own colours. On one's own arm it goes up and down past the wrist. */
final class Lump {
    private static final int AROUND = 14, ALONG = 9;

    private Lump() {}

    static void onLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model kind : event.getSkins()) if (event.getSkin(kind) instanceof PlayerRenderer renderer) {
            renderer.addLayer(new Layer(renderer));
            renderer.addLayer(new Belly(renderer));
        }
    }

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (!Burrow.has(player) || player.isInvisible()) return;
            float t = time(player, partial), s = swell(player, partial);
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture()));
            // over the chest and round to the back, where it cannot be reached
            draw(getParentModel().body, stack, out, light, player.getSkin().texture(), 3.4f * Mth.sin(t * 0.051f), 5.5f + 4 * Mth.sin(t * 0.037f + 1), Mth.sin(t * 0.019f) > -0.5f ? -1.8f : 1.8f, 2.6f * s, 3.0f * s, 2.4f * s, 16, 16, 24, 1.2f * Mth.sin(t * 0.09f));
        }
    }

    /** The Weaver's eggs. There are five of them, and they do not lie still. */
    private static final class Belly extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Belly(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (!com.halcyon.hunt.Clutch.has(player) || player.isInvisible()) return;
            float g = com.halcyon.hunt.Clutch.grown(player, partial), t = time(player, partial), s = 0.62f + 0.38f * g;
            ResourceLocation skin = player.getSkin().texture();
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(skin));
            draw(getParentModel().body, stack, out, light, skin, 0, 8.2f, -1.1f, 3.7f * s, 3.4f * s, 3.1f * s, 16, 16, 24, 0);
            for (int i = 0; i < 5; i++) {
                float a = i * 1.257f, push = 0.25f + 0.55f * Math.max(0, Mth.sin(t * (0.11f + 0.03f * i) + i * 2)) * (0.5f + g);
                draw(getParentModel().body, stack, out, light, skin, 1.75f * s * Mth.sin(a), 8.2f - 1.7f * s * Mth.cos(a), -2.1f * s - push, 1.25f, 1.35f, 1.5f, 16, 16, 24, 0);
            }
        }
    }

    static void onArm(RenderArmEvent event) {
        Player player = event.getPlayer();
        if (!Burrow.has(player) || !(player instanceof AbstractClientPlayer who)) return;
        float partial = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), t = time(player, partial), s = swell(player, partial);
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        if (!right) return; // there is only the one
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-5 / 16f, 2 / 16f, 0);
        VertexConsumer out = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(who.getSkin().texture()));
        boolean slim = who.getSkin().model() == PlayerSkin.Model.SLIM;
        ball(stack, out, event.getPackedLight(), slim ? -0.5f : -1, 6.2f + 2.0f * Mth.sin(t * 0.07f), 0, (slim ? 2.25f : 2.75f) * s, 2.7f * s, 2.75f * s, 40, 16, 16, 0);
        stack.popPose();
    }

    private static float time(Player player, float partial) {
        return player.tickCount + partial;
    }

    /** It breathes, and at the end it pushes. */
    private static float swell(Player player, float partial) {
        float left = Burrow.left(player) - partial, t = time(player, partial);
        return Mth.clamp((Burrow.LENGTH - left) / 12f, 0, 1) * (1 + 0.05f * Mth.sin(t * 0.8f) + 0.03f * Mth.sin(t * 2.1f)) * (1 + 0.45f * Mth.clamp(1 - left / 50f, 0, 1) * (0.75f + 0.25f * Mth.sin(t * 1.7f)));
    }

    private static void draw(ModelPart part, PoseStack stack, VertexConsumer out, int light, ResourceLocation skin, float x, float y, float z, float rx, float ry, float rz, int u, int v, int wide, float tilt) {
        stack.pushPose();
        part.translateAndRotate(stack);
        ball(stack, out, light, x, y, z, rx, ry, rz, u, v, wide, tilt);
        stack.popPose();
    }

    /** All lengths in sixteenths, as the player's model has them. u, v and wide are the strip of the skin that goes round that limb. */
    private static void ball(PoseStack stack, VertexConsumer out, int light, float x, float y, float z, float rx, float ry, float rz, int u, int v, int wide, float tilt) {
        PoseStack.Pose pose = stack.last();
        for (int i = 0; i < ALONG; i++) for (int j = 0; j < AROUND; j++) for (int k = 0; k < 4; k++) {
            float a = Mth.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / ALONG, b = Mth.TWO_PI * (j + (k >= 2 ? 1 : 0)) / AROUND;
            float ny = -Mth.cos(a), nx = Mth.sin(a) * Mth.sin(b), nz = -Mth.sin(a) * Mth.cos(b);
            float px = x + nx * rx + ny * tilt, py = y + ny * ry, pz = z + nz * rz;
            // the colour of the skin that it has lifted
            float su, half = wide / 2f;
            if (wide == 16) su = 6 + 16 * (b / Mth.TWO_PI);
            else su = z < 0 ? Mth.clamp(4 + (4 - px), 4.1f, 11.9f) : Mth.clamp(half + 4 + (4 + px), 16.1f, 23.9f);
            su = u + (su % wide);
            float sv = v + 4 + Mth.clamp(py + (wide == 16 ? 2 : 0), 0.1f, 11.9f);
            float sore = Mth.sin(a) * (wide == 16 ? 1 : Mth.abs(nz)); // red where it is stretched, and as it was round the edge
            out.addVertex(pose, px / 16, py / 16, pz / 16).setColor(1 - 0.10f * sore, 1 - 0.50f * sore, 1 - 0.52f * sore, 1).setUv(su / 64, sv / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, nx / rx * 2, ny / ry * 2, nz / rz * 2);
        }
    }
}
