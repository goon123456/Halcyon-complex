package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import com.halcyon.entity.Cocoon;
import com.halcyon.entity.Fallen;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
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
        Fallen fallen = b instanceof Fallen x ? x : null;
        Player holder = fallen == null ? null : fallen.holder();
        boolean slung = fallen != null && fallen.lifted();
        if (slung) { // wherever whoever has them is drawn
            Vec3 to = holder.getPosition(partial).subtract(b.getPosition(partial));
            stack.translate(to.x, to.y, to.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, holder.yBodyRotO, holder.yBodyRot)));
            if (holder == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) stack.translate(-0.04f, -0.16f, 0.05f); // so that they can see past them
        } else stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, b.yRotO, b.getYRot())));
        float t = b.tickCount + partial, grown = Clutch.grown(p, partial), k = Clutch.has(p) && !(b instanceof Surgery) ? 0.30f + 0.25f * grown : 0; // flat on a table, so that there is only them to cut into
        Surgery s = b instanceof Surgery x ? x : null;
        float hurt = fallen != null && fallen.asleep() ? fallen.strapped() ? 0.8f : 0.04f : s == null ? 0.25f : s.cutOpen() ? 1 : 0.35f, still = s == null ? 1 : s.cutOpen() ? 0.35f + 0.65f * s.vitals() : 0.6f;
        boolean dragged = fallen != null && fallen.dragged();
        if (slung) slung(t, holder.walkAnimation.position(partial), holder.walkAnimation.speed(partial));
        else pose(t, hurt * still, s != null && s.kind() != Surgery.Kind.FLOOR || fallen != null && fallen.strapped(), holder != null);
        Operating hand = SurgeryView.at(s);
        if (dragged && holder == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) Holding.arms((net.minecraft.client.player.LocalPlayer) holder, b, body, partial, stack, buffers, light);
        float open = s == null ? 0 : s.open(partial);
        boolean behind = s != null && s.behind();
        stack.pushPose();
        if (behind) { // on their face
            stack.translate(0, 0.135f, 0);
            stack.mulPose(Axis.ZP.rotationDegrees(180));
            stack.translate(0, -0.135f, 0);
            if (hand != null && hand.alone) own = false; // it is a mirror that they look into
        }
        int lit = light;
        boolean hidden = own;
        ArmRenderer.lying(p, body, () -> EndingRenderer.patient(p.getSkin(), Armor.of(p), body, (x, y, z) -> behind ? Chest.gone(open, -x, y, -z) : Chest.gone(open, x, y, z), stack.last(), buffers, lit, hidden, (rest, v) -> LastMoments.Scene.bulge(body, rest, v, k, 0, t)), stack.last(), buffers, light);
        Chest chest = s == null ? null : new Chest(body, stack.last(), buffers, light, t, behind);
        if (fallen != null && fallen.strapped()) SurgeonRenderer.straps(stack.last(), buffers, light, t);
        if (fallen != null && !fallen.asleep()) new Chest(body, stack.last(), buffers, light, t, false).gashes(0);
        stack.popPose();
        if (s != null) {
            chest.draw(s, hand, partial, clutch, pack() ? WET_PACK : WET);
            if (s.kind() != Surgery.Kind.FLOOR) Chest.monitor(s, stack, buffers, light, t, hand == null ? 1 : hand.side, p == Minecraft.getInstance().player);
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
    private void pose(float t, float pain, boolean table, boolean dragged) {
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
        if (dragged) { // the back of them against whoever pulls, and only their heels on the floor
            float jolt = Mth.sin(t * 0.55f), loll = Mth.sin(t * 0.19f);
            body.root.set(0, 0.35f + 0.012f * jolt, 0);
            body.turn("hips", 42 + 1.5f * jolt, 0, 2.5f * loll);
            body.turn("chest", 5, 0, 0);
            body.turn("head", 20 + 5 * jolt, 9 * loll, 11 * loll);
            for (int s = 1; s >= -1; s -= 2) {
                String l = s > 0 ? "_l" : "_r";
                body.turn("leg" + l, -35 - 2 * jolt, 0, (5 + 2 * jolt) * s);
                body.turn("shin" + l, 3, 0, 0);
                body.turn("arm" + l, 24 + 5 * jolt * s, 0, 24 * s);
                body.turn("fore" + l, -14, 0, 0);
            }
        }
        body.solve();
    }

    /** Folded over the left shoulder of somebody who walks: their belly on it, their head and arms down the back. */
    private void slung(float t, float walked, float fast) {
        if (body == null) body = new HoundPose(EndingRenderer.bones);
        for (Quaternionf q : body.rotation) q.identity();
        float step = Math.min(1, fast) * Mth.cos(walked * 0.6662f), bob = Math.min(1, fast) * Math.abs(Mth.sin(walked * 0.6662f));
        body.root.set(SLUNG[0], SLUNG[1] - 0.03f * bob, SLUNG[2]);
        body.turn("hips", SLUNG[3], 0, 2 * step);
        body.turn("chest", SLUNG[4] + 3 * bob, 0, 3 * step);
        body.turn("head", 14 + 8 * bob, 0, 5 * step);
        for (int s = 1; s >= -1; s -= 2) {
            String l = s > 0 ? "_l" : "_r";
            body.turn("leg" + l, SLUNG[5] + 3 * s * step, 0, 0);
            body.turn("shin" + l, SLUNG[6] + 4 * bob, 0, 0);
            body.turn("arm" + l, SLUNG[7] + 7 * step, 0, 3 * s + 3 * step);
            body.turn("fore" + l, -8, 0, 0);
        }
        body.solve();
    }

    /** The middle of them, then how far the hips, chest, legs, shins and arms are bent. */
    private static final float[] SLUNG = {-0.44f, 1.53f, -0.27f, 100, 58, -102, 6, -160};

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
