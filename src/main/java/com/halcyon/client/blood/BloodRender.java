package com.halcyon.client.blood;

import com.halcyon.Halcyon;
import com.halcyon.client.ShaderPacks;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Draws everything red. One draw call, after the world and its creatures and before water and glass. */
final class BloodRender {
    static final ResourceLocation MAPS = Halcyon.id("hd/blood"), PACK_COLOR = Halcyon.id("textures/blood/blood_pack.png");
    static ShaderInstance shader;
    private static RenderTarget behind;
    private static boolean pack;
    private static Vec3 camera;

    private BloodRender() {}

    /** Mode 0 is a film, 1 an open wound, 2 mist. Kind 0 is blood, 1 is lacquer. */
    static int color(int mode, float kind, float wet, float spread, float opacity) {
        if (pack) {
            if (kind > 1.5f) return FastColor.ARGB32.color((int) (Mth.clamp(opacity * Mth.clamp(spread * 1.2f, 0, 1), 0, 1) * 200), 190, 170, 60);
            float dry = 1 - 0.55f * (1 - wet), red = Mth.lerp(kind, dry, 0.10f);
            float show = mode == 2 ? opacity * 0.6f : opacity * Mth.clamp(spread * 1.2f, 0, 1);
            return FastColor.ARGB32.color((int) (show * 255), (int) (red * 255), (int) (red * 255), (int) (red * 255));
        }
        if (kind > 1.5f) { // the fourth mode: bile, which is always a film
            mode = 3;
            kind = 0;
        }
        return FastColor.ARGB32.color((int) (Mth.clamp(opacity, 0, 1) * 255), mode * 85 + (int) (kind * 80), (int) (Mth.clamp(wet, 0, 1) * 255), (int) (Mth.clamp(spread, 0, 1) * 255));
    }

