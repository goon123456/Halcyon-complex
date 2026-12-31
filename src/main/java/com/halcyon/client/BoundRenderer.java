package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import com.halcyon.entity.Cocoon;
import com.halcyon.entity.Surgery;
import com.halcyon.hunt.Clutch;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** Whoever is wrapped up on the floor, or on a table with the front of them open. */
public class BoundRenderer extends EntityRenderer<Bound> {
    static final int RINGS = 8;
    private static final ResourceLocation SILK = Halcyon.id("textures/entity/silk.png"), EGGS = Halcyon.id("textures/entity/clutch.png");
    private static final RenderType SPUN = InkhoundRenderer.Types.flesh("silk"), SPUN_PACK = InkhoundRenderer.Types.pack("silk", SILK), WET = InkhoundRenderer.Types.flesh("clutch"), WET_PACK = InkhoundRenderer.Types.pack("clutch", EGGS);
    private static HoundMesh silk, clutch;
    private static HoundPose spun;
    private HoundPose body;

    public BoundRenderer(EntityRendererProvider.Context context) {
        super(context);
        try {
            silk = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/silk.hmdl"));
            clutch = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/clutch.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        spun = new HoundPose(silk);
        spun.solve();
        for (String name : new String[] {"silk", "clutch"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    private static boolean pack() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
    }

    /** The wrapping, over somebody who stands with their feet at the origin and looks along +Z. rings: how many of them are on, from the feet up. */
    static void silk(PoseStack.Pose at, MultiBufferSource buffers, int light, float rings, boolean face, float wide) {
        if (silk == null) return;
        PoseStack stack = new PoseStack();
        stack.last().pose().set(at.pose());
        stack.last().normal().set(at.normal());
        stack.scale(wide, 1, wide);
        silk.skin(spun, stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(pack() ? SPUN_PACK : SPUN);
        for (int i = 0; i < Math.min(rings, face ? RINGS : RINGS - 2); i++) silk.draw("w" + i, out, light);
    }

    @Override
    public void render(Bound b, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (!(b.occupant() instanceof AbstractClientPlayer p) || !p.isAlive() || EndingRenderer.bones == null) return;
        light = LightTexture.pack(Math.max(LightTexture.block(light), 3), LightTexture.sky(light));
        boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        stack.pushPose();
        if (!b.lying()) {
            stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot)));
            if (b instanceof Cocoon c) silk(stack.last(), buffers, light, 0.6f + 3.4f * c.silk(partial), false, 1.05f);
            stack.popPose();
            return;
        }
        stack.mulPose(Axis.YP.rotationDegrees(-b.getYRot()));
        float t = b.tickCount + partial, grown = Clutch.grown(p, partial), k = Clutch.has(p) && !(b instanceof Surgery) ? 0.30f + 0.25f * grown : 0; // flat on a table, so that there is only them to cut into
        Surgery s = b instanceof Surgery x ? x : null;
        float hurt = s == null ? 0.25f : s.cutOpen() ? 1 : 0.35f, still = s == null ? 1 : s.cutOpen() ? 0.35f + 0.65f * s.vitals() : 0.6f;
        pose(t, hurt * still, s != null);
        Operating hand = SurgeryView.at(s);
        float open = s == null ? 0 : s.open(partial);
        boolean behind = s != null && s.behind();
        stack.pushPose();
        if (behind) { // on their face
            stack.translate(0, 0.135f, 0);
            stack.mulPose(Axis.ZP.rotationDegrees(180));
            stack.translate(0, -0.135f, 0);
            if (hand != null && hand.alone) own = false; // it is a mirror that they look into
        }
        EndingRenderer.patient(p.getSkin(), body, (x, y, z) -> behind ? Chest.gone(open, -x, y, -z) : Chest.gone(open, x, y, z), stack.last(), buffers, light, own, (rest, v) -> LastMoments.Scene.bulge(body, rest, v, k, 0, t));
        Chest chest = s == null ? null : new Chest(body, stack.last(), buffers, light, t, behind);
        stack.popPose();
        if (s != null) {
            chest.draw(s, hand, partial, clutch, pack() ? WET_PACK : WET);
            Chest.monitor(s, stack, buffers, light, t, hand == null ? 1 : hand.side, p == Minecraft.getInstance().player);
            SurgeryView.seen(s, chest.chest());
        }
        if (b instanceof Cocoon c) {
            stack.translate(0, 0.135, 0);
            stack.mulPose(Axis.XP.rotationDegrees(-90));
            stack.translate(0, -LastMoments.WAIST, 0);
            float on = c.silk(partial);
            silk(stack.last(), buffers, light, own ? Math.min(6, 1 + 7 * on) : 1 + 7 * on, !own, 1);
        }
        stack.popPose();
    }

    /** On their back. */
    private void pose(float t, float pain, boolean table) {
        if (body == null) body = new HoundPose(EndingRenderer.bones);
        for (Quaternionf q : body.rotation) q.identity();
        float breath = Mth.sin(t * (0.12f + 0.16f * pain)), twist = pain * Mth.sin(t * 0.43f);
        body.root.set(0, 0.135f, 0);
        body.turn("hips", -88, 0, 1.5f * twist);
        body.turn("chest", -2 - 1.5f * breath - 6 * pain * Math.max(0, Mth.sin(t * 0.21f)), 0, 2 * twist);
        body.turn("head", 6 + 8 * pain * Mth.sin(t * 0.17f), 16 * pain * Mth.sin(t * 0.27f), 0);
        for (int s = 1; s >= -1; s -= 2) {
            String l = s > 0 ? "_l" : "_r";
            body.turn("leg" + l, -5 * pain * Math.max(0, Mth.sin(t * 0.33f + s)), 0, (table ? 4 : 0) * s);
            body.turn("shin" + l, 10 * pain * Math.max(0, Mth.sin(t * 0.33f + s)), 0, 0);
            body.turn("arm" + l, table ? 5 * twist : 0, 0, (table ? 9 : -2) * s);
            body.turn("fore" + l, table ? -14 * pain : 0, 0, 0);
        }
        body.solve();
    }

    @Override
    protected boolean shouldShowName(Bound b) {
        return false;
    }

    @Override
    public boolean shouldRender(Bound b, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return b.occupant() != null;
    }

    @Override
    public ResourceLocation getTextureLocation(Bound b) {
        return SILK;
    }
}
