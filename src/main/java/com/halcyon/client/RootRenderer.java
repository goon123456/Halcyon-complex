package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Root;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The tips first, feeling about; then one as thick as a leg, and some that are not, all at once. */
public class RootRenderer extends EntityRenderer<Root> {
    private static final int RINGS = 20, MANY = 7;
    private final Tube tube = new Tube(RINGS, 9);

    public RootRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(Root r, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float t = r.tickCount + partial, tips = Spatter.ramp(t, 0, 9), up = Spatter.ramp(t, Root.RISE - 2, Root.RISE + 3), down = 1 - Spatter.ramp(t, Root.SINK, Root.GONE - 2);
        light = net.minecraft.client.renderer.LevelRenderer.getLightColor(r.level(), r.blockPosition().above());
        VertexConsumer out = buffers.getBuffer(PaunchRenderer.strand());
        for (int n = 0; n < MANY; n++) {
            float a = n * Mth.TWO_PI / (MANY - 1) + r.getYRot() * Mth.DEG_TO_RAD, foot = n == 0 ? 0 : 0.30f + 0.32f * Mth.abs(Mth.sin(n * 2.3f)), size = n == 0 ? 1 : 0.42f + 0.2f * Mth.sin(n * 1.7f + r.getId());
            float tall = (0.34f * tips * (n == 0 ? 0.6f : 1) + (float) Root.TALL * size * up) * down, thick = (n == 0 ? 0.24f : 0.11f) * (0.45f + 0.55f * up);
            if (tall < 0.02f) continue;
            for (int i = 0; i < RINGS; i++) {
                float s = i / (RINGS - 1f), wave = s * s * (0.10f + 0.5f * up), hook = up * Math.max(0, s - 0.6f) * 1.5f;
                float x = Mth.sin(a) * (foot + hook * (n == 0 ? 0.8f : 0.5f)) + wave * Mth.sin(t * 0.31f + n * 1.9f - s * 3), z = Mth.cos(a) * (foot + hook * (n == 0 ? 0.8f : 0.5f)) + wave * Mth.cos(t * 0.27f + n * 2.6f - s * 3);
                tube.line[i].set(x, -0.12f + (tall + 0.12f) * (s - hook * 0.32f * s), z);
                tube.thick[i] = thick * (1 - 0.86f * s) * (1 + 0.14f * Mth.sin(t * 0.5f - s * 14 + n)) + 0.008f;
                tube.light[i] = light;
            }
            tube.draw(RINGS, 0.8f, n * 0.3f, -1, stack.last(), out);
        }
        super.render(r, yaw, partial, stack, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Root r) {
        return Halcyon.id("textures/entity/paunch_strand.png");
    }
}
