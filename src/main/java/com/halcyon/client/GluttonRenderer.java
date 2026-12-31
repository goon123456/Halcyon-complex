package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.Wounds;
import com.halcyon.entity.Glutton;
import com.halcyon.entity.Swallower.State;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the Glutton, its tongue, and the shape of whoever is in its belly. */
public class GluttonRenderer extends EntityRenderer<Glutton> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/glutton.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("glutton"), PACK = InkhoundRenderer.Types.pack("glutton", TEXTURE);
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    private static final int RINGS = 30, ROUND = 10;
    private final HoundMesh mesh;

    public GluttonRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.95f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/glutton.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/glutton" + map), Halcyon.id("textures/entity/glutton" + map + ".png"));
    }

    @Override
    public void render(Glutton g, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(g, dim);
        GluttonAnimator animator = GluttonAnimator.of(g, mesh);
        animator.update(g, partial);
        float turned = Mth.rotLerp(partial, g.yBodyRotO, g.yBodyRot);
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT);
        animator.swell(mesh.skinned());
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-turned));
        SeeperRenderer.place(mesh.skinned(), stack.last().pose(), stack.last().normal());
        boolean pack = ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
        VertexConsumer out = buffers.getBuffer(pack ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), g.isAlive() ? 13 : 0), LightTexture.sky(light)));
        Wounds.render(g, partial, light, 3, bare -> mesh.draw("body", bare, light));
        face(animator, stack.last(), buffers, light);
        tongue(g, animator, partial, turned, stack.last(), buffers.getBuffer(pack ? Gut.PACK : Gut.FLESH), light);
        stack.popPose();
        super.render(g, yaw, partial, stack, buffers, light);
    }

    private int navel = -1;

    /** The last one it had, in its belly with the others, and coming through. */
    private void face(GluttonAnimator animator, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        if (animator.worn == null || animator.kept <= 0.02f) return;
        float[] rest = mesh.made(), v = mesh.skinned();
        if (navel < 0) {
            float best = 9;
            for (int i = 0; i < rest.length / 8; i++) {
                float d = Mth.square(rest[i * 8] - 0.06f) + Mth.square(rest[i * 8 + 1] - 0.98f) + (rest[i * 8 + 2] < 0.4f ? 9 : 0);
                if (d < best) {
                    best = d;
                    navel = i;
                }
            }
        }
        int i = navel * 6; // already where it is in the world, so back out of that
        Matrix4f back = new Matrix4f(at.pose()).invert();
        Vector3f p = back.transformPosition(new Vector3f(v[i], v[i + 1], v[i + 2]));
        float time = animator.time(), out = Mth.lerp(animator.kept, -0.30f, 0.0f) + 0.02f * Mth.sin(time * 0.31f);
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationYXZ(0.10f * Mth.sin(time * 0.17f), -0.10f + 0.12f * Mth.sin(time * 0.23f), 0.25f + 0.10f * Mth.sin(time * 0.11f));
        EndingRenderer.wear(animator.worn, "head", p.add(new Vector3f(0, -0.26f, out - 0.21f).rotate(turn)), turn, 1.0f, at, buffers, light);
    }

    /** As long as it has to be. It is skinned like the inside of its stomach, which is where it begins. */
    private void tongue(Glutton g, GluttonAnimator animator, float partial, float turned, PoseStack.Pose at, VertexConsumer out, int light) {
        Entity caught = g.state() == State.REEL ? g.caught() : null;
        float t = Math.max(0, g.clientStateAge - 1 + partial), far = GluttonAnimator.out(g.state(), t);
        if (caught == null && far < 0.02f) return;
        Vector3f a = animator.root(), b;
        if (caught != null) b = caught.getPosition(partial).add(0, 1.05, 0).subtract(g.getPosition(partial)).yRot(turned * Mth.DEG_TO_RAD).toVector3f();
        else b = new Vector3f(a).lerp(new Vector3f(0, 1.05f, 8.6f), far);
        float tight = caught != null ? 1 : far, length = a.distance(b);
        Vector3f[] line = new Vector3f[RINGS + 1];
        for (int i = 0; i <= RINGS; i++) {
            float u = i / (float) RINGS, belly = 4 * u * (1 - u);
            line[i] = new Vector3f(a).lerp(b, u).add(0.05f * length * 0.2f * belly * Mth.sin(t * 1.7f + u * 9), 0.10f * belly * Mth.sin(t * 2.1f + u * 7) - (1 - tight) * 0.4f * belly, 0);
        }
        Vector3f way = new Vector3f(b).sub(a).normalize(), side = new Vector3f(0, 1, 0).cross(way).normalize(), up = new Vector3f(way).cross(side);
        for (int i = 0; i < RINGS; i++) for (int k = 0; k < ROUND; k++)
            for (int[] c : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                int r = i + c[0], s = k + c[1];
                float u = r / (float) RINGS, angle = Mth.TWO_PI * s / ROUND, x = Mth.cos(angle), y = Mth.sin(angle);
                float thick = Mth.lerp(u, 0.085f, 0.055f) + 0.095f * (float) Math.exp(-Mth.square((u - 0.965f) / 0.035f)) * (u > 0.995f ? 0.2f : 1) + 0.008f * Mth.sin(u * length * 20);
                Vector3f n = new Vector3f(side).mul(x).add(up.x * y * 0.7f, up.y * y * 0.7f, up.z * y * 0.7f).normalize(), p = new Vector3f(n).mul(thick).add(line[r]);
                at.pose().transformPosition(p);
                at.normal().transform(n);
                out.addVertex(p.x, p.y, p.z, -1, 0.30f + 0.10f * Math.abs(s * 2f / ROUND - 1), 0.25f + 0.045f * u * length, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
            }
    }

    @Override
    protected boolean shouldShowName(Glutton g) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Glutton g) {
        return TEXTURE;
    }
}
