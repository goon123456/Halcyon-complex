package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Cud;
import com.halcyon.entity.Cud.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Draws a Cud, and the light in what it is full of. */
public class CudRenderer extends EntityRenderer<Cud> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/cud.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("cud"), PACK = InkhoundRenderer.Types.pack("cud", TEXTURE), GLOW = CastRenderer.Types.glow("cud");
    private static HoundMesh mesh;

    private static final class Motion {
        HoundPose pose, from, to;
        float last = -1, speed, walk, run, idle, fade = 1;
        Vec3 at = Vec3.ZERO;
        State state = State.ROAM;
        boolean dead;
    }

    public CudRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/cud.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s", "_e"}) HdTexture.register(Halcyon.id("hd/cud" + map), Halcyon.id("textures/entity/cud" + map + ".png"));
    }

    private static RenderType type() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH;
    }

    private static void play(Motion m, String clip, float ticks) {
        m.pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), 1);
    }

    private Motion move(Cud c, float partial) {
        Motion m = c.clientAnimation instanceof Motion old && old.pose.rotation.length == mesh.boneCount ? old : new Motion();
        Vec3 at = c.getPosition(partial);
        float time = c.tickCount + partial;
        if (m.pose == null) {
            m.pose = new HoundPose(mesh);
            m.from = new HoundPose(mesh);
            m.to = new HoundPose(mesh);
            m.last = time;
            m.at = at;
            m.idle = c.getId() * 0.37f % 1;
            c.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5), moved = (float) Math.min(at.subtract(m.at).horizontalDistance(), 1);
        m.last = time;
        m.at = at;
        if (dt > 0) m.speed += (moved / dt - m.speed) * (1 - (float) Math.exp(-dt * 0.6f));
        boolean dead = c.deathTime > 0;
        if (c.state() != m.state || dead != m.dead) {
            m.from.set(m.pose);
            m.fade = 0;
            m.state = c.state();
            m.dead = dead;
        }
        m.walk += Math.min(moved / mesh.clips.get("walk").distance(), 0.34f * dt);
        m.run += Math.min(moved / mesh.clips.get("run").distance(), 0.34f * dt); // any faster and the hands would only flicker
        m.idle += dt / 20f / mesh.clips.get("idle").seconds();
        float t = Math.max(0, c.clientStateAge - 1 + partial);
        if (dead) play(m, "death", c.deathTime - 1 + partial);
        else switch (m.state) {
            case HATCH -> play(m, "hatch", t);
            case SPIT -> play(m, "spit", t);
            case BITE -> play(m, "bite", t);
            case KILL -> play(m, "spit", t < 14 ? t : 14 + 0.8f * Mth.sin(t * 1.7f) + Math.max(0, t - 90)); // for as long as there is any
            default -> {
                m.pose.clip("idle", m.idle, 1);
                m.pose.clip("walk", m.walk, Mth.clamp(m.speed / 0.05f, 0, 1));
                m.pose.clip("run", m.run, Mth.clamp((m.speed - 0.12f) / 0.10f, 0, 1));
            }
        }
        if (m.fade < 1) {
            m.fade = Math.min(1, m.fade + dt / 3f);
            m.to.set(m.pose);
            m.pose.set(m.from);
            m.pose.blend(m.to, m.fade);
        }
        if (!dead) {
            float flinch = c.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20;
            if (flinch < length) m.pose.clip("flinch", flinch / length, 0.8f * Mth.sin(Mth.PI * flinch / length));
        }
        m.pose.solve();
        return m;
    }

    @Override
    public void render(Cud c, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Motion m = move(c, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, c.yBodyRotO, c.yBodyRot)));
        PoseStack.Pose at = stack.last();
        mesh.skin(m.pose, at.pose(), at.normal());
        mesh.draw("body", buffers.getBuffer(type()), light);
        mesh.draw("eyes", buffers.getBuffer(type()), light);
        if (c.deathTime < 2) {
            float time = c.tickCount + partial, k = 0.42f + 0.10f * Mth.sin(time * 0.16f + c.getId()) + (c.state() == State.SPIT ? 0.3f * Math.min(1, c.clientStateAge / 11f) : 0);
            mesh.draw("bag", buffers.getBuffer(type()), light);
            int g = (int) (255 * Mth.clamp(k, 0, 1));
            mesh.draw("bag", buffers.getBuffer(GLOW), LightTexture.FULL_BRIGHT, 0xFF000000 | g << 16 | g << 8 | g);
        }
        stack.popPose();
        LastMoments.Scene scene = LastMoments.with(c);
        if (scene != null) PaunchRenderer.gush(scene, new org.joml.Vector3f(0, 0.62f, 0.80f).rotateY(-Mth.rotLerp(partial, c.yBodyRotO, c.yBodyRot) * Mth.DEG_TO_RAD), c.getPosition(partial), 0.45f, partial, stack, buffers, light);
        super.render(c, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Cud c) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Cud c) {
        return TEXTURE;
    }
}
