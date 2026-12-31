package com.halcyon.client;

import com.halcyon.Halcyon;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Something alive in a skin that is too thin for it: a second mesh on the same bones, with a few of them that only push it out. */
final class Membrane {
    static ShaderInstance shader;
    private final HoundMesh mesh;
    private final RenderType thin, pack;

    Membrane(EntityRendererProvider.Context context, String name) {
        ResourceLocation texture = Halcyon.id("textures/entity/" + name + ".png");
        thin = Types.thin(name);
        pack = InkhoundRenderer.Types.pack(name, texture);
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/" + name + ".hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    /** Moves w1, w2 and so on away from the middle, each when it likes. After solve(). */
    static void push(HoundMesh mesh, HoundPose pose, float time, float far, float seed) {
        for (int i = 1; mesh.bone.containsKey("w" + i); i++) {
            int bone = mesh.bone.get("w" + i), parent = mesh.parent[bone];
            float wave = Mth.sin(time * (0.045f + 0.011f * i) + seed + i * 2.1f), k = Math.max(0, wave) * Math.max(0, wave) * (0.75f + 0.25f * Mth.sin(time * 0.5f + i));
            Vector3f out = new Vector3f(mesh.rest[bone]).sub(mesh.rest[parent]);
            out.z *= 0.25f; // mostly to the sides
            out.normalize(far * k).rotate(pose.globalRotation[parent]);
            pose.globalPosition[bone].add(out);
        }
    }

    void draw(HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        mesh.skin(pose, at.pose(), at.normal());
        mesh.draw("belly", buffers.getBuffer(ShaderPacks.plain() || shader == null ? pack : thin), light);
    }

    /** For one that has several of them, each its own group: once skinned, any can be drawn. */
    void skin(HoundPose pose, PoseStack.Pose at) {
        mesh.skin(pose, at.pose(), at.normal());
    }

    void draw(String group, MultiBufferSource buffers, int light) {
        mesh.draw(group, buffers.getBuffer(ShaderPacks.plain() || shader == null ? pack : thin), light);
    }

    /** The same again, with something else over it. */
    void draw(String group, RenderType over, MultiBufferSource buffers, int light, int color) {
        mesh.draw(group, buffers.getBuffer(over), light, color);
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_membrane", () -> {}, () -> {});
        }

        static RenderType thin(String name) {
            return RenderType.create("halcyon_membrane_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, true,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> shader))
                            .setTextureState(new TextureStateShard(Halcyon.id("hd/" + name), false, false))
                            .setTexturingState(new TexturingStateShard("halcyon_membrane_maps_" + name, () -> {
                                RenderSystem.setShaderTexture(3, Halcyon.id("hd/" + name + "_n"));
                                RenderSystem.setShaderTexture(4, Halcyon.id("hd/" + name + "_s"));
                            }, () -> {}))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
