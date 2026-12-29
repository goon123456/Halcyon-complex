package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Ending.Kind;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Draws someone's body the way LastMoments has it: their own skin, and as much of what is under it as there is to see. */
public class EndingRenderer extends EntityRenderer<Ending> {
    static HoundMesh bones;
    private static HoundMesh flayed, stump;
    private static HoundPose stumpPose;
    static ShaderInstance hideShader, meltShader;
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    private static final Hide[] HIDES = new Hide[2];
    private static final RenderType BONES = InkhoundRenderer.Types.flesh("bones"), STUMP = InkhoundRenderer.Types.flesh("stump"), FLAYED = Types.melt();
    private static final RenderType BONES_PACK = InkhoundRenderer.Types.pack("bones", texture("bones")), STUMP_PACK = InkhoundRenderer.Types.pack("stump", texture("stump")), FLAYED_PACK = InkhoundRenderer.Types.pack("flayed", texture("flayed"));

    private static ResourceLocation texture(String name) {
        return Halcyon.id("textures/entity/" + name + ".png");
    }

    public EndingRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.4f;
        try {
            bones = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/bones.hmdl"));
            flayed = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/flayed.hmdl"));
            stump = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/stump.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        flayed.part((a, b) -> {
            boolean arms = Math.abs(a.x) > Hide.U * 4 && a.y < Hide.U * 8, other = Math.abs(b.x) > Hide.U * 4 && b.y < Hide.U * 8; // hands were sculpted resting on the hips, and legs on each other
            return arms != other && Math.min(a.y, b.y) < 0.24f || !arms && !other && Math.max(a.y, b.y) < -Hide.U * 4 && a.x * b.x < 0;
        });
        stumpPose = new HoundPose(stump);
        HIDES[0] = HIDES[1] = null;
        for (String name : new String[] {"bones", "flayed", "stump"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), texture(name + map));
    }

