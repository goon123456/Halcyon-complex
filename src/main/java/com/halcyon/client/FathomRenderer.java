package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Fathom;
import com.halcyon.entity.Swallower.State;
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

/** Draws the Fathom: it swims with its arms, and its lamp is lit or dark with what it is doing. */
public class FathomRenderer extends EntityRenderer<Fathom> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/fathom.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("fathom"), PACK = InkhoundRenderer.Types.pack("fathom", TEXTURE);
    private final HoundMesh mesh;

    private static final class Motion {
        HoundPose pose, from, to;
        float last = -1, speed, fast, walk, run, idle, digest, fade = 1, tilt, lamp;
        Vec3 at = Vec3.ZERO;
        State state = State.LURK;
        boolean dead;
    }

    public FathomRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/fathom.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/fathom" + map), Halcyon.id("textures/entity/fathom" + map + ".png"));
    }

    private void play(Motion m, String clip, float ticks) {
        m.pose.clip(clip, ticks / 20f / mesh.clips.get(clip).seconds(), 1);
    }

    private Motion move(Fathom f, float partial) {
        Motion m = f.clientAnimation instanceof Motion old && old.pose.rotation.length == mesh.boneCount ? old : new Motion();
        Vec3 at = f.getPosition(partial);
        float time = f.tickCount + partial;
        if (m.pose == null) {
            m.pose = new HoundPose(mesh);
            m.from = new HoundPose(mesh);
            m.to = new HoundPose(mesh);
            m.last = time;
            m.at = at;
            m.state = f.state();
            m.lamp = f.lamp();
            f.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5), moved = (float) Math.min(at.distanceTo(m.at), 2), rise = (float) (at.y - m.at.y);
        m.last = time;
        m.at = at;
        if (dt > 0) {
            m.speed += (moved / dt - m.speed) * (1 - (float) Math.exp(-dt * 0.45f));
            float want = moved < 0.01f || f.state().holding() ? 0 : (float) Math.toDegrees(Math.atan2(rise, Math.max(Math.sqrt(Math.max(moved * moved - rise * rise, 0)), 0.05)));
            m.tilt += (Mth.clamp(want, -32, 32) - m.tilt) * (1 - (float) Math.exp(-dt * 0.2f));
        }
        m.lamp += (f.lamp() - m.lamp) * (1 - (float) Math.exp(-dt * 0.5f));
        boolean dead = f.deathTime > 0;
        if (f.state() != m.state || dead != m.dead) {
            m.from.set(m.pose);
            m.fade = 0;
            m.state = f.state();
            m.dead = dead;
        }
        m.fast += ((m.speed > 0.2f ? 1 : 0) - m.fast) * (1 - (float) Math.exp(-dt * 0.3f));
        m.walk += moved / mesh.clips.get("walk").distance();
        m.run += moved / mesh.clips.get("run").distance();
        m.idle += dt / 20f / mesh.clips.get("idle").seconds();
        m.digest += dt / 20f / mesh.clips.get("digest").seconds();
        float t = Math.max(0, f.clientStateAge - 1 + partial);
        if (dead) play(m, "death", f.deathTime - 1 + partial);
        else switch (m.state) {
            case LUNGE -> play(m, "strike", t + 6); // it is already on its way when the rush begins
            case JAWS -> {
                play(m, "gulp", 8);
                m.pose.turn("head", 5 * Mth.sin(time * 0.9f), 8 * Mth.sin(time * 0.6f), 0);
                m.pose.turn("jaw", 6 * Mth.sin(time * 1.3f), 0, 0);
            }
            case GULP -> play(m, "gulp", Math.max(t, 8));
            case DIGEST -> m.pose.clip("digest", m.digest, 1);
            case SPIT -> play(m, "spit", t);
            case STUNNED -> m.pose.clip("stun", m.idle, 1);
            default -> {
                m.pose.clip("idle", m.idle, 1);
                m.pose.clip("walk", m.walk, Mth.clamp(m.speed / 0.04f, 0, 1));
                m.pose.clip("run", m.run, m.fast);
                if (m.state == State.WIND) {
                    play(m, "watch", t);
                    m.pose.turn("jaw", 22 * Math.min(1, t / 10), 0, 0);
                }
            }
        }
        if (m.fade < 1) {
            m.fade = Math.min(1, m.fade + dt / (dead ? 2.5f : m.state == State.LUNGE || m.state == State.JAWS ? 2 : 5));
            m.to.set(m.pose);
            m.pose.set(m.from);
            m.pose.blend(m.to, m.fade * m.fade * (3 - 2 * m.fade));
        }
        if (!dead) {
            float flinch = f.clientFlinchAge + partial, length = mesh.clips.get("flinch").seconds() * 20f;
            if (flinch < length && !m.state.holding()) m.pose.clip("flinch", flinch / length, 0.8f * Mth.sin(Mth.PI * Math.min(1, flinch / length + 0.12f)));
        }
        m.pose.solve();
        return m;
    }

    @Override
    public void render(Fathom f, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(f, dim);
        Motion m = move(f, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, f.yBodyRotO, f.yBodyRot)));
        stack.translate(0, 1, 0);
        stack.mulPose(Axis.XP.rotationDegrees(-m.tilt));
        stack.translate(0, -1, 0);
        mesh.skin(m.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), f.isAlive() ? 8 : 0), LightTexture.sky(light)));
        mesh.draw("lamp", out, m.lamp > 0.25f ? LightTexture.FULL_BRIGHT : light);
        Wounds.render(f, partial, light, 3, bare -> mesh.draw("body", bare, light));
        super.render(f, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Fathom f) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Fathom f) {
        return TEXTURE;
    }
}
