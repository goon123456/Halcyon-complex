package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.VentRat;
import com.halcyon.entity.VentRat.State;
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

/** Draws a rat on the floor, on the side of a shaft, or on somebody. */
public class RatRenderer extends EntityRenderer<VentRat> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/vent_rat.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("vent_rat"), PACK = InkhoundRenderer.Types.pack("vent_rat", TEXTURE);
    /** From further off than this nobody can make out single hairs. */
    private static final double HAIR = 14;
    private final HoundMesh mesh;

    private static final class Motion {
        HoundPose pose, from, to;
        float last = -1, speed, walk, run, idle, going, fade = 1, steep;
        int sit, sitFor;
        Vec3 at = Vec3.ZERO;
        State state = State.ROAM;
        boolean dead;
    }

    public RatRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.14f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/vent_rat.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/vent_rat" + map), Halcyon.id("textures/entity/vent_rat" + map + ".png"));
    }

    private void play(Motion m, String clip, float ticks) {
        m.pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), 1);
    }

    private Motion move(VentRat r, float partial) {
        Motion m = r.clientAnimation instanceof Motion old && old.pose.rotation.length == mesh.boneCount ? old : new Motion();
        Vec3 at = r.getPosition(partial);
        float time = r.tickCount + partial;
        if (m.pose == null) {
            m.pose = new HoundPose(mesh);
            m.from = new HoundPose(mesh);
            m.to = new HoundPose(mesh);
            m.last = time;
            m.at = at;
            m.idle = r.getId() * 0.37f % 1;
            r.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5), moved = (float) Math.min(at.distanceTo(m.at), 1);
        m.last = time;
        m.at = at;
        if (dt > 0) m.speed += (moved / dt - m.speed) * (1 - (float) Math.exp(-dt * 0.6f));
        boolean dead = r.deathTime > 0;
        if (r.state() != m.state || dead != m.dead) {
            m.from.set(m.pose);
            m.fade = 0;
            m.state = r.state();
            m.dead = dead;
        }
        m.steep += (r.climbing() - m.steep) * (1 - (float) Math.exp(-dt * 0.55f));
        m.going += ((m.speed > 0.17f ? 1 : 0) - m.going) * (1 - (float) Math.exp(-dt * 0.5f));
        m.walk += Math.min(moved / mesh.clips.get("walk").distance(), 0.36f * dt); // any faster and the legs would only flicker
        m.run += Math.min(moved / mesh.clips.get("run").distance(), 0.36f * dt);
        m.idle += dt / 20f / mesh.clips.get("idle").seconds();
        float t = Math.max(0, r.clientStateAge - 1 + partial);
        if (dead) play(m, "death", r.deathTime - 1 + partial);
        else switch (m.state) {
            case BITE -> play(m, "bite", t);
            case LATCH, DIG -> { // holding on, and tearing without a stop
                float loop = 0.38f + 0.30f * (t * 0.071f % 1);
                m.pose.clip("bite", Math.min(loop, t / 14), 1);
                m.pose.turn("spine", 0, 0, 7 * Mth.sin(time * 0.9f));
                m.pose.turn("pelvis", 0, 9 * Mth.sin(time * 1.3f), 0);
            }
            default -> {
                m.pose.clip("idle", m.idle, 1);
                boolean up = m.state == State.ROAM && m.speed < 0.02f && Math.abs(m.steep) < 0.05f && (int) (m.idle / 1.5f) % 3 == 1; // now and then it sits up
                m.sit = Mth.clamp(m.sit + (up ? 1 : -1), 0, 40);
                if (m.sit > 0) m.pose.clip("rear", m.idle, Mth.clamp(m.sit / 40f, 0, 1));
                m.pose.clip("walk", m.walk, Mth.clamp(m.speed / 0.05f, 0, 1));
                m.pose.clip("run", m.run, m.going);
            }
        }
        if (m.fade < 1) {
            m.fade = Math.min(1, m.fade + dt / 3f);
            m.to.set(m.pose);
            m.pose.set(m.from);
            m.pose.blend(m.to, m.fade);
        }
        if (!dead) {
            float flinch = r.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20;
            if (flinch < length) m.pose.clip("flinch", flinch / length, 0.8f * Mth.sin(Mth.PI * flinch / length));
            if (m.state.ordinal() < State.BITE.ordinal()) {
                float yaw = -Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, r.yHeadRotO, r.yHeadRot) - Mth.rotLerp(partial, r.yBodyRotO, r.yBodyRot)), -60, 60);
                m.pose.turn("neck", 0, yaw * 0.4f, 0);
                m.pose.turn("head", Mth.clamp(r.getViewXRot(partial), -35, 25) * 0.6f, yaw * 0.5f, 0);
            }
        }
        m.pose.solve();
        return m;
    }

    @Override
    public void render(VentRat r, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Motion m = move(r, partial);
        stack.pushPose();
        float turn = Mth.rotLerp(partial, r.yBodyRotO, r.yBodyRot);
        Entity host = r.host();
        if (host != null && !m.dead) { // exactly on them, wherever they have got to by now
            float in = r.digging(partial), their = host.getViewYRot(partial);
            Vec3 at = VentRat.perch(host.getEyePosition(partial), their).subtract(r.getPosition(partial)).subtract(Vec3.directionFromRotation(0, their).scale(0.40 * in));
            stack.translate(at.x, at.y - 0.04 * in, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - their));
            stack.mulPose(Axis.XP.rotationDegrees(-34 + 92 * Math.min(1, in * 3))); // up at the face, and then head down, into the breastbone
        } else {
            stack.mulPose(Axis.YP.rotationDegrees(-turn));
            float s = m.steep;
            if (Math.abs(s) > 0.02f) { // its feet go to the wall
                stack.translate(0, 0.14 * Math.abs(s), 0.42 * s);
                stack.mulPose(Axis.XP.rotationDegrees(-90 * s));
            }
        }
        mesh.skin(m.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        if (entityRenderDispatcher.distanceToSqr(r) < HAIR * HAIR) mesh.draw("hair", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), r.isAlive() ? 9 : 0), LightTexture.sky(light))); // the white one can be seen in the dark
        super.render(r, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(VentRat r) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(VentRat r) {
        return TEXTURE;
    }
}
