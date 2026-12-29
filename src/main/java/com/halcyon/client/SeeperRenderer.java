package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Seeper;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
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
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Draws the remains like any solid creature, then keeps the gel until every other solid thing is on screen,
 * so that the gel shader can bend and tint what is really behind it.
 */
public class SeeperRenderer extends EntityRenderer<Seeper> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/seeper.png");
    private static final ResourceLocation GEL_TEXTURE = Halcyon.id("textures/entity/seeper_gel.png");
    private static final ResourceLocation COLOR = Halcyon.id("hd/seeper"), NORMAL = Halcyon.id("hd/seeper_n"), SURFACE = Halcyon.id("hd/seeper_s");
    private static final ResourceLocation GEL_COLOR = Halcyon.id("hd/seeper_gel"), GEL_NORMAL = Halcyon.id("hd/seeper_gel_n");
    public static ShaderInstance gelShader;
    private static final RenderType CORE = Types.core(), CORE_PACK = Types.corePack(), GEL = Types.gel(), GEL_PACK = Types.gelPack(), GEL_WARM = Types.gelWarm();
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();

    /** Gel waiting to be drawn this frame. */
    private record Waiting(HoundMesh mesh, float[] vertices, int color, int light) {}
    private static final List<Waiting> WAITING = new ArrayList<>();
    private static RenderTarget behind;

    private final HoundMesh mesh;

    public SeeperRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.8f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/seeper.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        HdTexture.register(COLOR, TEXTURE);
        HdTexture.register(NORMAL, Halcyon.id("textures/entity/seeper_n.png"));
        HdTexture.register(SURFACE, Halcyon.id("textures/entity/seeper_s.png"));
        HdTexture.register(GEL_COLOR, GEL_TEXTURE);
        HdTexture.register(GEL_NORMAL, Halcyon.id("textures/entity/seeper_gel_n.png"));
    }

    @Override
    public void render(Seeper seeper, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int dim) {
        int light = LastMoments.light(seeper, dim);
        SeeperAnimator animator = SeeperAnimator.of(seeper, mesh);
        animator.update(seeper, partial);
        mesh.skin(animator.pose, HERE, UPRIGHT);
        float[] v = mesh.skinned();
        boolean[] done = new boolean[v.length / 6];
        animator.deform(v, mesh.groups.get("gel"), true, done);
        animator.deform(v, mesh.groups.get("core"), false, done);

        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, seeper.yBodyRotO, seeper.yBodyRot)));
        place(v, stack.last().pose(), stack.last().normal());
        stack.popPose();

        boolean around = (LastMoments.inGel() || Senses.heldBy(seeper) && distance(seeper) < 1.3) && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (around) light = LightTexture.pack(Math.max(11, LightTexture.block(light)), LightTexture.sky(light)); // so you can see who else is in here
        boolean pack = ShaderPacks.plain() || gelShader == null || InkhoundRenderer.fleshShader == null;
        if (animator.body > 0.35f) mesh.draw("core", buffers.getBuffer(pack ? CORE_PACK : CORE), light);
        // Red carries how thick the gel is, alpha how much of it is left.
        int alpha = (int) (255 * animator.body), thick = (int) (255 * Mth.lerp(animator.flat, 1f, 0.22f));
        if (!around) {
            if (Goggles.thermal()) mesh.draw("gel", buffers.getBuffer(GEL_WARM), light);
            else if (pack) mesh.draw("gel", buffers.getBuffer(GEL_PACK), light, alpha << 24 | 0xFFFFFF);
            else WAITING.add(new Waiting(mesh, v.clone(), alpha << 24 | thick << 16 | 0xFFFF, light));
        }
        super.render(seeper, yaw, partial, stack, buffers, light);
    }

    /** From the camera, along the floor. */
    private double distance(Seeper seeper) {
        return entityRenderDispatcher.camera.getPosition().subtract(seeper.position()).horizontalDistance();
    }

    static void place(float[] v, Matrix4f m, Matrix3f n) {
        Vector3f p = new Vector3f();
        for (int i = 0; i < v.length; i += 6) {
            m.transformPosition(p.set(v[i], v[i + 1], v[i + 2]));
            v[i] = p.x;
            v[i + 1] = p.y;
            v[i + 2] = p.z;
            n.transform(p.set(v[i + 3], v[i + 4], v[i + 5]));
            v[i + 3] = p.x;
            v[i + 4] = p.y;
            v[i + 5] = p.z;
        }
    }

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || WAITING.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endLastBatch();
        copyScreen();
        VertexConsumer out = buffers.getBuffer(GEL);
        for (Waiting w : WAITING) w.mesh.draw("gel", w.vertices, out, w.light, w.color);
        buffers.endBatch(GEL);
        WAITING.clear();
    }

    /** For shaders that paint in what is behind: samplers 5 and 6, colour and depth. */
    static void bindBehind() {
        RenderSystem.setShaderTexture(5, behind.getColorTextureId());
        RenderSystem.setShaderTexture(6, behind.getDepthTextureId());
    }

    static void copyScreen() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (behind == null) {
            behind = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            behind.setFilterMode(GL11.GL_LINEAR);
        }
        if (main.isStencilEnabled() && !behind.isStencilEnabled()) behind.enableStencil();
        if (behind.width != main.width || behind.height != main.height) behind.resize(main.width, main.height, Minecraft.ON_OSX);
        behind.copyDepthFrom(main);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, behind.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, behind.width, behind.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    @Override
    protected boolean shouldShowName(Seeper seeper) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Seeper seeper) {
        return TEXTURE;
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_seeper", () -> {}, () -> {});
        }

        private static RenderType make(String name, boolean sort, RenderType.CompositeState state) {
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 21, true, sort, state);
        }

        static RenderType core() {
            return make("halcyon_seeper_core", false, RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> InkhoundRenderer.fleshShader))
                    .setTextureState(new TextureStateShard(COLOR, false, false))
                    .setTexturingState(new TexturingStateShard("halcyon_seeper_maps", () -> {
                        RenderSystem.setShaderTexture(3, NORMAL);
                        RenderSystem.setShaderTexture(4, SURFACE);
                    }, () -> {}))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType corePack() {
            return make("halcyon_seeper_core_pack", false, RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new TextureStateShard(TEXTURE, false, false))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        /** Solid as far as the game is concerned: the shader paints in what is behind. */
        static RenderType gel() {
            return make("halcyon_seeper_gel", false, RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> gelShader))
                    .setTextureState(new TextureStateShard(GEL_COLOR, false, false))
                    .setTexturingState(new TexturingStateShard("halcyon_seeper_gel_maps", () -> {
                        RenderSystem.setShaderTexture(3, GEL_NORMAL);
                        bindBehind();
                    }, () -> {}))
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(false));
        }

        /** To thermal goggles it is one warm lump, and not see-through at all. */
        static RenderType gelWarm() {
            return make("halcyon_seeper_gel_warm", false, RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_SOLID_SHADER)
                    .setTextureState(new TextureStateShard(GEL_TEXTURE, false, false))
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType gelPack() {
            return make("halcyon_seeper_gel_pack", true, RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new TextureStateShard(GEL_TEXTURE, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }
    }
}
