package com.halcyon.client;

import com.halcyon.client.blood.Wounds;
import com.halcyon.Halcyon;
import com.halcyon.entity.Viper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws the Viper with the Inkhound's shader: wet scales, thin skin that light comes through, and eyes that shine in the dark. */
public class ViperRenderer extends EntityRenderer<Viper> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/viper.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("viper"), PACK = InkhoundRenderer.Types.pack("viper", TEXTURE);
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();

    private final HoundMesh mesh;

    public ViperRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.6f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/viper.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/viper" + map), Halcyon.id("textures/entity/viper" + map + ".png"));
    }

    @Override
    public void render(Viper viper, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(viper, dim);
        ViperAnimator animator = ViperAnimator.of(viper, mesh);
        animator.update(viper, partial);
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT); // already turned: the body lies where it lies, whichever way the front looks
        SeeperRenderer.place(mesh.skinned(), stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), viper.isAlive() ? 13 : 0), LightTexture.sky(light))); // they find light where there is none
        Wounds.render(viper, partial, light, 3, bare -> mesh.draw("body", bare, light));
        super.render(viper, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Viper viper) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Viper viper) {
        return TEXTURE;
    }
}
