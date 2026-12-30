package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.Prop;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** What can be seen of a Lodger from outside of its locker: eyes in the slits, what it drools, and all of one side of it when it looks out. */
final class LodgerPeek {
    private static final RenderType EYE = RenderType.entityCutoutNoCull(Halcyon.id("textures/entity/lodger_slit_eye.png")), DROOL = RenderType.entityTranslucent(Halcyon.id("textures/entity/lodger_drool.png"));
    /** The slits at the top of the door, as art/blocks/props.py has them: the lowest, from one to the next, and how high each is. */
    private static final float SLIT = 1.62f, STEP = 0.045f, HIGH = 0.018f, FACE = 0.0285f;
    private static HoundPose pose;
    private static int hints;
    private static BlockPos hinted = BlockPos.ZERO;

    private LodgerPeek() {}

    private static void corner(VertexConsumer out, PoseStack.Pose at, float x, float y, float z, float u, float v, float alpha, int light, float nx, float ny, float nz) {
        out.addVertex(at, x, y, z).setColor(1, 1, 1, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, nx, ny, nz);
    }

    /** On the door, which has been turned as far as it is open. */
    static void door(StorageEntity s, float seen, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        PoseStack.Pose at = stack.last();
        float t = s.getLevel().getGameTime() % 24000 + partial + (s.getBlockPos().asLong() & 0xFF) * 7;
        VertexConsumer drool = buffers.getBuffer(DROOL);
        corner(drool, at, 0.76f, 1.63f, 0.029f, 0, 0, seen, light, 0, 0, -1);
        corner(drool, at, 0.24f, 1.63f, 0.029f, 0.5f, 0, seen, light, 0, 0, -1);
        corner(drool, at, 0.24f, 0.09f, 0.029f, 0.5f, 1, seen, light, 0, 0, -1);
        corner(drool, at, 0.76f, 0.09f, 0.029f, 0, 1, seen, light, 0, 0, -1);
        if (s.peeks() || s.open(partial) > 0.1f) return; // its face is somewhere else
        float gone = t % 260 / 260, there = gone < 0.72f ? 1 : 0; // it draws back now and then
        float blink = Math.min(1, Math.abs(t % 67 - 60) / 3), lid = seen * there * (t % 67 > 57 && t % 67 < 63 ? blink : 1) * Mth.clamp(Math.min(gone, 0.72f - gone) * 40, 0, 1);
        if (lid < 0.15f) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos p = s.getBlockPos();
        Direction f = s.getBlockState().getValue(Prop.FACING), side = f.getCounterClockWise(); // +x of the model
        double dx = eye.x - p.getX() - 0.5, dz = eye.z - p.getZ() - 0.5, far = Math.max(0.6, dx * f.getStepX() + dz * f.getStepZ());
        float look = (float) Mth.clamp((dx * side.getStepX() + dz * side.getStepZ()) / far, -1.2, 1.2) * 0.012f, sway = 0.010f * Mth.sin(t * 0.05f), half = 0.052f, tall = 0.040f;
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 9), LightTexture.sky(light));
        VertexConsumer out = buffers.getBuffer(EYE);
        for (int k = -1; k <= 1; k += 2) {
            float x = 0.5f + sway + k * 0.066f, y = 1.715f + 0.004f * Mth.sin(t * 0.079f) - k * 0.007f;
            for (int i = 0; i < 5; i++) { // only what the slits leave of it
                float low = Math.max(SLIT + STEP * i, y - tall * lid), high = Math.min(SLIT + STEP * i + HIGH, y + tall * lid);
                if (high <= low) continue;
                float u = 0.5f / half, v0 = 0.5f - (low - y) / tall * 0.5f, v1 = 0.5f - (high - y) / tall * 0.5f, a = 0.5f - half * u - look * u, b = 0.5f + half * u - look * u;
                corner(out, at, x + half, high, FACE, a, v1, 1, lit, 0, 0, -1);
                corner(out, at, x - half, high, FACE, b, v1, 1, lit, 0, 0, -1);
                corner(out, at, x - half, low, FACE, b, v0, 1, lit, 0, 0, -1);
                corner(out, at, x + half, low, FACE, a, v0, 1, lit, 0, 0, -1);
            }
        }
    }

    /** What does not move with the door. */
    static void rest(StorageEntity s, float seen, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Direction f = s.getBlockState().getValue(Prop.FACING);
        BlockPos front = s.getBlockPos().relative(f);
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-f.toYRot())); // out of the door is +Z now
        if (s.getLevel().getBlockState(front.below()).isFaceSturdy(s.getLevel(), front.below(), Direction.UP) && s.getLevel().getBlockState(front).getCollisionShape(s.getLevel(), front).isEmpty()) {
            PoseStack.Pose at = stack.last();
            VertexConsumer out = buffers.getBuffer(DROOL);
            float wide = 0.44f, z0 = 0.40f, z1 = 1.02f, y = 0.006f;
            corner(out, at, -wide, y, z0, 0.5f, 0, seen, light, 0, 1, 0);
            corner(out, at, -wide, y, z1, 0.5f, 1, seen, light, 0, 1, 0);
            corner(out, at, wide, y, z1, 1, 1, seen, light, 0, 1, 0);
            corner(out, at, wide, y, z0, 1, 0, seen, light, 0, 1, 0);
        }
        HoundMesh mesh = LodgerRenderer.shape;
        float out = s.open(partial) / StorageEntity.AJAR;
        if (mesh != null && out > 0.4f && out < 1.3f && (s.peeks() || out < 1.05f) && s.seen(partial) > 0) {
            if (pose == null || pose.rotation.length != mesh.boneCount) pose = new HoundPose(mesh);
            float t = s.getLevel().getGameTime() % 24000 + partial;
            pose.clip("peek", out, 1);
            pose.turn("head", 3 * Mth.sin(t * 0.11f), 6 * Mth.sin(t * 0.07f), 4 * Mth.sin(t * 0.05f));
            pose.turn("jaw", 6 * Math.abs(Mth.sin(t * 0.13f)), 0, 0);
            pose.turn("fing_l", 7 * Mth.sin(t * 0.31f) * Mth.sin(t * 0.04f), 0, 0);
            pose.solve();
            mesh.skin(pose, stack.last().pose(), stack.last().normal());
            VertexConsumer skin = LodgerRenderer.skin(buffers);
            mesh.draw("body", skin, light);
            mesh.draw("eyes", skin, LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light)));
        }
        stack.popPose();
    }

    /** The first few lockers somebody looks at say that they can be knocked on. */
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (hints >= 4 || mc.player == null || mc.level == null || mc.screen != null || mc.player.isSpectator() || mc.player.tickCount % 10 != 0) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || !(mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof Storage.Locker) || hit.getBlockPos().closerThan(hinted, 3)) return;
        hinted = hit.getBlockPos();
        hints++;
        mc.player.displayClientMessage(Component.translatable("halcyon.locker.knock", Component.keybind("key.sneak"), Component.keybind(com.tacz.guns.api.item.IGun.mainHandHoldGun(mc.player) ? "key.tacz.interact.desc" : "key.use")), true);
    }
}
