package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Frost;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The Frost, and over it, for as long as it is whole, the ice, which is a second mesh on the same bones. */
public class FrostRenderer extends ButcherRenderer<Frost> {
    static ShaderInstance iceShader;
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/frost_ice.png");
    private static final RenderType ICE = Types.ice(), PACK = InkhoundRenderer.Types.pack("frost_ice", TEXTURE);
    private final HoundMesh ice;

    public FrostRenderer(EntityRendererProvider.Context context) {
        super(context, "frost", 0.7f);
        try {
            ice = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/frost_ice.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/frost_ice" + map), Halcyon.id("textures/entity/frost_ice" + map + ".png"));
    }

    @Override
    public void render(Frost frost, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(frost, yaw, partial, stack, buffers, light);
        if (!frost.crusted() || !(frost.clientAnimation instanceof ButcherAnimator animator)) return;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, frost.yBodyRotO, frost.yBodyRot)));
        ice.skin(animator.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        ice.draw("ice", buffers.getBuffer(ShaderPacks.plain() || iceShader == null ? PACK : ICE), light);
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_ice", () -> {}, () -> {});
        }

        static RenderType ice() {
            return RenderType.create("halcyon_ice", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, true,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> iceShader))
                            .setTextureState(new TextureStateShard(Halcyon.id("hd/frost_ice"), false, false))
                            .setTexturingState(new TexturingStateShard("halcyon_ice_maps", () -> {
                                RenderSystem.setShaderTexture(3, Halcyon.id("hd/frost_ice_n"));
                                RenderSystem.setShaderTexture(4, Halcyon.id("hd/frost_ice_s"));
                            }, () -> {}))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
