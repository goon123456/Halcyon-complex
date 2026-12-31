package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Host;
import com.halcyon.entity.Host.Stage;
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

/** Whoever they come out of: a prisoner with a belly of its own, or what has grown on a body. */
public class HostRenderer extends EntityRenderer<Host> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/brood_host.png"), SAC_TEXTURE = Halcyon.id("textures/entity/brood_sac.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("brood_host"), PACK = InkhoundRenderer.Types.pack("brood_host", TEXTURE);
    private static final RenderType SAC = InkhoundRenderer.Types.flesh("brood_sac"), SAC_PACK = InkhoundRenderer.Types.pack("brood_sac", SAC_TEXTURE);
    private final HoundMesh prisoner, sac;
    private final HoundPose pose, sacPose;
    private final Membrane belly;

    public HostRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.6f;
        try {
            prisoner = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/brood_host.hmdl"));
            sac = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/brood_sac.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        pose = new HoundPose(prisoner);
        sacPose = new HoundPose(sac);
        belly = new Membrane(context, "brood_host_belly");
        for (String name : new String[] {"brood_host", "brood_sac"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    @Override
    public void render(Host h, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float time = h.tickCount + partial, age = Math.max(0, h.clientStageAge - 1 + partial), seed = h.getId() * 0.73f;
        boolean plain = ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-h.getYRot()));
        if (h.prisoner()) {
            Stage stage = h.stage();
            pose.clip("idle", time / 120 + seed, 1);
            if (stage == Stage.OPENING) pose.clip("writhe", time / 60, Math.min(1, age / 8));
            if (stage == Stage.OPEN) pose.clip(age < 40 ? "open" : "dead", age < 40 ? age / 40 : 0, 1);
            float hurt = h.clientFlinchAge + partial;
            if (hurt < 9 && stage != Stage.OPEN) pose.turn("head", -16 * Mth.sin(hurt / 9 * Mth.PI), 12 * Mth.sin(hurt), 0);
            pose.solve();
            prisoner.skin(pose, stack.last().pose(), stack.last().normal());
            var out = buffers.getBuffer(plain ? PACK : FLESH);
            prisoner.draw("body", out, light);
            if (stage != Stage.OPEN) {
                prisoner.draw("young", out, light);
                Membrane.push(prisoner, pose, stage == Stage.OPENING ? time * 6 : time, stage == Stage.OPENING ? 0.07f + 0.10f * age / Host.OPENS : 0.06f, seed);
                belly.draw(pose, stack.last(), buffers, light);
            } else if (h.spoilt()) prisoner.draw("young", out, light); // they are still in there, and will not be coming out
        } else {
            float size = switch (h.stage()) {
                case WAITING -> 0.42f * Math.min(1, 0.3f + age / 20);
                case SWELLING -> Mth.lerp(smooth(age / Host.SWELLS), 0.40f, 1);
                case OPENING -> 1 + 0.10f * age / Host.OPENS;
                case OPEN -> Math.max(0.02f, 1 - age / 7 * 0.6f);
            }, up = h.stage() == Stage.OPEN ? Math.max(0.06f, 1 - age / 6) * (1 - Mth.clamp((age - Host.SINKS + 40) / 40, 0, 0.9f)) : size * (1 + 0.05f * Mth.sin(time * 0.16f + seed));
            stack.scale(h.stage() == Stage.OPEN ? 1.1f : size, up, h.stage() == Stage.OPEN ? 1.1f : size);
            sacPose.clip("idle", 0, 1);
            sacPose.solve();
            if (h.stage() == Stage.SWELLING || h.stage() == Stage.OPENING) Membrane.push(sac, sacPose, time * (h.stage() == Stage.OPENING ? 6 : 1.6f), h.stage() == Stage.OPENING ? 0.17f : 0.10f, seed);
            sac.skin(sacPose, stack.last().pose(), stack.last().normal());
            sac.draw("body", buffers.getBuffer(plain ? SAC_PACK : SAC), light);
        }
        stack.popPose();
        super.render(h, yaw, partial, stack, buffers, light);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    protected boolean shouldShowName(Host h) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Host h) {
        return h.prisoner() ? TEXTURE : SAC_TEXTURE;
    }
}
