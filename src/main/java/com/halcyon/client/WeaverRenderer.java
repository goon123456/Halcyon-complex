package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Tearing;
import com.halcyon.entity.Weaver;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Draws the Weaver, the thread it hangs from, what it spits, and the silk on whoever it has. */
public class WeaverRenderer extends ButcherRenderer<Weaver> {
    private static final RenderType THREAD = RenderType.entityCutoutNoCull(Halcyon.id("textures/entity/silk.png"));

    /** What it is to somebody with the filter for spiders on: on two legs. */
    static final String STAND_IN = "nocturnal";
    private final ButcherRenderer<Weaver> standIn;

    public WeaverRenderer(EntityRendererProvider.Context context) {
        super(context, "weaver", 0.7f);
        standIn = new ButcherRenderer<>(context, STAND_IN, 0.7f);
    }

    @Override
    public void render(Weaver w, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float over = Tearing.ramp(Mth.lerp(partial, w.clientOverOld, w.clientOver), 0, 1), turn = -Mth.rotLerp(partial, w.yBodyRotO, w.yBodyRot);
        Vec3 at = w.getPosition(partial);
        if (over > 0) { // it hangs by its back end, and turns over on the way up
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(turn));
            stack.translate(0, Weaver.HEIGHT / 2, 0);
            stack.mulPose(Axis.ZP.rotationDegrees(180 * over));
            stack.translate(0, -Weaver.HEIGHT / 2, 0);
            stack.mulPose(Axis.YP.rotationDegrees(-turn));
        }
        if (Filters.spiders()) standIn.render(w, yaw, partial, stack, buffers, light);
        else super.render(w, yaw, partial, stack, buffers, light);
        if (over > 0) stack.popPose();
        VertexConsumer out = null;
        if (!Filters.spiders() && (over > 0.02f || w.state() == Butcher.State.SLIP)) {
            Vec3 from = at.add(0, 0.8, 0);
            HitResult top = w.level().clip(new ClipContext(from, from.add(0, 9.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, w));
            if (top.getType() != HitResult.Type.MISS) {
                Vec3 back = new Vec3(0, 0, -0.75 * (1 - over)).yRot(turn * -Mth.DEG_TO_RAD * -1);
                out = buffers.getBuffer(THREAD);
                thread(stack, out, light, back.add(0, 1, 0), new Vec3(0, top.getLocation().y - at.y, 0), 0.014f, 0);
            }
        }
        Entity to = w.strand();
        if (to != null && !Filters.spiders()) {
            float gone = Mth.clamp((w.clientStrandAge + partial) / 4, 0, 1);
            Vec3 from = new Vec3(0, 1.9, 0.35).yRot(turn * Mth.DEG_TO_RAD), end = to.getPosition(partial).add(0, 0.7, 0).subtract(at);
            out = buffers.getBuffer(THREAD);
            Vec3 there = from.lerp(end, gone);
            for (int i = 0; i < 5; i++) {
                double a = i * Mth.TWO_PI / 5, wide = 0.28 * gone;
                thread(stack, out, light, from, there.add(Math.cos(a) * wide, Math.sin(a * 2) * wide, Math.sin(a) * wide), 0.022f, 0.10f * (1 - gone) + 0.03f);
            }
        }
        if (w.state() == Butcher.State.KILL && w.wrapped(partial) > 0 && w.getFirstPassenger() instanceof Player) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(turn));
            stack.translate(Tearing.HOLD.x, Tearing.HOLD.y - Tearing.LEGS, Tearing.HOLD.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - w.turned(w.clientStateAge - 1 + partial)));
            BoundRenderer.silk(stack.last(), buffers, light, w.wrapped(partial) * BoundRenderer.RINGS, true, 1.04f);
            stack.popPose();
        }
    }

    /** Two flat strips that stand on each other. */
    static void thread(PoseStack stack, VertexConsumer out, int light, Vec3 from, Vec3 to, float r, float sag) {
        PoseStack.Pose at = stack.last();
        int n = sag == 0 ? 1 : 8;
        light = LightTexture.pack(Math.max(4, LightTexture.block(light)), LightTexture.sky(light));
        for (int i = 0; i < n; i++) {
            Vec3 a = bent(from, to, i / (float) n, sag), b = bent(from, to, (i + 1f) / n, sag), way = b.subtract(a).normalize();
            Vec3 side = Math.abs(way.y) > 0.95 ? new Vec3(1, 0, 0) : way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way).normalize();
            for (Vec3 w : new Vec3[] {side.scale(r), up.scale(r)}) {
                corner(out, at, a.subtract(w), 0, light);
                corner(out, at, a.add(w), 0.05f, light);
                corner(out, at, b.add(w), 0.05f, light);
                corner(out, at, b.subtract(w), 0, light);
            }
        }
    }

    private static Vec3 bent(Vec3 a, Vec3 b, float t, float sag) {
        return a.lerp(b, t).add(0, -4 * sag * t * (1 - t) * a.distanceTo(b) * 0.4, 0);
    }

    private static void corner(VertexConsumer out, PoseStack.Pose at, Vec3 p, float u, int light) {
        out.addVertex(at, (float) p.x, (float) p.y, (float) p.z).setColor(1f, 1f, 1f, 1f).setUv(0.30f + u, 0.30f + u).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, 0, 1, 0);
    }

    @Override
    public boolean shouldRender(Weaver w, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return super.shouldRender(w, frustum, x, y, z) || w.strand() != null;
    }
}
