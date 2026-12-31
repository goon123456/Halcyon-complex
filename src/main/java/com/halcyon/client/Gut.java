package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Anaconda;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Gullet;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Swallower.State;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * What it is like in there. When the player is inside something, the world that was drawn is thrown away and the inside of its
 * stomach is drawn over it: walls that close and open, what stands at the bottom of it, and the player's own body on its back,
 * head down the gut and feet against the way out. The same place goes on being used for the first part of Ending.Kind.DIGEST.
 * It has a space of its own: the middle of it at the origin, up +Y, and the throat at +Z.
 */
public final class Gut {
    static final RenderType FLESH = InkhoundRenderer.Types.flesh("gut"), PACK = InkhoundRenderer.Types.pack("gut", Halcyon.id("textures/entity/gut.png"));
    static ShaderInstance acidShader;
    private static final RenderType ACID = Types.acid();
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    /** Where the middle of it is in the space of an Ending, and how flat it is lying. */
    static final float UP = 0.80f;
    static final float FLAT = 0.86f;
    private static HoundPose body;
    private static boolean in;
    private static int linger, sound;
    private static float yaw;
    /** From going in, or from going out, in ticks. */
    private static float age;

    private Gut() {}

    static void load(ResourceManager resources) {
        Digestion.load(resources);
        body = null;
    }

