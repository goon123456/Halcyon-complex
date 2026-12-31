package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Cast;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Tearing;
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
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The Cast, over it the thick iron for as long as that is whole, and over both what shines out of the cracks, as strongly as it is hot.
 * What it pours out is drawn here too: a rope of metal from its mouth to wherever it comes down.
 */
public class CastRenderer extends ButcherRenderer<Cast> {
    private static final RenderType SHELL = InkhoundRenderer.Types.flesh("cast_shell"), SHELL_PACK = InkhoundRenderer.Types.pack("cast_shell", Halcyon.id("textures/entity/cast_shell.png"));
    private static final RenderType GLOW = Types.glow("cast"), SHELL_GLOW = Types.glow("cast_shell"), MOLTEN = Types.molten();
    /** The middle of its mouth, before anything moves. */
    private static final Vector3f MOUTH = new Vector3f(-0.045f, 2.045f, 0.40f);
    private final HoundMesh shell;

    public CastRenderer(EntityRendererProvider.Context context) {
        super(context, "cast", 0.95f);
        try {
            shell = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/cast_shell.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s", "_e"}) HdTexture.register(Halcyon.id("hd/cast_shell" + map), Halcyon.id("textures/entity/cast_shell" + map + ".png"));
        HdTexture.register(Halcyon.id("hd/cast_e"), Halcyon.id("textures/entity/cast_e.png"));
    }

    @Override
    public void render(Cast cast, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(cast, yaw, partial, stack, buffers, light);
        if (!(cast.clientAnimation instanceof ButcherAnimator animator)) return;
        float heat = cast.heat(partial), beat = 1 + 0.10f * Mth.sin((cast.tickCount + partial) * 0.21f) * heat;
        int glow = glow(heat * beat);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, cast.yBodyRotO, cast.yBodyRot)));
        PoseStack.Pose at = stack.last();
        if (cast.shelled()) {
            shell.skin(animator.pose, at.pose(), at.normal());
            shell.draw("shell", buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? SHELL_PACK : SHELL), light);
            shell.draw("shell", buffers.getBuffer(SHELL_GLOW), LightTexture.FULL_BRIGHT, glow);
        }
        mesh.draw("body", buffers.getBuffer(GLOW), LightTexture.FULL_BRIGHT, glow);
        pour(cast, animator, partial, at, buffers);
        stack.popPose();
    }

    /** Red first, then orange, and close to white only at the worst of it. */
    private static int glow(float heat) {
        float h = Mth.clamp(heat, 0, 1);
        return 0xFF000000 | (int) (255 * Math.pow(h, 0.75)) << 16 | (int) (255 * Math.pow(h, 1.25)) << 8 | (int) (255 * Math.pow(h, 1.8));
    }

    private static Vector3f mouth(HoundPose pose, HoundMesh mesh) {
        int jaw = mesh.bone.get("jaw");
        return new Vector3f(MOUTH).sub(mesh.rest[jaw]).rotate(pose.globalRotation[jaw]).add(pose.globalPosition[jaw]);
    }

    private void pour(Cast cast, ButcherAnimator animator, float partial, PoseStack.Pose at, MultiBufferSource buffers) {
        if (cast.state() == Butcher.State.INHALE) {
            float t = Math.max(0, cast.clientStateAge - 1 + partial);
            if (t < Cast.POUR_FROM - 2 || t > Cast.POUR_TO + 8) return;
            Vec3 to = Cast.lands(Math.min(t, Cast.POUR_TO));
            rope(mouth(animator.pose, mesh), new Vector3f((float) to.x, 0.03f, (float) to.z), Tearing.ramp(t, Cast.POUR_FROM - 2, Cast.POUR_FROM + 5), Tearing.ramp(t, Cast.POUR_TO, Cast.POUR_TO + 8), 1, t, at, buffers);
        } else if (cast.state() == Butcher.State.KILL) {
            LastMoments.Scene scene = LastMoments.with(cast);
            if (scene == null) return;
            float t = scene.time(partial);
            if (t < Ending.POURS - 3 || t > Ending.STOPS + 6) return;
            rope(mouth(animator.pose, mesh), new Vector3f(0, 1.60f, (float) Ending.UNDER_IT + 0.02f), Tearing.ramp(t, Ending.POURS - 3, Ending.POURS + 1), Tearing.ramp(t, Ending.STOPS, Ending.STOPS + 6), 0.50f, t, at, buffers);
        }
    }

    /** From one place to another, falling. out: how far it has come; gone: how much of its beginning has gone by already. */
    private static void rope(Vector3f from, Vector3f to, float out, float gone, float thick, float t, PoseStack.Pose at, MultiBufferSource buffers) {
        VertexConsumer v = buffers.getBuffer(MOLTEN);
        int rings = 26, sides = 9;
        Vector3f[][] all = new Vector3f[rings + 1][sides];
        float[] warm = new float[rings + 1];
        Vector3f way = new Vector3f(to).sub(from);
        float yaw = (float) Mth.atan2(way.x, way.z), side = Mth.cos(yaw), ahead = -Mth.sin(yaw);
        for (int i = 0; i <= rings; i++) {
            float s = Mth.lerp(i / (float) rings, gone, Math.max(out, gone + 0.001f)), drop = 0.18f * s + 0.82f * s * s;
            float slope = (float) Mth.atan2(way.y * (0.18f + 1.64f * s), Math.hypot(way.x, way.z)), r = thick * (0.050f + 0.030f * s + 0.016f * Mth.sin(s * 21 - t * 1.9f) + 0.010f * Mth.sin(s * 47 - t * 3.1f)) * (i == rings ? out < 1 ? 0.3f : 1.7f : 1) * (i == 0 && gone > 0 ? 0.2f : 1);
            warm[i] = 0.94f - 0.20f * s + 0.10f * Mth.sin(s * 33 - t * 2.3f);
            for (int k = 0; k < sides; k++) {
                float a = k * Mth.TWO_PI / sides, across = Mth.cos(a) * r * (1 + 0.25f * Mth.sin(a * 3 + s * 9 - t)), up = Mth.sin(a) * r;
                // up is what is square to the way it goes
                float flat = -Mth.sin(slope) * up;
                all[i][k] = new Vector3f(from.x + way.x * s + side * across + Mth.sin(yaw) * flat + 0.012f * Mth.sin(s * 13 + t * 0.9f), from.y + way.y * drop + Mth.cos(slope) * up, from.z + way.z * s + ahead * across + Mth.cos(yaw) * flat);
            }
        }
        for (int i = 0; i < rings; i++) for (int k = 0; k < sides; k++) {
            int n = (k + 1) % sides;
            corner(v, at, all[i][k], warm[i]);
            corner(v, at, all[i][n], warm[i]);
            corner(v, at, all[i + 1][n], warm[i + 1]);
            corner(v, at, all[i][k], warm[i]);
            corner(v, at, all[i + 1][n], warm[i + 1]);
            corner(v, at, all[i + 1][k], warm[i + 1]);
        }
    }

    private static void corner(VertexConsumer v, PoseStack.Pose at, Vector3f p, float warm) {
        v.addVertex(at, p.x, p.y, p.z).setColor(1, Mth.clamp(warm * warm * 0.92f, 0, 1), Mth.clamp((float) Math.pow(warm, 5) * 0.55f, 0, 1), 1).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(at, 0, 1, 0);
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_cast", () -> {}, () -> {});
        }

        /** Added onto what is there already. */
        static RenderType glow(String name) {
            return RenderType.create("halcyon_glow_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, false, true,
                    RenderType.CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(Halcyon.id("hd/" + name + "_e"), false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY).setLayeringState(VIEW_OFFSET_Z_LAYERING).setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));
        }

        static RenderType molten() {
            return RenderType.create("halcyon_molten", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 16, false, false,
                    RenderType.CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(ResourceLocation.withDefaultNamespace("textures/misc/white.png"), false, false))
                            .setCullState(NO_CULL).createCompositeState(false));
        }
    }
}
