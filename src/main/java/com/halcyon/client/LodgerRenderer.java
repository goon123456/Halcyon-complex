package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Lodger;
import com.halcyon.entity.Lodger.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the Lodger in its locker, and whoever is on their way into it. */
public class LodgerRenderer extends EntityRenderer<Lodger> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/lodger.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("lodger"), PACK = InkhoundRenderer.Types.pack("lodger", TEXTURE);
    private static final Vector3f MAW = Lodger.MAW.toVector3f(), OUT = Lodger.OUT.toVector3f().normalize();
    /** For LodgerPeek too. */
    @javax.annotation.Nullable static HoundMesh shape;
    private final HoundMesh mesh;
    private HoundPose body;

    public LodgerRenderer(EntityRendererProvider.Context context) {
        super(context);
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/lodger.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        shape = mesh;
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/lodger" + map), Halcyon.id("textures/entity/lodger" + map + ".png"));
    }

    @Override
    public void render(Lodger l, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        LodgerAnimator animator = LodgerAnimator.of(l, mesh);
        animator.update(l, partial);
        com.halcyon.deco.StorageEntity locker = l.state() == State.GULP || l.state() == State.HIDE ? l.locker() : null;
        if (locker != null && locker.open(partial) < 0.06f && l.clientStateAge > 4) return; // the door is shut, and it is thinner than its fingers
        BlockPos front = BlockPos.containing(l.toWorld(new Vec3(0, 1.2, 1)));
        int there = LevelRenderer.getLightColor(l.level(), front); // it is dark in there, and the light comes in by the door
        light = LastMoments.light(l, LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(there)), Math.max(LightTexture.sky(light), LightTexture.sky(there))));
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot)));
        stack.translate(0, 0, -Lodger.AHEAD);
        mesh.skin(animator.pose, stack.last().pose(), stack.last().normal());
        VertexConsumer out = skin(buffers);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), l.isAlive() ? 13 : 0), LightTexture.sky(light)));
        int lit = light;
        if (l.victim() instanceof AbstractClientPlayer p && p.isAlive() && (l.state() == State.GRAB || l.state() == State.HOLD)) victim(l, p, partial, stack, buffers, light);
        stack.popPose();
        Wounds.render(l, partial, light, 3, bare -> mesh.draw("body", bare, lit));
        super.render(l, yaw, partial, stack, buffers, light);
    }

    static VertexConsumer skin(MultiBufferSource buffers) {
        return buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
    }

    /** On their belly, head outwards, and as far as they are in it, in it. */
    private void victim(Lodger l, AbstractClientPlayer p, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (EndingRenderer.bones == null) return;
        if (body == null) body = new HoundPose(EndingRenderer.bones);
        Minecraft mc = Minecraft.getInstance();
        float deep = l.deep(partial), b = l.brought(partial), t = l.tickCount + partial, pulled = Math.max(0, 1 - (l.clientPullAge + partial) / 7);
        for (Quaternionf q : body.rotation) q.identity();
        Vector3f hips = new Vector3f(OUT).mul(Lodger.hips(deep) + 0.03f * Mth.sin(t * 0.33f) + 0.05f * pulled).add(MAW), stood = new Vector3f(l.from()).add(0, LastMoments.WAIST, 0);
        body.root.set(stood.lerp(hips, b));
        body.turn("hips", 70 * b, 180 * (1 - b), 7 * b * Mth.sin(t * 0.47f));
        body.turn("chest", (-9 + 4 * Mth.sin(t * 0.6f)) * b, 7 * b * Mth.sin(t * 0.37f), 0);
        body.turn("head", (-42 + 8 * Mth.sin(t * 0.5f)) * b, 14 * b * Mth.sin(t * 0.31f), 0);
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_l" : "_r";
            body.turn("leg" + e, (18 * Mth.sin(t * 0.8f + s)) * b * (1 - deep) - 25 * (1 - b), 0, 4 * s);
            body.turn("shin" + e, 20 * b * (1 - deep), 0, 0);
            body.turn("arm" + e, -60 * (1 - b), 0, 6 * s);
        }
        body.solve();
        Vector3f shoulder = new Vector3f(0, 0.37f, 0).rotate(body.globalRotation[EndingRenderer.bones.bone.get("chest")]).add(body.globalPosition[EndingRenderer.bones.bone.get("chest")]);
        for (int s = 1; s >= -1; s -= 2) { // for the frame of the door, or for whoever is there
            float beat = Mth.sin(t * 0.45f + (s > 0 ? 0 : 2.2f));
            LastMoments.hand(body, s > 0, s * (0.33f + 0.06f * beat), shoulder.y - 0.03f + 0.16f * beat, shoulder.z + 0.60f + 0.06f * Mth.cos(t * 0.45f + s), b);
        }
        boolean own = p == mc.player && mc.options.getCameraType().isFirstPerson();
        EndingRenderer.held(p.getSkin(), Armor.of(p), body, b * (0.35f + 0.65f * deep), stack.last(), buffers, light, own, v -> squeeze(v, b));
    }

    /** What is past its ribs is pressed together and goes no further than there is room. */
    private static void squeeze(float[] v, float how) {
        Vector3f p = new Vector3f(), side = new Vector3f();
        for (int s = 0; s < v.length; s += 6) {
            p.set(v[s], v[s + 1], v[s + 2]).sub(MAW);
            float along = p.dot(OUT);
            side.set(p).sub(OUT.x * along, OUT.y * along, OUT.z * along);
            float r = side.length(), room = along > 0 ? Mth.lerp(LastMoments.ramp(along, 0, 0.45f), 0.30f, 1.4f) : Mth.lerp(LastMoments.ramp(-along, 0, 0.5f), 0.30f, 0.13f);
            float k = r < 1e-4f ? 1 : room * (float) Math.tanh(r / room) / r, in = along > 0 ? along : -0.22f * (1 - (float) Math.exp(along / 0.22f));
            p.set(side).mul(k).add(OUT.x * in, OUT.y * in, OUT.z * in).add(MAW);
            v[s] = Mth.lerp(how, v[s], p.x);
            v[s + 1] = Mth.lerp(how, v[s + 1], p.y);
            v[s + 2] = Mth.lerp(how, v[s + 2], p.z);
        }
    }

    @Override
    protected boolean shouldShowName(Lodger l) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Lodger l) {
        return TEXTURE;
    }
}
