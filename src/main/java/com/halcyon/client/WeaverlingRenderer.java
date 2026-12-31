package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Weaverling;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

/** Draws what was in the eggs. */
public class WeaverlingRenderer extends EntityRenderer<Weaverling> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/weaverling.png");
    private final Look own, standIn;

    /** What it is drawn as: itself, or a small one of what the Weaver is to somebody with the filter for spiders on. */
    private record Look(HoundMesh mesh, RenderType flesh, RenderType pack) {
        static Look load(EntityRendererProvider.Context context, String name) {
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
            try {
                return new Look(HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/" + name + ".hmdl")), InkhoundRenderer.Types.flesh(name), InkhoundRenderer.Types.pack(name, Halcyon.id("textures/entity/" + name + ".png")));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static final class Motion {
        final HoundMesh of;
        final HoundPose pose;
        float last = -1, speed, walk, run, going, steep;
        Vec3 at = Vec3.ZERO;

        Motion(HoundMesh mesh) {
            of = mesh;
            pose = new HoundPose(mesh);
        }
    }

    public WeaverlingRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.25f;
        own = Look.load(context, "weaverling");
        standIn = Look.load(context, WeaverRenderer.STAND_IN);
    }

    private Motion move(HoundMesh mesh, Weaverling w, float partial) {
        Motion m = w.clientAnimation instanceof Motion old && old.of == mesh ? old : new Motion(mesh);
        Vec3 at = w.getPosition(partial);
        float time = w.tickCount + partial;
        if (m.last < 0) {
            m.last = time;
            m.at = at;
            w.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5), moved = (float) Math.min(at.distanceTo(m.at), 1) / Weaverling.SIZE;
        m.last = time;
        m.at = at;
        if (dt > 0) m.speed += (moved / dt - m.speed) * (1 - (float) Math.exp(-dt * 0.6f));
        m.steep += ((w.climbing() ? 1 : 0) - m.steep) * (1 - (float) Math.exp(-dt * 0.5f));
        m.going += ((m.speed > 0.3f ? 1 : 0) - m.going) * (1 - (float) Math.exp(-dt * 0.5f));
        m.walk += Math.min(moved / mesh.clips.get("walk").distance(), 0.22f * dt);
        m.run += Math.min(moved / mesh.clips.get("run").distance(), 0.22f * dt);
        if (w.deathTime > 0) {
            m.pose.clip("death", Math.min(1, (w.deathTime - 1 + partial) / 26), 1);
            m.pose.solve();
            return m;
        }
        m.pose.clip("idle", (time * 1.7f / 20 + w.getId() * 0.37f) / mesh.clips.get("idle").seconds(), 1);
        m.pose.clip("walk", m.walk, Mth.clamp(m.speed / 0.08f, 0, 1));
        m.pose.clip("run", m.run, m.going);
        float strike = w.clientStrikeAge + partial, length = 11;
        if (strike < length) m.pose.clip("strike", strike / length, Mth.sin(Mth.PI * Math.min(1, strike / length + 0.15f)));
        m.pose.solve();
        return m;
    }

    @Override
    public void render(Weaverling w, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (w.isInvisible()) return;
        Look look = Filters.spiders() ? standIn : own;
        HoundMesh mesh = look.mesh;
        Motion m = move(mesh, w, partial);
        light = LightTexture.pack(Math.max(LightTexture.block(light), LastMoments.dying() ? 9 : 0), LightTexture.sky(light));
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, w.yBodyRotO, w.yBodyRot)));
        if (m.steep > 0.01f && look == own) { // up a wall, belly to it
            stack.translate(0, 0.25 * m.steep, 0.22 * m.steep);
            stack.mulPose(Axis.XP.rotationDegrees(-88 * m.steep));
        }
        float size = Weaverling.SIZE * (0.85f + 0.3f * ((w.getId() * 0.618f) % 1));
        stack.scale(size, size, size);
        mesh.skin(m.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? look.pack : look.flesh);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), w.isAlive() ? 13 : 0), LightTexture.sky(light)));
        super.render(w, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Weaverling w) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Weaverling w) {
        return TEXTURE;
    }
}
