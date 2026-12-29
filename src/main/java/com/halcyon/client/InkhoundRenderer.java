package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Inkhound;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class InkhoundRenderer extends EntityRenderer<Inkhound> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/inkhound.png");
    private static final ResourceLocation COLOR = Halcyon.id("hd/inkhound");
    private static final ResourceLocation NORMAL = Halcyon.id("hd/inkhound_n");
    private static final ResourceLocation SURFACE = Halcyon.id("hd/inkhound_s");
    private static final String[] LEGS = {"fore_l", "fore_r", "shin_l", "shin_r"};
    public static ShaderInstance fleshShader;

    /** Without a shader pack: the mod's own wet, per-pixel lighting. */
    private static final RenderType FLESH = Types.flesh("inkhound");
    /** With a shader pack: the ordinary entity path, so the pack lights it using the _n and _s textures. */
    private static final RenderType PACK = Types.pack("inkhound", TEXTURE);

    /** The skeleton its animations are for. */
    static HoundMesh shape;
    private final HoundMesh mesh;

    public InkhoundRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.75f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/inkhound.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        shape = mesh;
        HdTexture.register(COLOR, TEXTURE);
        HdTexture.register(NORMAL, Halcyon.id("textures/entity/inkhound_n.png"));
        HdTexture.register(SURFACE, Halcyon.id("textures/entity/inkhound_s.png"));
    }

    @Override
    public void render(Inkhound hound, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(hound, dim);
        HoundAnimator animator = HoundAnimator.of(hound, mesh);
        animator.update(hound, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, hound.yBodyRotO, hound.yBodyRot)));
        mesh.skin(animator.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(ShaderPacks.active() || fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        for (int i = 0; i < 4; i++) mesh.draw(hound.isSevered(i) ? "stump_" + LEGS[i] : LEGS[i], out, light);
        Wounds.render(hound, partial, light, 3, bare -> {
            mesh.draw("body", bare, light);
            for (int i = 0; i < 4; i++) mesh.draw(LEGS[i], hound.isSevered(i) ? Wounds.gone(bare) : bare, light);
        });
        super.render(hound, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Inkhound hound) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Inkhound hound) {
        return TEXTURE;
    }

    static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon", () -> {}, () -> {});
        }

        static RenderType flesh(String name) {
            ResourceLocation normal = Halcyon.id("hd/" + name + "_n"), surface = Halcyon.id("hd/" + name + "_s");
            return RenderType.create("halcyon_flesh_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, false,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> fleshShader))
                            .setTextureState(new TextureStateShard(Halcyon.id("hd/" + name), false, false))
                            .setTexturingState(new TexturingStateShard("halcyon_flesh_" + name + "_maps", () -> {
                                RenderSystem.setShaderTexture(3, normal);
                                RenderSystem.setShaderTexture(4, surface);
                            }, () -> {}))
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType pack(String name, ResourceLocation texture) {
            return RenderType.create("halcyon_pack_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, false,
                    RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
