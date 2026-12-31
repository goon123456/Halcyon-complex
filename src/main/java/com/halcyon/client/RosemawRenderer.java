package com.halcyon.client;

import com.halcyon.client.blood.Wounds;
import com.halcyon.Halcyon;
import com.halcyon.entity.Rosemaw;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * With its own colour it is drawn like any solid creature. While any of it is hidden it waits, as the Seeper's gel does,
 * until everything behind it is on screen, so that its skin can be painted with that.
 */
public class RosemawRenderer extends EntityRenderer<Rosemaw> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/rosemaw.png");
    private static final ResourceLocation PETAL_TEXTURE = Halcyon.id("textures/entity/rosemaw_petal.png");
    public static ShaderInstance roseShader;
    private static final RenderType BODY = Types.rose("rosemaw", false), PETAL = Types.rose("rosemaw_petal", false);
    private static final RenderType BODY_HIDDEN = Types.rose("rosemaw", true), PETAL_HIDDEN = Types.rose("rosemaw_petal", true);
    private static final RenderType BODY_PACK = InkhoundRenderer.Types.pack("rosemaw", TEXTURE), PETAL_PACK = InkhoundRenderer.Types.pack("rosemaw_petal", PETAL_TEXTURE);
    private static final RenderType BODY_GHOST = Types.ghost("rosemaw", TEXTURE), PETAL_GHOST = Types.ghost("rosemaw_petal", PETAL_TEXTURE);
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();

    /** Drawn after everything solid this frame. */
    private record Waiting(HoundMesh mesh, float[] vertices, int color, int light) {}
    private static final List<Waiting> WAITING = new ArrayList<>();

    private final HoundMesh mesh;

    public RosemawRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.45f; // it can hide everything but this
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/rosemaw.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String name : new String[] {"rosemaw", "rosemaw_petal"})
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    @Override
    public void render(Rosemaw rose, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        RosemawAnimator animator = RosemawAnimator.of(rose, mesh);
        animator.update(rose, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, rose.yBodyRotO, rose.yBodyRot)));
        mesh.detail(stack.last().pose());
        mesh.skin(animator.pose, HERE, UPRIGHT);
        float[] v = mesh.skinned();
        SeeperRenderer.place(v, stack.last().pose(), stack.last().normal());
        stack.popPose();
        if (Senses.heldBy(rose)) light = LightTexture.pack(Math.max(9, LightTexture.block(light)), LightTexture.sky(light)); // light comes red through the petals

        float shown = animator.shown;
        if (ShaderPacks.plain() || roseShader == null) { // the pack lights it, and cannot be told what is behind it
            boolean ghost = shown < 0.98f;
            int color = ghost ? (int) (255 * Mth.lerp(shown, 0.03f + 0.10f * animator.shimmer, 1f)) << 24 | 0xFFFFFF : -1;
            draw(mesh, v, buffers.getBuffer(ghost ? BODY_GHOST : BODY_PACK), true, light, color);
            draw(mesh, v, buffers.getBuffer(ghost ? PETAL_GHOST : PETAL_PACK), false, light, color);
        } else {
            // Alpha: how much of its own colour it has. Red: how badly the rest bends what is behind it.
            int color = (int) (255 * shown) << 24 | (int) (255 * Mth.clamp(animator.shimmer, 0, 1)) << 16 | 0xFFFF;
            if (shown < 0.99f) WAITING.add(new Waiting(mesh, v.clone(), color, light));
            else {
                draw(mesh, v, buffers.getBuffer(BODY), true, light, -1);
                draw(mesh, v, buffers.getBuffer(PETAL), false, light, -1);
            }
        }
        int lit = light;
        if (shown >= 0.99f) Wounds.render(rose, partial, lit, 3, bare -> {
            draw(mesh, v, bare, true, lit, -1);
            draw(mesh, v, bare, false, lit, -1);
        });
        super.render(rose, yaw, partial, stack, buffers, light);
    }

    private static void draw(HoundMesh mesh, float[] v, VertexConsumer out, boolean body, int light, int color) {
        if (body) mesh.draw("body", v, out, light, color);
        else {
            mesh.draw("petals", v, out, light, color);
            mesh.draw("eyes", v, out, light, color);
        }
    }

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || WAITING.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endLastBatch();
        SeeperRenderer.copyScreen();
        for (boolean body : new boolean[] {true, false}) {
            RenderType type = body ? BODY_HIDDEN : PETAL_HIDDEN;
            VertexConsumer out = buffers.getBuffer(type);
            for (Waiting w : WAITING) draw(w.mesh, w.vertices, out, body, w.light, w.color);
            buffers.endBatch(type);
        }
        WAITING.clear();
    }

    @Override
    protected boolean shouldShowName(Rosemaw rose) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Rosemaw rose) {
        return TEXTURE;
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_rosemaw", () -> {}, () -> {});
        }

        private static RenderType make(String name, boolean sort, RenderType.CompositeState state) {
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, sort, state);
        }

        static RenderType rose(String name, boolean hidden) {
            ResourceLocation normal = Halcyon.id("hd/" + name + "_n"), surface = Halcyon.id("hd/" + name + "_s");
            String id = "halcyon_" + name + (hidden ? "_hidden" : "");
            return make(id, false, RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> roseShader))
                    .setTextureState(new TextureStateShard(Halcyon.id("hd/" + name), false, false))
                    .setTexturingState(new TexturingStateShard(id + "_maps", () -> {
                        RenderSystem.setShaderTexture(3, normal);
                        RenderSystem.setShaderTexture(4, surface);
                        if (hidden) SeeperRenderer.bindBehind();
                    }, () -> {}))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(!hidden));
        }

        static RenderType ghost(String name, ResourceLocation texture) {
            return make("halcyon_" + name + "_ghost", true, RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new TextureStateShard(texture, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
