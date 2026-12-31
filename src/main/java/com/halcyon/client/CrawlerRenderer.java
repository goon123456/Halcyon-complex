package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Crawler;
import com.halcyon.entity.Crawler.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Draws a crawler on the floor, in the air, on somebody, or on its way in. */
public class CrawlerRenderer extends EntityRenderer<Crawler> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/crawler.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("crawler"), PACK = InkhoundRenderer.Types.pack("crawler", TEXTURE);
    private static HoundMesh mesh;
    private static HoundPose prop;

    private static final class Motion {
        HoundPose pose, from, to;
        float last = -1, speed, walk, run, idle, slip, fade = 1;
        Vec3 at = Vec3.ZERO;
        State state = State.ROAM;
        boolean dead;
    }

    public CrawlerRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.22f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/crawler.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        prop = new HoundPose(mesh);
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/crawler" + map), Halcyon.id("textures/entity/crawler" + map + ".png"));
    }

    private static RenderType type() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH;
    }

    /** One that is only there to be seen, at a moment of one of its clips. */
    static void prop(String clip, float phase, PoseStack stack, MultiBufferSource buffers, int light) {
        if (mesh == null) return;
        prop.clip(clip, phase, 1);
        prop.solve();
        mesh.skin(prop, stack.last().pose(), stack.last().normal());
        mesh.draw("body", buffers.getBuffer(type()), light);
    }

    private static void play(Motion m, String clip, float ticks) {
        m.pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), 1);
    }

    private Motion move(Crawler c, float partial) {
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
            case LEAP -> play(m, "bite", Math.min(t, 13)); // spread out, until there is something to close on
            case LATCH, BURROW -> {
                m.pose.clip("bite", 0.40f + 0.36f * (t * 0.06f % 1), 1);
                m.pose.turn("front", 0, 8 * Mth.sin(time * 0.9f), 0);
                m.pose.turn("rear", 0, -10 * Mth.sin(time * 0.9f), 0);
            }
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
    public void render(Crawler c, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (LastMoments.with(c) != null) return; // whoever it is in is drawn with it
        Motion m = move(c, partial);
        stack.pushPose();
        Entity host = c.host();
        if (host != null && !m.dead) { // exactly on them, wherever they have got to by now
            float their = host.getViewYRot(partial);
            Vec3 at = Crawler.perch(host.getEyePosition(partial), their).subtract(c.getPosition(partial));
            m.slip += (c.slip() - m.slip) * 0.25f; // how close it is to coming off is only to be seen on it
            stack.translate(at.x, at.y - 0.10 * m.slip, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - their + 26 * m.slip * Mth.sin(c.tickCount + partial)));
            stack.translate(0, 0, -0.26 * m.slip);
            stack.mulPose(Axis.XP.rotationDegrees(-52 + 30 * m.slip));
        } else {
            float in = c.digging(partial);
            stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, c.yBodyRotO, c.yBodyRot)));
            if (in > 0) { // up on its front hands, and down
                stack.translate(0, 0.20 * Math.min(1, in * 3) - 0.42 * in, 0.12);
                stack.mulPose(Axis.XP.rotationDegrees(70 * Math.min(1, in * 2.5f)));
                float size = 1 - 0.35f * in;
                stack.scale(size, size, size);
            }
        }
        mesh.skin(m.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        mesh.draw("body", buffers.getBuffer(type()), light);
        super.render(c, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Crawler c) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Crawler c) {
        return TEXTURE;
    }
}
