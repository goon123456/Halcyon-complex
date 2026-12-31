package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Clinger;
import com.halcyon.entity.Clinger.State;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Draws a Clinger in the water, or on somebody's air hose. */
public class ClingerRenderer extends EntityRenderer<Clinger> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/clinger.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("clinger"), PACK = InkhoundRenderer.Types.pack("clinger", TEXTURE);
    private final HoundMesh mesh;

    private static final class Motion {
        HoundPose pose, from, to;
        float last = -1, speed, swim, idle, fade = 1;
        Vec3 at = Vec3.ZERO;
        State state = State.DRIFT;
        boolean dead;
    }

    public ClingerRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/clinger.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/clinger" + map), Halcyon.id("textures/entity/clinger" + map + ".png"));
    }

    private Motion move(Clinger c, float partial) {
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
            m.state = c.state();
            c.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5), moved = (float) Math.min(at.distanceTo(m.at), 1);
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
        m.swim += Math.max(moved / mesh.clips.get("swim").distance(), dt / 20f / mesh.clips.get("swim").seconds() * 0.35f);
        m.idle += dt / 20f / mesh.clips.get("idle").seconds();
        float t = Math.max(0, c.clientStateAge - 1 + partial);
        if (dead) m.pose.clip("death", (c.deathTime - 1 + partial) / 20f / mesh.clips.get("death").seconds(), 1);
        else switch (m.state) {
            case BITE -> m.pose.clip("bite", t / 20f / mesh.clips.get("bite").seconds(), 1);
            case LATCH -> m.pose.clip("latch", t / 20f / mesh.clips.get("latch").seconds(), 1);
            default -> {
                m.pose.clip("idle", m.idle, 1);
                m.pose.clip("swim", m.swim, Mth.clamp(m.speed / 0.04f, 0, 1));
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
    public void render(Clinger c, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Motion m = move(c, partial);
        stack.pushPose();
        Entity host = c.host();
        if (host != null && !m.dead) { // exactly on them, wherever they have got to by now
            float their = host.getViewYRot(partial);
            Vec3 at = Clinger.perch(host.getEyePosition(partial), their).subtract(c.getPosition(partial));
            stack.translate(at.x, at.y - 0.3, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - their));
            stack.translate(0, 0.25, 0);
            stack.mulPose(Axis.XP.rotationDegrees(-52)); // up at the hose under their chin, the rest of it hanging down their front
            stack.translate(0, -0.25, -0.35);
        } else {
            stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, c.yBodyRotO, c.yBodyRot)));
            stack.translate(0, 0.2, 0);
            stack.mulPose(Axis.XP.rotationDegrees(m.dead ? 0 : c.getViewXRot(partial)));
            stack.translate(0, -0.2, 0);
        }
        mesh.skin(m.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), c.isAlive() ? 7 : 0), LightTexture.sky(light)));
        super.render(c, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Clinger c) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Clinger c) {
        return TEXTURE;
    }
}