    @Nullable
    private static Swallower around() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.isAlive() && player.getVehicle() instanceof Swallower s ? s : null;
    }

    /** The player sees nothing but the inside of it. */
    static boolean here() {
        return Digestion.CROWD.walls != null && in && (LastMoments.inGut() || !LastMoments.dying() && Minecraft.getInstance().options.getCameraType().isFirstPerson());
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level != null) for (AbstractClientPlayer p : mc.level.players()) if (p.getVehicle() instanceof Swallower s && s.state().holding()) p.walkAnimation.update(1.5f, 1); // kicking
        LocalPlayer player = mc.player;
        if (player == null) {
            in = false;
            return;
        }
        Swallower s = around();
        boolean now = s != null && switch (s.state()) {
            case GULP -> s.clientStateAge >= 14;
            case DIGEST -> true;
            default -> false;
        } || LastMoments.inGut();
        if (now) linger = 10;
        else if (player.isDeadOrDying() && !LastMoments.dying() && linger-- > 0) now = true; // the Ending has not reached us yet
        age = now == in ? age + 1 : 0;
        in = now;
        if (s != null) { // it goes in head first, and there is not much to look at but the way out
            boolean down = s.state() == State.JAWS || s.state() == State.GULP && !in;
            Vec3 to = down ? s.down().yRot(-s.yBodyRot * Mth.DEG_TO_RAD) : Vec3.directionFromRotation(-6, s.yBodyRot + 180);
            float rate = down ? 0.22f : 0.07f;
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * rate);
            player.setXRot(Mth.lerp(rate, player.getXRot(), Mth.clamp((float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG), -20, 50)));
            yaw = s.yBodyRot + 180;
        }
        if (!in) sound = 0;
        else if (--sound <= 0) {
            sound = 74;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.STOMACH_INSIDE.get(), 1f, 1f));
        }
    }

    /** Its hearts are no business of theirs. */
    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.VEHICLE_HEALTH) || Minecraft.getInstance().player == null) return;
        net.minecraft.world.entity.Entity holder = Minecraft.getInstance().player.getVehicle(); // to the game, whatever holds you is something you ride, with its health in rows of hearts over the prompt
        if (around() != null || holder != null && net.minecraft.world.entity.EntityType.getKey(holder.getType()).getNamespace().equals(com.halcyon.Halcyon.MODID)) event.setCanceled(true);
    }

    static void onHand(RenderHandEvent event) {
        if (in || around() != null) event.setCanceled(true);
    }

    /** Dark for a moment, on the way in and on the way out. */
    static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (LastMoments.dying() || !mc.options.getCameraType().isFirstPerson()) return;
        Swallower s = around();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), dark = 0;
        if (s != null) {
            float t = s.clientStateAge - 1 + partial;
            if (s.state() == State.JAWS) dark = (0.08f + 0.55f * s.deep(partial) * s.deep(partial)) * LastMoments.ramp(t, 0, 20);
            if (s.state() == State.GULP) dark = Math.max(0.63f * (in ? 0 : 1), LastMoments.ramp(t, 4, 13)) * (1 - LastMoments.ramp(t, 15, 34));
        } else if (!in && age < 14 && mc.player != null && mc.player.isAlive()) dark = 1 - LastMoments.ramp(age - 1 + partial, 3, 14);
        if (dark > 0.01f) event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), (int) (dark * 255) << 24);
    }

    // ------------------------------------------------------------------ someone else, going down head first

    private static boolean going;

    /** Drawn again by us, through Throat, so that whatever is past its lips follows its neck and stays in it. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (going || !(event.getEntity().getVehicle() instanceof Swallower s) || !s.state().holding() || !event.getEntity().isAlive()) return;
        event.setCanceled(true);
        if (!(event.getEntity() instanceof AbstractClientPlayer player) || player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        float partial = event.getPartialTick(), t = s.clientStateAge - 1 + partial;
        float h = switch (s.state()) { // how much of them is still outside
            case JAWS -> 1.45f - 0.80f * s.deep(partial) + 0.05f * Mth.sin(t * 0.7f);
            case GULP -> 0.65f - 0.45f * LastMoments.ramp(t, 3, 11) - 0.40f * LastMoments.ramp(t, 15, 23) - 0.65f * LastMoments.ramp(t, 27, 36); // a gulp at a time
            default -> -1;
        };
        if (h < -0.8f) return;
        float body = -Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 mouth = s.getPosition(partial).add(s.mouth().yRot(body)).subtract(player.getPosition(partial)), down = s.down().yRot(body);
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(mouth.x, mouth.y, mouth.z);
        stack.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), down.toVector3f()));
        Matrix4f lips = new Matrix4f(stack.last().pose()), back = new Matrix4f(lips).invert();
        float wide = s instanceof Gullet ? 0.42f : s instanceof Anaconda ? 0.27f : 0.32f, deep = s instanceof Gullet ? 0.60f : s instanceof Anaconda ? 0.34f : 0.32f;
        stack.mulPose(Axis.YP.rotationDegrees(7 * Mth.sin(t * 0.55f)));
        stack.translate(0, -h, 0);
        MultiBufferSource buffers = event.getMultiBufferSource();
        going = true;
        try {
            event.getRenderer().render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial, stack, type -> new Throat(buffers.getBuffer(type), lips, back, wide, deep), event.getPackedLight());
        } finally {
            going = false;
            stack.popPose();
        }
    }

    /** Nobody has a name in there. */
    static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && p.getVehicle() instanceof Swallower s && s.state().holding()) event.setCanRender(TriState.FALSE);
    }

    /** Presses whatever goes through it into a throat: along +Y of a space whose origin is between its lips. */
    private record Throat(VertexConsumer out, Matrix4f from, Matrix4f to, float wide, float deep, Vector3f p) implements VertexConsumer {
        Throat(VertexConsumer out, Matrix4f from, Matrix4f to, float wide, float deep) {
            this(out, from, to, wide, deep, new Vector3f());
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.transformPosition(p.set(x, y, z));
            float r = Mth.sqrt(p.x * p.x + p.z * p.z), room = Mth.lerp(LastMoments.ramp(p.y, 0, deep * 1.6f), Mth.lerp(LastMoments.ramp(p.y, -0.45f, 0), 1.2f, wide), 0.07f);
            float k = r < 1e-4f ? 1 : room * (float) Math.tanh(r / room) / r;
            p.set(p.x * k, p.y > 0 ? deep * (1 - (float) Math.exp(-p.y / deep)) : p.y, p.z * k);
            from.transformPosition(p);
            out.addVertex(p.x, p.y, p.z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(x, y, z);
            return this;
        }
    }

    // ------------------------------------------------------------------ the inside

    /** On their back with their knees up, head at -Z. kick and push are 0 to 1, and so is how much of them has gone limp. */
    static void lie(HoundPose pose, float t, float kick, float push, float face, float limp) {
        for (Quaternionf q : pose.rotation) q.identity();
        float shake = kick * Mth.sin(t * 1.3f);
        pose.root.set(0.03f * kick * Mth.sin(t * 0.5f), -0.42f + 0.03f * kick * Math.abs(shake) + 0.012f * Mth.sin(t * 0.09f), 0.15f);
        pose.turn("hips", -62 - 8 * limp + 4 * kick * Mth.sin(t * 0.63f), 5 * kick * Mth.sin(t * 0.41f), 5 * kick * Mth.sin(t * 0.47f + 1));
        pose.turn("chest", 10 - 6 * limp + 4 * kick * Mth.sin(t * 0.8f), 6 * kick * Mth.sin(t * 0.5f), 0);
        pose.turn("head", 26 * (1 - limp) - 10 * kick * Math.max(0, Mth.sin(t * 0.37f)), 10 * kick * Mth.sin(t * 0.56f) + 22 * limp, 14 * limp);
        pose.turn("jaw", 17 * kick + 4 * kick * Mth.sin(t * 2.2f) + 20 * limp, 0, 0);
        for (int s = 1; s >= -1; s -= 2) {
            String l = s > 0 ? "_l" : "_r";
            float beat = Mth.sin(t * 0.72f + (s > 0 ? 0 : 2.4f));
            pose.turn("leg" + l, -48 + 14 * kick * beat + 10 * limp, 0, (7 + 8 * limp) * s);
            pose.turn("shin" + l, 62 - 26 * kick * beat - 8 * limp, 0, 0);
            pose.turn("arm" + l, 8 * limp, 0, (12 + 44 * limp) * s);
            pose.turn("fore" + l, -24 - 14 * limp, 0, 0);
        }
        pose.solve();
        for (int s = 1; s >= -1; s -= 2) {
            float up = 0.40f + 0.05f * Mth.sin(t * 0.9f + s), way = 0.05f * Mth.sin(t * 0.55f + s * 2);
            LastMoments.hand(pose, s > 0, s * 0.37f, up, 0.16f + way, push);
            float tremble = 0.012f * Mth.sin(t * 2.1f + s);
            LastMoments.hand(pose, s > 0, s * 0.15f + tremble, 0.17f + tremble + 0.02f * Mth.sin(t * 0.13f + s), -0.13f, face);
        }
    }

    /** After everything else: this is all there is. */
    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !here()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || EndingRenderer.bones == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        LastMoments.Scene scene = LastMoments.inGut() ? LastMoments.own() : null;
        Vec3 camera = event.getCamera().getPosition();
        Digestion how = scene != null ? scene.how() : Digestion.of(player.getVehicle());
        float t = scene != null ? scene.time(partial) : player.tickCount + partial, facing, hurt = 1 - player.getHealth() / player.getMaxHealth();
        PoseStack stack = new PoseStack();
        HoundPose pose;
        float lift = 0;
        if (scene != null) {
            Vec3 at = scene.ending.position().subtract(camera);
            stack.translate(at.x, at.y, at.z);
            facing = scene.ending.getYRot();
            pose = scene.pose(partial);
            lift = UP;
        } else {
            if (body == null) body = new HoundPose(EndingRenderer.bones);
            how.lie(pose = body, t, false, hurt);
            facing = yaw;
            int head = EndingRenderer.bones.bone.get("head");
            Vector3f eye = new Vector3f(0, 0.215f, 0.15f).rotate(pose.globalRotation[head]).add(pose.globalPosition[head]).rotateY(-facing * Mth.DEG_TO_RAD);
            stack.translate(-eye.x, -eye.y, -eye.z);
        }
        stack.mulPose(Axis.YP.rotationDegrees(-facing));

        RenderSystem.clearColor(0.030f, 0.004f, 0.004f, 1);
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        float fogFrom = RenderSystem.getShaderFogStart(), fogTo = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        RenderSystem.setShaderFogStart(0.6f);
        RenderSystem.setShaderFogEnd(4.4f);
        RenderSystem.setShaderFogColor(0.035f, 0.006f, 0.005f, 1);
        Lighting.setupLevel();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        boolean pack = ShaderPacks.active() || InkhoundRenderer.fleshShader == null || acidShader == null;
        int light = LightTexture.pack(scene != null && !scene.within(t) ? 14 : 12, 0);
        float squeezed = player.tickCount + partial;

        // ---- the walls
        HoundMesh walls = how.walls;
        walls.skin(how.still, HERE, UPRIGHT);
        how.breathe(walls.skinned(), t, squeezed, scene != null, hurt, pose, lift);
        SeeperRenderer.place(walls.skinned(), stack.last().pose(), stack.last().normal());
        RenderType wall = pack ? how.pack : how.flesh;
        walls.draw(walls.groups.keySet().iterator().next(), buffers.getBuffer(wall), light);
        buffers.endBatch(wall);

        // ---- them
        boolean headless = scene == null || scene.within(t);
        if (scene != null) EndingRenderer.digested(scene, how, t, player.getSkin(), Armor.dead(scene.ending, scene.ending.owner(), scene.ending.worn()), pose, stack.last(), buffers, light, headless);
        else EndingRenderer.alive(how, t, hurt, player.getSkin(), Armor.of(player), pose, stack.last(), buffers, light);
        how.others(t, squeezed, scene != null, hurt, pose, stack.last(), buffers, light, lift, pack);
        buffers.endBatch();

        // ---- and what is dissolving them
        if (!pack) {
            SeeperRenderer.copyScreen();
            acid(stack.last(), buffers.getBuffer(ACID), lift + how.level(t, scene != null), squeezed, light);
            buffers.endBatch(ACID);
        }
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShaderFogStart(fogFrom);
        RenderSystem.setShaderFogEnd(fogTo);
        RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
    }

    private static void acid(PoseStack.Pose at, VertexConsumer out, float level, float t, int light) {
        int nx = 26, nz = 44;
        Vector3f p = new Vector3f(), n = new Vector3f();
        for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) for (int[] c : new int[][] {{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}}) {
            float x = Mth.lerp((i + c[0]) / (float) nx, -1.05f, 1.05f), z = Mth.lerp((j + c[1]) / (float) nz, -1.75f, 1.75f);
            float a = x * 5 + t * 0.11f, b = z * 4.2f - t * 0.09f, d = (x + z) * 9 + t * 0.17f;
            p.set(x, level + 0.014f * Mth.sin(a) + 0.016f * Mth.sin(b) + 0.005f * Mth.sin(d), z);
            n.set(-0.070f * Mth.cos(a) - 0.045f * Mth.cos(d), 1, -0.067f * Mth.cos(b) - 0.045f * Mth.cos(d)).normalize();
            at.pose().transformPosition(p);
            at.normal().transform(n);
            out.addVertex(p.x, p.y, p.z, 0xFF000000 | 150 << 16 | 0xFFFF, x * 0.9f, z * 0.9f, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
        }
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_gut", () -> {}, () -> {});
        }

        static RenderType acid() {
            ResourceLocation ripples = Halcyon.id("hd/seeper_gel_n");
            return RenderType.create("halcyon_acid", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 19, false, false,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> acidShader))
                            .setTexturingState(new TexturingStateShard("halcyon_acid_maps", () -> {
                                RenderSystem.setShaderTexture(3, ripples);
                                SeeperRenderer.bindBehind();
                            }, () -> {}))
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(false));
        }
    }
}
