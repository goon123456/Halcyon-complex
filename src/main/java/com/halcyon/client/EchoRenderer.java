package com.halcyon.client;

import com.halcyon.client.blood.Wounds;
import com.halcyon.Halcyon;
import com.halcyon.entity.Echo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws the Echo with the Moth's shader: skin, a thin wet mane, finger bones, and wings that light comes through. */
public class EchoRenderer extends EntityRenderer<Echo> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/echo.png");
    private static final float HAIR = 0.055f;
    private static final RenderType BODY = MothRenderer.Types.velvet("echo"), WING = MothRenderer.Types.velvet("echo_wing");
    private static final RenderType BODY_PACK = MothRenderer.Types.pack(TEXTURE), WING_PACK = MothRenderer.Types.pack(Halcyon.id("textures/entity/echo_wing.png"));
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();

    private final HoundMesh mesh;
    private final float[] shell, widths;

    public EchoRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.7f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/echo.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        shell = new float[mesh.skinned().length];
        HoundPose rest = new HoundPose(mesh);
        rest.solve();
        mesh.skin(rest, HERE, UPRIGHT);
        widths = EchoAnimator.widths(mesh, mesh.skinned());
        for (String name : new String[] {"echo", "echo_wing"})
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    @Override
    public void render(Echo echo, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(echo, dim);
        EchoAnimator animator = EchoAnimator.of(echo, mesh);
        animator.update(echo, partial);
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT);
        float[] v = mesh.skinned();
        animator.stretch(v, widths);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, echo.yBodyRotO, echo.yBodyRot)));
        SeeperRenderer.place(v, stack.last().pose(), stack.last().normal());
        stack.popPose();

        if (ShaderPacks.plain() || MothRenderer.velvetShader == null) {
            mesh.draw("body", buffers.getBuffer(BODY_PACK), light);
            VertexConsumer out = buffers.getBuffer(WING_PACK);
            for (String part : new String[] {"strut", "wing_l", "wing_r"}) mesh.draw(part, out, light);
        } else {
            // Red: height in the hair. Green: 1 for bare wet skin, or how torn a wing is. Blue: all of it is there. Alpha: below half for wings.
            VertexConsumer out = buffers.getBuffer(BODY);
            mesh.draw("body", out, light, 0xFF00FFFF);
            double d = entityRenderDispatcher.distanceToSqr(echo);
            int shells = d < 5 * 5 ? 12 : d < 12 * 12 ? 8 : d < 26 * 26 ? 4 : 0;
            int[] fur = mesh.groups.get("fur");
            for (int i = 1; i <= shells; i++) {
                float h = i / (float) shells;
                for (int k : fur) {
                    int s = k * 6;
                    shell[s] = v[s] + v[s + 3] * HAIR * h;
                    shell[s + 1] = v[s + 1] + v[s + 4] * HAIR * h - HAIR * 0.75f * h * h; // it lies flat, it is wet
                    shell[s + 2] = v[s + 2] + v[s + 5] * HAIR * h;
                    System.arraycopy(v, s + 3, shell, s + 3, 3);
                }
                mesh.draw("fur", shell, out, light, 0xFF00FFFF | (int) (255 * h) << 16);
            }
            float torn = echo.tornWings();
            out = buffers.getBuffer(WING);
            mesh.draw("strut", out, light, 0x400000FF);
            mesh.draw("wing_l", out, light, 0x400000FF | (int) (255 * torn) << 8);
            mesh.draw("wing_r", out, light, 0x400000FF | (int) (255 * Math.min(1, torn + 0.07f)) << 8); // no two alike
        }
        Wounds.render(echo, partial, light, 3, ShaderPacks.plain() ? 0.003f : HAIR * 0.75f, bare -> mesh.draw("body", bare, light));
        super.render(echo, yaw, partial, stack, buffers, light);
    }

    @Override
    protected boolean shouldShowName(Echo echo) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Echo echo) {
        return TEXTURE;
    }
}