    static void render(RenderLevelStageEvent event) {
        if (BloodSim.decals.isEmpty() && BloodSim.drops.isEmpty() && BloodSim.mists.isEmpty() && Wounds.frame.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        pack = ShaderPacks.active() || shader == null;
        camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        int life = BloodConfig.MINUTES.get() * 1200;
        for (int pass = 0; pass < 2; pass++) for (Decal d : BloodSim.decals) { // puddles last: they cover the drops that fell before them
            if (d.delay > 0 || (d.form == Decal.Form.POOL) != (pass == 1)) continue;
            double r = d.radius, far = d.at.distanceToSqr(camera), see = r < 0.1 ? 28 : 72;
            if (far > see * see || !event.getFrustum().isVisible(new AABB(d.at, d.at).inflate(r + 0.1))) continue;
            int color = color(0, d.kind, d.wet(), d.spread(partial), d.opacity * Mth.clamp((life - d.age) / 400f, 0, 1));
            int extra = pack ? OverlayTexture.NO_OVERLAY : d.lightDir;
            float x = (float) (d.at.x - camera.x), y = (float) (d.at.y - camera.y), z = (float) (d.at.z - camera.z);
            for (int i = 0, o = 0; i < d.light.length; i++, o += 8)
                out.addVertex(x + d.vertex[o], y + d.vertex[o + 1], z + d.vertex[o + 2], color, d.vertex[o + 3], d.vertex[o + 4], extra, d.light[i], d.vertex[o + 5], d.vertex[o + 6], d.vertex[o + 7]);
        }
        for (Wounds.Placed w : Wounds.frame) {
            int color = w.color(partial), extra = pack ? OverlayTexture.NO_OVERLAY : w.lightDir();
            float[] v = w.vertex();
            for (int o = 0; o < v.length; o += 8) out.addVertex(v[o], v[o + 1], v[o + 2], color, v[o + 3], v[o + 4], extra, w.light(), v[o + 5], v[o + 6], v[o + 7]);
        }
        for (BloodSim.Drop d : BloodSim.drops) if (d.age > 0) drop(out, mc, d, partial);
        for (BloodSim.Mist m : BloodSim.mists) mist(out, mc, m, partial);
        Wounds.frame.clear();
        MeshData mesh = out.build();
        if (mesh == null) return;
        if (!pack) copyScene(mc.getMainRenderTarget());
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        if (!pack) shader.safeGetUniform("Reflections").set(BloodConfig.REFLECTIONS.get() ? 1f : 0f);
        (pack ? Types.PACK : Types.FILM).draw(mesh);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** A falling drop, drawn out along the way it moves in the time the shutter is open. */
    private static void drop(BufferBuilder out, Minecraft mc, BloodSim.Drop d, float partial) {
        Vec3 at = d.was.lerp(d.at, partial).subtract(camera), move = d.at.subtract(d.was), view = at.normalize();
        double speed = move.length(), wide = d.size * (d.strand ? 2.6 : 1.5), lengthy = d.strand ? Math.max(wide, speed * 0.55) : wide + speed * 0.32;
        Vec3 along = speed < 1e-4 ? new Vec3(0, -1, 0) : move.normalize();
        Vec3 side = along.cross(view);
        if (side.lengthSqr() < 1e-6) return;
        side = side.normalize();
        int light = Decal.smooth(mc.level, d.at.x, d.at.y, d.at.z);
        quad(out, d.cell, at, along.scale(lengthy), side.scale(wide * (d.strand ? 1 : 2.0)), view.scale(-1), color(0, d.kind, 1, 1, 1), light);
    }

    private static void mist(BufferBuilder out, Minecraft mc, BloodSim.Mist m, float partial) {
        float t = (m.age + partial) / m.life;
        if (t >= 1) return;
        Vec3 at = m.was.lerp(m.at, partial).subtract(camera), view = at.normalize();
        Vec3 a = Decal.any(view), b = view.cross(a);
        double c = Math.cos(m.spin + t * 0.3), s = Math.sin(m.spin + t * 0.3), size = m.size * (1 + (m.grows - 1) * (1 - (1 - t) * (1 - t)));
        quad(out, m.cell, at, a.scale(c * size).add(b.scale(s * size)), b.scale(c * size).subtract(a.scale(s * size)), view.scale(-1),
                color(2, m.kind, 1, 1, m.opacity * (1 - t) * (1 - t)), Decal.smooth(mc.level, m.at.x, m.at.y, m.at.z));
    }

    private static void quad(BufferBuilder out, Atlas cell, Vec3 at, Vec3 u, Vec3 v, Vec3 n, int color, int light) {
        int extra = pack ? OverlayTexture.NO_OVERLAY : Decal.pack(0, 1, 0);
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? -1 : 1, b = i < 2 ? -1 : 1;
            Vec3 p = at.add(u.scale(a)).add(v.scale(b));
            out.addVertex((float) p.x, (float) p.y, (float) p.z, color, cell.u(a), cell.v(b), extra, light, (float) n.x, (float) n.y, (float) n.z);
        }
    }

    /** What is on the screen so far, for the blood to reflect. */
    private static void copyScene(RenderTarget main) {
        if (behind == null) {
            behind = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) behind.enableStencil();
            behind.setFilterMode(9729);
        } else if (behind.width != main.width || behind.height != main.height) {
            behind.resize(main.width, main.height, Minecraft.ON_OSX);
            behind.setFilterMode(9729);
        }
        GlStateManager._glBindFramebuffer(36008, main.frameBufferId);
        GlStateManager._glBindFramebuffer(36009, behind.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, 16384 | 256, 9728);
        main.bindWrite(false);
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_blood", () -> {}, () -> {});
        }

        private static final TransparencyStateShard OVER = new TransparencyStateShard("halcyon_over", () -> {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        }, () -> {
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        });

        static final RenderType FILM = RenderType.create("halcyon_blood", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 18, false, false,
                RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> shader)).setTextureState(new TextureStateShard(MAPS, false, false))
                        .setTexturingState(new TexturingStateShard("halcyon_scene", () -> {
                            RenderSystem.setShaderTexture(3, behind.getColorTextureId());
                            RenderSystem.setShaderTexture(4, behind.getDepthTextureId());
                        }, () -> {}))
                        .setTransparencyState(OVER).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setLayeringState(POLYGON_OFFSET_LAYERING).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        static final RenderType PACK = RenderType.create("halcyon_blood_pack", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 18, false, false,
                RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(PACK_COLOR, true, true))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                        .setLayeringState(POLYGON_OFFSET_LAYERING).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }
}
