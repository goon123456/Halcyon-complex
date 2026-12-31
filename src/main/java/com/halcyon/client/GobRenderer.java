package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Gob;
import com.halcyon.entity.Spit;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A mouthful of it in the air, longer the faster it goes, and never quite the same shape. */
public class GobRenderer extends EntityRenderer<Gob> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/paunch_bile.png");
    private static final RenderType WET = InkhoundRenderer.Types.flesh("paunch_bile"), PACK = InkhoundRenderer.Types.pack("paunch_bile", TEXTURE);
    private static final int RINGS = 15;
    private final Tube tube = new Tube(RINGS, 16);

    public GobRenderer(EntityRendererProvider.Context context) {
        super(context);
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/paunch_bile" + map), Halcyon.id("textures/entity/paunch_bile" + map + ".png"));
    }

    static RenderType type() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : WET;
    }

    static int colour(Spit kind) {
        return 0xFF000000 | kind.colour;
    }

    /** Acid can be seen in the dark. */
    static int light(Spit kind, int light) {
        return kind == Spit.ACID ? LightTexture.pack(Math.max(LightTexture.block(light), 13), LightTexture.sky(light)) : light;
    }

    @Override
    public void render(Gob g, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (g.landed()) return;
        Vec3 v = g.getDeltaMovement();
        float r = 0.10f + 0.30f * g.size(), time = g.tickCount + partial, far = r * (1.1f + (float) Math.min(1.4, v.length() * 1.6));
        Vec3 way = v.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : v.normalize();
        light = light(g.kind(), light);
        for (int i = 0; i < RINGS; i++) {
            float s = i / (RINGS - 1f), z = -Mth.cos(s * Mth.PI), round = Mth.sin(s * Mth.PI), back = Math.max(0, -z);
            float w = 0.05f * r * Mth.sin(time * 0.9f + s * 7 + g.getId());
            tube.line[i].set((float) way.x * z * far * (1 + 0.6f * back) + w, (float) way.y * z * far * (1 + 0.6f * back) + w, (float) way.z * z * far * (1 + 0.6f * back) - w);
            tube.thick[i] = r * (float) Math.pow(round, 0.7f + 0.5f * back) * (1 + 0.16f * Mth.sin(time * 1.1f + s * 9 + g.getId() * 1.7f)) * (1 - 0.25f * back);
            tube.light[i] = light;
        }
        tube.draw(RINGS, 0.7f, g.getId() * 0.37f % 1, colour(g.kind()), stack.last(), buffers.getBuffer(type()));
        super.render(g, yaw, partial, stack, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Gob g) {
        return TEXTURE;
    }
}
