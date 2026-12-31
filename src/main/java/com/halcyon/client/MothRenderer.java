package com.halcyon.client;

import com.halcyon.client.blood.Wounds;
import com.halcyon.Halcyon;
import com.halcyon.entity.Moth;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws the skin and wings, then the furry parts again and again a little further out, so that the hairs stand up. */
public class MothRenderer extends EntityRenderer<Moth> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/moth.png");
    private static final ResourceLocation WING_TEXTURE = Halcyon.id("textures/entity/moth_wing.png");
    private static final float FUR = 0.066f; // the longest hair, in blocks. Also in moth_sculpt.py
    public static ShaderInstance velvetShader;
    private static final RenderType BODY = Types.velvet("moth"), WING = Types.velvet("moth_wing"), BODY_PACK = Types.pack(TEXTURE), WING_PACK = Types.pack(WING_TEXTURE);
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();

    private final HoundMesh mesh;
    private final float[] shell;

    public MothRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/moth.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        shell = new float[mesh.skinned().length];
        for (String name : new String[] {"moth", "moth_wing"})
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    @Override
    public void render(Moth moth, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        MothAnimator animator = MothAnimator.of(moth, mesh);
        animator.update(moth, partial);
        if (animator.there <= 0.01f) return;
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT);
        float[] v = mesh.skinned();
        animator.deform(v, mesh.groups.get("wing"), new boolean[v.length / 6]);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, moth.yBodyRotO, moth.yBodyRot)));
        SeeperRenderer.place(v, stack.last().pose(), stack.last().normal());
        stack.popPose();
        if (Senses.heldBy(moth)) light = LightTexture.pack(Math.max(8, LightTexture.block(light)), LightTexture.sky(light)); // its wings let a little through

        if (ShaderPacks.plain() || velvetShader == null) { // the pack lights it; no fur, and it goes all at once
            if (animator.there < 0.5f) return;
            mesh.draw("body", buffers.getBuffer(BODY_PACK), light);
            VertexConsumer out = buffers.getBuffer(WING_PACK);
            mesh.draw("wing", out, light);
            mesh.draw("plume", out, light);
        } else {
            // Red: height in the fur. Green: how torn the wings are. Blue: how much of it is there. Alpha: below half for wings.
            int there = (int) (255 * animator.there), torn = (int) (255 * moth.tornWings());
            VertexConsumer out = buffers.getBuffer(BODY);
            mesh.draw("body", out, light, 0xFF000000 | there);
            double d = entityRenderDispatcher.distanceToSqr(moth);
            int shells = d < 5 * 5 ? 13 : d < 12 * 12 ? 10 : d < 26 * 26 ? 5 : 2;
            int[] fur = mesh.groups.get("fur");
            for (int i = 1; i <= shells; i++) {
                float h = i / (float) shells;
                for (int k : fur) {
                    int s = k * 6;
                    shell[s] = v[s] + v[s + 3] * FUR * h;
                    shell[s + 1] = v[s + 1] + v[s + 4] * FUR * h - FUR * 0.55f * h * h; // long hair hangs
                    shell[s + 2] = v[s + 2] + v[s + 5] * FUR * h;
                    shell[s + 3] = v[s + 3];
                    shell[s + 4] = v[s + 4];
                    shell[s + 5] = v[s + 5];
                }
                mesh.draw("fur", shell, out, light, 0xFF000000 | (int) (255 * h) << 16 | there);
            }
            out = buffers.getBuffer(WING);
            mesh.draw("wing", out, light, 0x40000000 | torn << 8 | there);
            mesh.draw("plume", out, light, 0x40000000 | there);
        }
        int lit = light;
        if (animator.there > 0.97f) Wounds.render(moth, partial, lit, 3, ShaderPacks.plain() ? 0.003f : FUR * 0.75f, bare -> mesh.draw("body", bare, lit));
        super.render(moth, yaw, partial, stack, buffers, light);
    }

    @Override
    protected float getShadowRadius(Moth moth) {
        return moth.clientAnimation instanceof MothAnimator a ? shadowRadius * a.there * (1 - a.over) : shadowRadius;
    }

    @Override
    protected boolean shouldShowName(Moth moth) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Moth moth) {
        return TEXTURE;
    }

    static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_moth", () -> {}, () -> {});
        }

        static RenderType velvet(String name) {
            ResourceLocation normal = Halcyon.id("hd/" + name + "_n"), surface = Halcyon.id("hd/" + name + "_s");
            return RenderType.create("halcyon_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, false,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> velvetShader))
                            .setTextureState(new TextureStateShard(Halcyon.id("hd/" + name), false, false))
                            .setTexturingState(new TexturingStateShard("halcyon_" + name + "_maps", () -> {
                                RenderSystem.setShaderTexture(3, normal);
                                RenderSystem.setShaderTexture(4, surface);
                            }, () -> {}))
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType pack(ResourceLocation texture) {
            return RenderType.create("halcyon_moth_pack", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, false,
                    RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
