package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Serpent;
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

/** Draws the Anaconda and the Gullet, and the shape of whoever is in them. */
public class SerpentRenderer<T extends Serpent> extends EntityRenderer<T> {
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    private final ResourceLocation texture;
    private final RenderType flesh, pack;
    private final HoundMesh mesh;

    public SerpentRenderer(EntityRendererProvider.Context context, String name) {
        super(context);
        texture = Halcyon.id("textures/entity/" + name + ".png");
        flesh = InkhoundRenderer.Types.flesh(name);
        pack = InkhoundRenderer.Types.pack(name, texture);
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/" + name + ".hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
        Gut.load(context.getResourceManager());
    }

    @Override
    public void render(T s, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(s, dim);
        SerpentAnimator animator = SerpentAnimator.of(s, mesh);
        animator.update(s, partial);
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT); // already turned: the body lies where it lies
        animator.swell(mesh.skinned());
        SeeperRenderer.place(mesh.skinned(), stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : flesh);
        mesh.draw("body", out, light);
        if (mesh.groups.containsKey("eyes")) mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), s.isAlive() ? 13 : 0), LightTexture.sky(light)));
        Wounds.render(s, partial, light, 3, bare -> mesh.draw("body", bare, light));
        super.render(s, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(T s) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(T s) {
        return texture;
    }
}
