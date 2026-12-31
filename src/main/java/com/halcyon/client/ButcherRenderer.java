package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Butcher;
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

/** Draws the Nocturnal or the Reef, and whoever it is taking apart, until the pieces are on the floor. */
public class ButcherRenderer<T extends Butcher> extends EntityRenderer<T> {
    private final ResourceLocation texture;
    private final RenderType flesh, pack;
    protected final HoundMesh mesh;

    public ButcherRenderer(EntityRendererProvider.Context context, String name, float shadow) {
        super(context);
        shadowRadius = shadow;
        texture = Halcyon.id("textures/entity/" + name + ".png");
        flesh = InkhoundRenderer.Types.flesh(name);
        pack = InkhoundRenderer.Types.pack(name, texture);
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/" + name + ".hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    @Override
    public void render(T b, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        ButcherAnimator animator = ButcherAnimator.of(b, mesh);
        animator.update(b, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, b.yBodyRotO, b.yBodyRot)));
        mesh.skin(animator.pose, stack.last().pose(), stack.last().normal());
        stack.popPose();
        VertexConsumer out = buffers.getBuffer(type());
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), b.isAlive() ? 14 : 0), LightTexture.sky(light)));
        Wounds.render(b, partial, light, 3, bare -> mesh.draw("body", bare, light));
        if (b.state() == Butcher.State.KILL && b.tearing() != null) Torn.draw(b.victim(), b, b.getPosition(partial), partial, stack, buffers);
        super.render(b, yaw, partial, stack, buffers, light);
    }

    /** What the body is drawn with. */
    protected final RenderType type() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : flesh;
    }

    @Override
    protected boolean shouldShowName(T b) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(T b) {
        return texture;
    }
}
