package com.halcyon.client;

import com.halcyon.deco.Big;
import com.halcyon.deco.DripStand;
import com.halcyon.entity.Bound;
import com.halcyon.infection.Drip;
import com.halcyon.infection.Numb;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The line from a bag to an arm, and how the room goes round for whoever feels nothing. */
final class Drips {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int RINGS = 26;
    private static final Tube TUBE = new Tube(RINGS, 6);
    private static float numb, numbOld;

    static {
        TUBE.quads = true;
    }

    private Drips() {}

    static void onTick(ClientTickEvent.Post event) {
        LocalPlayer me = Minecraft.getInstance().player;
        numbOld = numb;
        numb = me == null ? 0 : Mth.approach(numb, Numb.of(me), 0.01f);
    }

    /** They do not stand quite still any more, but the pills alone do not do that. */
    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick(), k = Mth.clamp((Mth.lerp(partial, numbOld, numb) - 0.5f) * 2, 0, 1);
        LocalPlayer me = Minecraft.getInstance().player;
        if (k <= 0 || me == null || !ClientConfig.SHAKE.get() || LastMoments.outside()) return;
        float t = me.tickCount + partial;
        event.setRoll(event.getRoll() + k * 1.3f * Mth.sin(t * 0.031f));
        event.setPitch(event.getPitch() + k * 0.5f * Mth.sin(t * 0.043f + 1));
    }

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(WHITE);
        boolean any = false;
        for (AbstractClientPlayer p : mc.level.players()) {
            BlockPos at = Drip.of(p);
            if (at == null || !p.isAlive() || p.isInvisible() || p.distanceToSqr(mc.player) > 48 * 48) continue;
            BlockState state = mc.level.getBlockState(at);
            if (!(state.getBlock() instanceof DripStand)) continue;
            line(event, mc, p, at, state, partial, buffers.getBuffer(type));
            any = true;
        }
        if (any) buffers.endBatch(type);
    }

    private static void line(RenderLevelStageEvent event, Minecraft mc, Player p, BlockPos at, BlockState state, float partial, com.mojang.blaze3d.vertex.VertexConsumer out) {
        Vec3 eye = event.getCamera().getPosition(), from = Vec3.atBottomCenterOf(at).add(new Vec3(0.16, 1.49, 0).yRot((180 - state.getValue(Big.FACING).toYRot()) * Mth.DEG_TO_RAD)), to = arm(mc, p, from, event, partial);
        double far = from.distanceTo(to), slack = Math.max(0.10, 0.55 - 0.13 * far);
        // it hangs down out of the bag, goes along in a bow, and comes to the arm from above
        Vec3 a = from.subtract(0, 0.45, 0), b = new Vec3(Mth.lerp(0.72, from.x, to.x), to.y + 0.12 - slack * 0.4, Mth.lerp(0.72, from.z, to.z));
        for (int i = 0; i < RINGS; i++) {
            float s = i / (RINGS - 1f), q = 1 - s;
            Vec3 v = from.scale(q * q * q).add(a.scale(3 * q * q * s)).add(b.scale(3 * q * s * s)).add(to.scale(s * s * s));
            TUBE.light[i] = LevelRenderer.getLightColor(mc.level, BlockPos.containing(v.x, v.y + 0.1, v.z));
            TUBE.line[i].set((float) (v.x - eye.x), (float) (v.y - eye.y), (float) (v.z - eye.z));
            TUBE.thick[i] = i > RINGS - 3 ? 0.005f : 0.0085f;
        }
        boolean full = state.getValue(DripStand.BAG) > 0;
        TUBE.draw(RINGS, 1, 0, full ? 0xFFC8A060 : 0xFFA4A8A0, new PoseStack().last(), out);
    }

    /** The inside of the elbow on the side of the stand. */
    private static Vec3 arm(Minecraft mc, Player p, Vec3 from, RenderLevelStageEvent event, float partial) {
        if (Bound.of(p) instanceof Bound b && b.lying()) {
            double left = from.subtract(b.position()).yRot(b.getYRot() * Mth.DEG_TO_RAD).x;
            return b.out(left < 0 ? -0.37 : 0.37, 0.25, -0.36);
        }
        Vec3 feet = p.getPosition(partial);
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) yaw = p.getViewYRot(partial);
        double left = from.subtract(feet).yRot(yaw * Mth.DEG_TO_RAD).x;
        return feet.add(new Vec3(left < 0 ? -0.34 : 0.34, 0.95 * p.getBbHeight() / 1.8, 0.10).yRot(-yaw * Mth.DEG_TO_RAD));
    }
}