    @Override
    public void render(Ending ending, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (ending.owner() == null || ending.clock < 0) return;
        LastMoments.Scene scene = LastMoments.of(ending);
        float t = scene.time(partial);
        light = LastMoments.light(ending, light);
        HoundPose pose = scene.pose(partial);
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(ending.owner());
        PlayerSkin skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(ending.owner());
        int slim = skin.model() == PlayerSkin.Model.SLIM ? 1 : 0;
        if (HIDES[slim] == null) HIDES[slim] = new Hide(slim == 1, bones);
        Hide hide = HIDES[slim];
        boolean pack = ShaderPacks.active() || hideShader == null || meltShader == null || InkhoundRenderer.fleshShader == null, melting = scene.kind == Kind.MELT, headless = LastMoments.ownEyes(scene, t);

        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-ending.getYRot()));
        Matrix4f view = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        boolean flaying = scene.kind == Kind.FLAY;
        if (flaying ? t < scene.kind.length : !melting || t < Ending.SKIN + 90) {
            hide.pressed = scene.kind == Kind.CRUSH ? LastMoments.Scene.crush(t) : 0;
            hide.skin(pose, bones);
            Hide.Look look = pack ? plain(scene.look(t, false)) : scene.look(t, false);
            if (melting) scene.run(hide.rest, hide.skinned, t, false);
            if (flaying) scene.peel(hide.rest, hide.skinned, t);
            SeeperRenderer.place(hide.skinned, view, normal);
            VertexConsumer out = pack ? cut(buffers.getBuffer(PACK.apply(skin.texture()))) : buffers.getBuffer(HIDE.apply(skin.texture()));
            for (var layer : new java.util.Map[] {hide.under, hide.over}) for (String part : Hide.PARTS)
                if (!headless || !part.equals("head")) hide.draw((int[]) layer.get(part), out, light, look);
            if (out instanceof Cut c) c.flush();
        }
        if (melting && t > Ending.SKIN && t < Ending.FLESH + 82 || flaying && t > Ending.SLIT) {
            flayed.skin(pose, HERE, UPRIGHT);
            if (melting) scene.run(flayed.made(), flayed.skinned(), t, true);
            SeeperRenderer.place(flayed.skinned(), view, normal);
            VertexConsumer out = pack ? cut(buffers.getBuffer(FLAYED_PACK)) : buffers.getBuffer(FLAYED);
            Hide.Look look = pack ? plain(scene.look(t, true)) : scene.look(t, true);
            for (String part : Hide.PARTS) if (!headless || !part.equals("head")) flayed.draw(part, out, light, look);
            if (out instanceof Cut c) c.flush();
        }
        if (melting && t > Ending.FLESH) {
            bones.skin(pose, view, normal);
            VertexConsumer out = buffers.getBuffer(pack ? BONES_PACK : BONES);
            for (String part : Hide.PARTS) if (!headless || !part.equals("head")) bones.draw(part, out, light);
        }
        for (LastMoments.Stump s : scene.stumps(t)) {
            int bone = bones.bone.get(s.bone());
            Quaternionf turn = pose.globalRotation[bone];
            stumpPose.globalRotation[0].set(turn).mul(s.turn());
            stumpPose.globalPosition[0].set(s.at()).sub(bones.rest[bone]).rotate(turn).add(pose.globalPosition[bone]);
            stump.skin(stumpPose, view, normal);
            stump.draw("all", buffers.getBuffer(pack ? STUMP_PACK : STUMP), light);
        }
        stack.popPose();
        super.render(ending, yaw, partial, stack, buffers, light);
    }

    /** With a shader pack there is only the ordinary look, so what is going goes a triangle at a time. */
    private static Hide.Look plain(Hide.Look look) {
        return new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                float going = (look.color(x, y, z) >>> 24) / 255f;
                double n = Math.sin(Math.floor(x * 30) * 12.99 + Math.floor(y * 30) * 78.23 + Math.floor(z * 30) * 37.72) * 43758.5;
                return going > 0.15 + 0.85 * (n - Math.floor(n)) ? 0 : 0xFFFFFFFF;
            }

            @Override
            public int mark(float x, float y, float z) {
                return OverlayTexture.NO_OVERLAY;
            }
        };
    }

    private static VertexConsumer cut(VertexConsumer out) {
        return new Cut(out);
    }

    /** Leaves out every triangle that has a corner with no colour. */
    private static final class Cut implements VertexConsumer {
        private final VertexConsumer out;
        private final float[][] at = new float[3][8];
        private final int[][] how = new int[3][3];
        private int n;

        Cut(VertexConsumer out) {
            this.out = out;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            at[n] = new float[] {x, y, z, u, v, nx, ny, nz};
            how[n] = new int[] {color, overlay, light};
            if (++n == 3) flush();
        }

        void flush() {
            if (n == 3 && how[0][0] != 0 && how[1][0] != 0 && how[2][0] != 0)
                for (int i = 0; i < 3; i++) out.addVertex(at[i][0], at[i][1], at[i][2], how[i][0], at[i][3], at[i][4], how[i][1], how[i][2], at[i][5], at[i][6], at[i][7]);
            n = 0;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv(float u, float v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv1(int u, int v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv2(int u, int v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setNormal(float x, float y, float z) { throw new UnsupportedOperationException(); }
    }

    @Override
    protected boolean shouldShowName(Ending ending) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Ending ending) {
        return texture("bones");
    }

    private static final Function<ResourceLocation, RenderType> HIDE = Util.memoize(Types::hide), PACK = Util.memoize(Types::pack);

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_ending", () -> {}, () -> {});
        }

        private static RenderType make(String name, RenderType.CompositeState state) {
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 20, true, false, state);
        }

        static RenderType hide(ResourceLocation skin) {
            return make("halcyon_hide", RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> hideShader)).setTextureState(new TextureStateShard(skin, false, false))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).createCompositeState(true));
        }

        static RenderType pack(ResourceLocation skin) {
            return make("halcyon_hide_pack", RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER).setTextureState(new TextureStateShard(skin, false, false))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType melt() {
            return make("halcyon_melt", RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> meltShader)).setTextureState(new TextureStateShard(Halcyon.id("hd/flayed"), false, false))
                    .setTexturingState(new TexturingStateShard("halcyon_melt_maps", () -> {
                        RenderSystem.setShaderTexture(3, Halcyon.id("hd/flayed_n"));
                        RenderSystem.setShaderTexture(4, Halcyon.id("hd/flayed_s"));
                    }, () -> {}))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).createCompositeState(true));
        }
    }
}
