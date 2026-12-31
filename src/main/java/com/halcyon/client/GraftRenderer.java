package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import com.halcyon.entity.Foundling;
import com.halcyon.graft.Graft;
import com.halcyon.graft.Grafts;
import com.halcyon.network.GraftPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * A piece of a boss: in a hand, on a floor, and coming out of the front of whoever it was sewn into. All but the long hand are made in the space
 * of the skeleton that art/creatures/body.py has, where the wound is. The long arm is a skin round a line, because it has to reach, and it hangs
 * on the back. The wound itself is a picture from art/surgery/surgery.py.
 */
final class GraftRenderer extends BlockEntityWithoutLevelRenderer {
    /** Works with a gun in the hands. The left thumb finds it, and neither TaCZ nor Fracture Point nor the game has it. */
    static final KeyMapping KEY = new KeyMapping("key.halcyon.graft", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.halcyon");
    static final KeyMapping RUDE = new KeyMapping("key.halcyon.rude", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.halcyon");
    private static final String[] MESHES = {"hand", "sac", "lungs", "iron", "pouch", "sewer", "mate", "shed", "dog"};
    private static final Map<Graft, String> LOOKS = new EnumMap<>(Map.of(Graft.LONG_ARM, "hand", Graft.BILE_SAC, "sac", Graft.FROST_LUNGS, "lungs", Graft.LIVING_IRON, "iron", Graft.BROOD_POUCH, "pouch", Graft.SEWING_HANDS, "sewer",
            Graft.SEWN_PATIENT, "mate", Graft.SHED_SKIN, "shed", Graft.HOUND_HEAD, "dog"));
    private static final Map<String, Piece> PIECES = new java.util.HashMap<>();
    private static final RenderType SLEEVE = InkhoundRenderer.Types.flesh("graft_sleeve"), SLEEVE_PACK = InkhoundRenderer.Types.pack("graft_sleeve", texture("graft_sleeve"));
    private static final int RINGS = 40;
    private static final Tube TUBE = new Tube(RINGS, 10);
    /** How much smaller they are in somebody than in a hand: most of it is inside. */
    private static final float SUNK = 0.50f;
    /** They sit this much higher than where they were made: under the ribs, and not on the belly. */
    private static final float HIGHER = 0.13f;
    /** Where the wound is that they all come out of. */
    private static final Vector3f WOUND = new Vector3f(0, 0.20f, 0.12f);
    /** Flat on the back, with its hand on their shoulder. And the way it takes when it goes for something: up, over that shoulder, and on. */
    private static final Vec3[] FOLDED = {new Vec3(0, 0.22, -0.10), new Vec3(0.045, 0.285, -0.170), new Vec3(0.155, 0.10, -0.172), new Vec3(-0.02, -0.03, -0.190), new Vec3(-0.150, 0.13, -0.182), new Vec3(-0.150, 0.34, -0.168)};
    private static final Vector3f OUT = new Vector3f(-0.13f, 0.50f, -0.25f), OVER = new Vector3f(-0.36f, 0.64f, -0.04f);

    private static final class Piece {
        final HoundMesh mesh;
        final HoundPose pose;
        final RenderType wet, pack;
        @Nullable final RenderType glow;

        Piece(ResourceManager resources, String name) {
            try {
                mesh = HoundMesh.load(resources, Halcyon.id("creature/graft_" + name + ".hmdl"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            pose = new HoundPose(mesh);
            pose.solve();
            register("graft_" + name, "", "_n", "_s");
            wet = InkhoundRenderer.Types.flesh("graft_" + name);
            pack = InkhoundRenderer.Types.pack("graft_" + name, texture("graft_" + name));
            boolean hot = name.equals("sac") || name.equals("iron");
            if (hot) register("graft_" + name, "_e");
            glow = hot ? CastRenderer.Types.glow("graft_" + name) : null;
        }

        void draw(Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float heat) {
            mesh.skin(pose, at, turn);
            mesh.draw("body", buffers.getBuffer(plain() ? pack : wet), light);
            int h = (int) (255 * Mth.clamp(heat, 0, 1));
            if (glow != null && h > 4) mesh.draw("body", buffers.getBuffer(glow), LightTexture.FULL_BRIGHT, 0xFF000000 | h << 16 | h << 8 | h);
        }
    }

    private static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private GraftRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new GraftRenderer();
            return renderer;
        }
    };

    private GraftRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static ResourceLocation texture(String name) {
        return Halcyon.id("textures/entity/" + name + ".png");
    }

    private static void register(String name, String... maps) {
        for (String map : maps) HdTexture.register(Halcyon.id("hd/" + name + map), texture(name + map));
    }

    private static boolean plain() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) resources -> {
            for (String name : MESHES) PIECES.put(name, new Piece(resources, name));
            register("graft_sleeve", "", "_n", "_s");
        }));
        modBus.addListener((RegisterClientExtensionsEvent e) -> ModItems.GRAFTS.values().forEach(item -> e.registerItem(EXTENSIONS, item.get())));
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(KEY);
            e.register(RUDE);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.FOUNDLING.get(), Crying::new));
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model kind : e.getSkins()) if (e.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Worn(renderer));
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            while (KEY.consumeClick()) if (Grafts.of(Minecraft.getInstance().player) != Graft.NONE) PacketDistributor.sendToServer(new GraftPayload(false));
            while (RUDE.consumeClick()) if (Grafts.of(Minecraft.getInstance().player) == Graft.LONG_ARM) PacketDistributor.sendToServer(new GraftPayload(true));
        });
        NeoForge.EVENT_BUS.addListener(GraftRenderer::onLevel);
        NeoForge.EVENT_BUS.addListener(GraftRenderer::shake);
    }

    // ------------------------------------------------------------------ in somebody

    /** 1 just after it was used, and 0 when it can be used again. */
    private static float spent(AbstractClientPlayer who, float partial) {
        return Mth.clamp(1 - (Grafts.since(who) + partial) / Math.max(1, Grafts.of(who).rest), 0, 1);
    }

    /** at: the space of the skeleton, from the camera. */
    private static void worn(AbstractClientPlayer who, Graft kind, Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float partial) {
        if (PIECES.isEmpty()) return;
        if (who.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()) wound(kind == Graft.LONG_ARM, at, turn, buffers, light);
        float since = Grafts.since(who) + partial, spent = spent(who, partial);
        Matrix4f deep = new Matrix4f(at).translate(WOUND.x, WOUND.y + (kind == Graft.BILE_SAC || kind == Graft.BROOD_POUCH ? 0.055f : 0.01f), WOUND.z).scale(SUNK).translate(-WOUND.x, -WOUND.y, -WOUND.z);
        switch (kind) {
            case LONG_ARM -> arm(who, at, turn, buffers, light, t, since, partial);
            case BILE_SAC -> { // empty after it has spat, and it fills up again
                float push = since < 6 ? Mth.sin(since / 6 * Mth.PI) : 0;
                swell("sac", deep, turn, 1 + 0.025f * Mth.sin(t * 0.13f) - 0.34f * spent + 0.12f * push, 1 - 0.15f * spent, buffers, light, (0.10f + 0.05f * Mth.sin(t * 0.09f)) * (1 - 0.55f * spent));
            }
            case FROST_LUNGS -> {
                float out = since < Grafts.BREATH ? since / Grafts.BREATH : 0;
                swell("lungs", deep, turn, since < Grafts.BREATH ? 1.16f - 0.34f * out : 1 + 0.055f * Mth.sin(t * 0.10f) - 0.12f * spent, 1, buffers, light, 0);
            }
            case LIVING_IRON -> swell("iron", deep, turn, 1, 1, buffers, light, since < Grafts.BRACE ? 1 : 0.22f + 0.08f * Mth.sin(t * 0.11f) + 0.2f * spent);
            case BROOD_POUCH -> {
                float kick = Math.max(0, Mth.sin(t * 0.37f)) * Math.max(0, Mth.sin(t * 0.071f + 1));
                swell("pouch", deep, turn, 1 + 0.03f * Mth.sin(t * 0.09f) + 0.07f * kick - 0.30f * spent, 1 - 0.12f * spent, buffers, light, 0);
            }
            case SEWING_HANDS -> {
                float busy = since < Grafts.SEWS ? ramp(since, 0, 7) * (1 - ramp(since, Grafts.SEWS - 7, Grafts.SEWS)) : 0;
                hands(new Matrix4f(at).translate(WOUND), turn, buffers, light, t, busy, Grafts.use(who).target() != 0 ? 1 : 0, Mth.lerp(busy, 0.50f, 0.80f));
            }
            case SEWN_PATIENT -> { // the next one grows where the last one was
                float tugs = Math.max(0, Mth.sin(t * 0.023f)) * Mth.sin(t * 0.41f);
                swell("mate", new Matrix4f(deep).translate(WOUND).rotateZ(0.05f * Mth.sin(t * 0.037f) + 0.03f * tugs).rotateY(0.10f * Mth.sin(t * 0.021f)).translate(-WOUND.x, -WOUND.y, -WOUND.z), turn, (1 + 0.025f * Mth.sin(t * 0.11f)) * (1 - 0.72f * spent), 1, buffers, light, 0);
            }
            case SHED_SKIN -> swell("shed", new Matrix4f(deep).translate(WOUND).rotateZ(0.035f * Mth.sin(t * 0.05f)).translate(-WOUND.x, -WOUND.y, -WOUND.z), turn, 1 - 0.65f * spent, 1 + 0.03f * Mth.sin(t * 0.08f), buffers, light, 0);
            case HOUND_HEAD -> hound(at, turn, buffers, light, t, since, who.getViewXRot(partial), who.getViewYRot(partial) - Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot), (float) Grafts.use(who).to().z);
            default -> {}
        }
    }

    /** Half in them, until it goes for something: then there is more neck than there should be. pitch and yaw: where they look, from where their front is. */
    private static void hound(Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float since, float pitch, float yaw, float far) {
        float go = since < Grafts.SNAP ? ramp(since, 0, Grafts.BITES) * (1 - ramp(since, Grafts.BITES + 2, Grafts.SNAP)) : 0, size = Mth.lerp(go, SUNK, 0.92f), tilt = Mth.clamp(pitch, -50, 40) * Mth.DEG_TO_RAD * go, aside = -Mth.clamp(Mth.wrapDegrees(yaw), -80, 80) * Mth.DEG_TO_RAD * go;
        Vector3f root = new Vector3f(WOUND.x, WOUND.y + 0.01f, WOUND.z), way = new Vector3f(0, -Mth.sin(tilt), Mth.cos(tilt)).rotateY(aside), head = new Vector3f(way).mul(far * go).add(root);
        Piece dog = PIECES.get("dog");
        dog.pose.clip("idle", (t * 0.011f) % 1, 1);
        if (go > 0) {
            float wide = ramp(since, 0, 3) * (1 - ramp(since, Grafts.BITES - 1, Grafts.BITES)), shut = ramp(since, Grafts.BITES - 1, Grafts.BITES) * (1 - ramp(since, Grafts.SNAP - 3, Grafts.SNAP));
            dog.pose.clip("wide", 0, wide);
            dog.pose.clip("shut", 0, shut);
        }
        dog.pose.solve();
        Matrix4f m = new Matrix4f().rotateY(aside).rotateX(tilt).rotateZ((1 - go) * 7 * Mth.sin(t * 0.043f) * Mth.DEG_TO_RAD).rotateY((1 - go) * 9 * Mth.sin(t * 0.031f) * Mth.DEG_TO_RAD);
        dog.draw(new Matrix4f(at).translate(head).mul(m).scale(size).translate(-WOUND.x, -WOUND.y, -WOUND.z + 0.05f), new Matrix3f(turn).mul(new Matrix3f(m)), buffers, light, 0);
        if (go < 0.03f) return;
        Vector3f to = new Vector3f(way).mul(0.02f).add(head);
        for (int i = 0; i < RINGS; i++) {
            float f = i / (RINGS - 1f);
            TUBE.line[i].set(root).lerp(to, f).add(0.03f * go * Mth.sin(f * 9), -0.07f * go * Mth.sin(f * Mth.PI), 0);
            TUBE.thick[i] = Mth.lerp(f, 0.050f, 0.062f) * (1 - 0.18f * Mth.sin(f * Mth.PI));
            TUBE.light[i] = light;
        }
        PoseStack stack = new PoseStack();
        stack.last().pose().set(at);
        stack.last().normal().set(turn);
        TUBE.draw(RINGS, 1.6f, 0, 0xFFC05A50, stack.last(), buffers.getBuffer(sinew()));
    }

    /** All four of them, from one knot. They pick at the air, and when they are busy they go in and out in turn. ahead: at somebody in front of them. */
    private static void hands(Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float busy, float ahead, float size) {
        for (int i = 0; i < 4; i++) {
            float side = i % 2 == 0 ? 1 : -1, high = i < 2 ? 1 : -1, own = t + i * 17;
            float round = side * (high > 0 ? 52 : 118) + 5 * Mth.sin(own * 0.043f) + busy * 9 * Mth.sin(own * 0.31f);
            float stab = Mth.sin(own * 0.63f), tip = 4 * Mth.sin(own * 0.071f) + 3 * Mth.sin(own * 0.19f) + busy * (ahead > 0 ? 62 + 14 * stab : -9 + 15 * stab); // on its way out in front, or back into them
            Matrix4f m = new Matrix4f().rotateZ(-round * Mth.DEG_TO_RAD).rotateX(tip * Mth.DEG_TO_RAD).rotateY(side * 14 * Mth.sin(own * 0.027f) * Mth.DEG_TO_RAD);
            PIECES.get("sewer").draw(new Matrix4f(at).mul(m).scale(size * (high > 0 ? 1 : 0.88f)), new Matrix3f(turn).mul(new Matrix3f(m)), buffers, light, 0);
        }
    }

    /** It never closes. What has run out of it is dry further down. */
    private static void wound(boolean behind, Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light) {
        float size = 0.30f, top = 0.52f, low = -0.125f, half = 0.228f, zero = 0.134f, z = 0.1345f;
        Matrix4f m = new Matrix4f(at);
        Matrix3f n = new Matrix3f(turn);
        if (behind) {
            m.rotateY(Mth.PI);
            n.rotateY(Mth.PI);
        }
        Vector3f up = new Vector3f(0, 0, 1).mul(n).normalize();
        VertexConsumer out = buffers.getBuffer(Chest.type("torn"));
        for (float[] c : new float[][] {{-half, top}, {-half, low}, {half, low}, {half, top}}) {
            Vector3f p = m.transformPosition(new Vector3f(c[0], c[1], z));
            out.addVertex(p.x, p.y, p.z, -1, 0.5f + (zero - c[1]) / size / 3.2f, 0.5f - c[0] / size / 1.8f, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, light, up.x, up.y, up.z);
        }
    }

    /** In somebody. */
    private static void swell(String name, Matrix4f at, Matrix3f turn, float size, float tall, MultiBufferSource buffers, int light, float heat) {
        Matrix4f m = new Matrix4f(at).translate(WOUND).scale(size, size * tall, size).translate(-WOUND.x, -WOUND.y, -WOUND.z);
        PIECES.get(name).draw(m, turn, buffers, light, heat);
    }

    /** Skin for anything that is a line. */
    static RenderType sinew() {
        return plain() ? SLEEVE_PACK : SLEEVE;
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Folded on the back, with the fingers never quite still, until it goes for something: then it is as long as it has to be. */
    private static void arm(AbstractClientPlayer who, Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float since, float partial) {
        Grafts.Use use = Grafts.use(who);
        if (use.target() == Grafts.NOTHING && since < Grafts.RUDE) {
            rude(at, turn, buffers, light, t, since);
            return;
        }
        float out = (use.ticks() - Grafts.CLOSES) / 2f, go = since < use.ticks() + 5 ? ramp(since, 0, out) * (1 - ramp(since, out + Grafts.CLOSES, use.ticks() + 4)) : 0;
        Vector3f to = new Vector3f();
        if (go > 0) {
            Entity e = use.target() == 0 ? null : who.level().getEntity(use.target());
            Vec3 there = e != null && since > out ? e.getPosition(partial).add(0, e.getBbHeight() / 2, 0) : use.to(), camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            new Matrix4f(at).invert().transformPosition(to.set(there.subtract(camera).toVector3f()));
            if (e != null && since > out + Grafts.CLOSES) go = Math.max(go, 0.02f);
        }
        Vector3f way = new Vector3f(to).sub(OVER);
        float far = way.length();
        if (go > 0) way.div(Math.max(far, 0.01f));
        Vector3f side = new Vector3f(way).cross(0, 1, 0.01f), up = new Vector3f();
        if (side.lengthSquared() < 1e-4f) side.set(1, 0, 0);
        side.normalize().cross(way, up);
        Vector3f[] line = new Vector3f[FOLDED.length];
        float bend = Math.min(0.55f, far * 0.10f) * (0.35f + 1.3f * (1 - go)), reach = Math.max(0, far - 0.30f);
        for (int i = 0; i < line.length; i++) {
            float idle = 0.0045f * i;
            line[i] = FOLDED[i].toVector3f().add(idle * Mth.sin(t * 0.051f + i), idle * Mth.sin(t * 0.067f + i * 2), 0);
            if (go <= 0) continue;
            float zig = i == 3 ? 1 : i == 4 ? -0.55f : 0;
            Vector3f straight = i == 0 ? new Vector3f(line[0]) : i == 1 ? new Vector3f(OUT) : new Vector3f(way).mul(reach * (i - 2) / 3f).add(OVER).add(new Vector3f(up).mul(bend * zig)).add(new Vector3f(side).mul(bend * 0.4f * zig));
            line[i].lerp(straight, go);
        }
        float spread = go <= 0 ? 0 : ramp(since, 0, out * 0.6f) * (1 - ramp(since, out - 1, out + 2)), grip = go <= 0 ? 0 : ramp(since, out - 1, out + 2) * (1 - ramp(since, use.ticks(), use.ticks() + 5));
        limb(line, new Matrix4f(at), turn, buffers, light, t, spread, grip, go, Mth.lerp(go, 0.62f, 1), true, 0);
    }

    /** Up over the shoulder and out in front, back of the hand first. It means it, so it says it twice. */
    private static void rude(Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float since) {
        float go = ramp(since, 0, 9) * (1 - ramp(since, Grafts.RUDE - 9, Grafts.RUDE)), up = 0.10f * (Math.max(0, Mth.sin((since - 14) * 0.42f)) * ramp(since, 13, 15) * (1 - ramp(since, 28, 30)));
        Vector3f[] to = {FOLDED[0].toVector3f(), OUT, OVER, new Vector3f(-0.54f, 0.42f + up * 0.4f, 0.24f), new Vector3f(-0.46f, 0.28f + up, 0.54f), new Vector3f(-0.41f, 0.50f + up, 0.60f)}, line = new Vector3f[to.length];
        for (int i = 0; i < line.length; i++) line[i] = FOLDED[i].toVector3f().lerp(to[i], go).add(0.004f * i * Mth.sin(t * 0.23f + i), 0, 0);
        limb(line, at, turn, buffers, light, t, 0, 0, go, Mth.lerp(go, 0.62f, 1.10f), true, ramp(since, 7, 12) * (1 - ramp(since, Grafts.RUDE - 8, Grafts.RUDE - 2)));
    }

    /** Along these joints, thick at each of them, and the hand at the end of it. */
    private static void limb(Vector3f[] line, Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light, float t, float spread, float grip, float straight, float size, boolean behind, float rude) {
        int legs = line.length - 1;
        for (int i = 0; i < RINGS; i++) {
            float s = i / (RINGS - 1f) * legs;
            int j = Math.min(legs - 1, (int) s);
            float f = s - j;
            Vector3f p = new Vector3f(line[j]).lerp(line[j + 1], f);
            if (f < 0.16f && j > 0) p.lerp(new Vector3f(line[j - 1]).lerp(line[j + 1], 0.5f), 0.16f * (1 - f / 0.16f)); // no joint is a corner
            if (f > 0.84f && j < legs - 1) p.lerp(new Vector3f(line[j]).lerp(line[j + 2], 0.5f), 0.16f * (f - 0.84f) / 0.16f);
            TUBE.line[i].set(p);
            float knot = Math.max(j == 0 ? 0 : 1 - f / 0.14f, j == legs - 1 ? 0 : 1 - (1 - f) / 0.14f);
            TUBE.thick[i] = Mth.lerp(i / (RINGS - 1f), 0.043f, 0.026f) * size * (1 + 0.36f * Math.max(0, knot) - 0.10f * Mth.sin(f * Mth.PI));
            TUBE.light[i] = light;
        }
        PoseStack stack = new PoseStack();
        stack.last().pose().set(at);
        stack.last().normal().set(turn);
        TUBE.draw(RINGS, 1.6f, 0, -1, stack.last(), buffers.getBuffer(plain() ? SLEEVE_PACK : SLEEVE));
        Piece hand = PIECES.get("hand");
        float rest = (t * 0.0125f) % 1;
        hand.pose.clip("rest", rest, 1);
        hand.pose.clip("splay", 0, spread);
        if (grip > 0) hand.pose.clip("grab", 0.8f, grip);
        if (rude > 0) hand.pose.clip("rude", 0, rude);
        hand.pose.solve();
        Vector3f way = new Vector3f(line[legs]).sub(line[legs - 1]).normalize();
        // the palm is on the inside: towards whoever it hangs on when it is folded, and down when it reaches
        float in = behind ? 1 - straight : straight - 1;
        Vector3f palm = new Vector3f(0, -straight, in).sub(new Vector3f(way).mul(way.dot(0, -straight, in)));
        if (rude > 0) palm.lerp(new Vector3f(0, 0, -1).sub(new Vector3f(way).mul(-way.z)), rude);
        if (palm.lengthSquared() < 1e-4f) palm.set(0, 0, behind ? 1 : -1);
        palm.normalize();
        Vector3f left = new Vector3f(way).cross(palm);
        Matrix3f face = new Matrix3f(left, way, palm);
        hand.draw(new Matrix4f(at).translate(line[legs]).mul(new Matrix4f(face)).scale(0.95f * size), new Matrix3f(turn).mul(face), buffers, light, 0);
    }

    private static final class Worn extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Worn(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            Graft kind = Grafts.of(player);
            if (kind == Graft.NONE || player.isInvisible() || player.isSpectator()) return;
            stack.pushPose();
            getParentModel().body.translateAndRotate(stack);
            stack.translate(0, 12 / 16f, 0);
            stack.scale(1 / 0.9375f, -1 / 0.9375f, -1 / 0.9375f); // models are upside down
            stack.translate(0, HIGHER, 0);
            if (!player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()) stack.translate(0, 0, kind == Graft.LONG_ARM ? -0.055f : 0.055f); // through whatever they wear over it
            worn(player, kind, stack.last().pose(), new Matrix3f().set(new Matrix4f(stack.last().pose())).normal(), buffers, light, player.tickCount + partial, partial);
            stack.popPose();
        }
    }

    /** Their own arm, when they look out over it. */
    private static void onLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || !mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != me || PIECES.isEmpty() || Bound.of(me) != null) return;
        if (Grafts.of(me) == Graft.SEWING_HANDS) sewing(event, me);
        if (Grafts.of(me) == Graft.HOUND_HEAD) snap(event, me);
        if (Grafts.of(me) != Graft.LONG_ARM) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), since = Grafts.since(me) + partial;
        if (since > Grafts.use(me).ticks() + 4) return;
        Vec3 camera = event.getCamera().getPosition(), from = me.getPosition(partial).subtract(camera);
        Matrix4f at = new Matrix4f().translate((float) from.x, (float) from.y, (float) from.z).rotateY(-me.getViewYRot(partial) * Mth.DEG_TO_RAD).translate(0, (me.isCrouching() ? 0.55f : 0.75f) + HIGHER, 0);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int light = LevelRenderer.getLightColor(me.level(), BlockPos.containing(me.getEyePosition(partial)));
        arm(me, at, new Matrix3f(at), buffers, light, me.tickCount + partial, since, partial);
        buffers.endBatch(plain() ? SLEEVE_PACK : SLEEVE);
        Piece hand = PIECES.get("hand");
        buffers.endBatch(plain() ? hand.pack : hand.wet);
    }

    /** And the four that sew, for as long as they are at it: from below, and into whoever stands there. */
    private static void sewing(RenderLevelStageEvent event, LocalPlayer me) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), since = Grafts.since(me) + partial;
        if (since >= Grafts.SEWS) return;
        boolean ahead = Grafts.use(me).target() != 0;
        float busy = ramp(since, 0, 7) * (1 - ramp(since, Grafts.SEWS - 7, Grafts.SEWS));
        Vec3 from = me.getEyePosition(partial).subtract(event.getCamera().getPosition());
        Matrix4f at = new Matrix4f().translate((float) from.x, (float) from.y - 0.42f - 0.35f * (1 - busy), (float) from.z).rotateY(-me.getViewYRot(partial) * Mth.DEG_TO_RAD).translate(0, 0, ahead ? 0.34f : 0.16f);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        hands(at, new Matrix3f(at), buffers, LevelRenderer.getLightColor(me.level(), BlockPos.containing(me.getEyePosition(partial))), me.tickCount + partial, busy, ahead ? 1 : 0, 0.95f);
        Piece hand = PIECES.get("sewer");
        buffers.endBatch(plain() ? hand.pack : hand.wet);
    }

    /** Out from under them, and back. */
    private static void snap(RenderLevelStageEvent event, LocalPlayer me) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), since = Grafts.since(me) + partial;
        if (since >= Grafts.SNAP) return;
        Vec3 from = me.getEyePosition(partial).subtract(event.getCamera().getPosition());
        Matrix4f at = new Matrix4f().translate((float) from.x, (float) from.y, (float) from.z).rotateY(-me.getViewYRot(partial) * Mth.DEG_TO_RAD).translate(0, -0.72f, 0);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        hound(at, new Matrix3f(at), buffers, LevelRenderer.getLightColor(me.level(), BlockPos.containing(me.getEyePosition(partial))), me.tickCount + partial, since, me.getViewXRot(partial) - 8, 0, (float) Grafts.use(me).to().z);
        buffers.endBatch(sinew());
        Piece dog = PIECES.get("dog");
        buffers.endBatch(plain() ? dog.pack : dog.wet);
    }

    // ------------------------------------------------------------------ what it does to their own hands

    private static double lastX, lastY, twitchX, twitchY;
    private static long last, next;

    /** It moves what they aim with, and not only what they see. Once a frame. */
    private static void shake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        long now = net.minecraft.Util.getMillis();
        double dt = Math.min(0.1, (now - last) / 1000.0);
        last = now;
        if (mc.player == null || mc.screen != null || mc.isPaused() || Grafts.of(mc.player) != Graft.LONG_ARM || !mc.player.isAlive() || mc.player.isPassenger()) {
            lastX = lastY = Double.NaN;
            return;
        }
        double t = now / 1000.0, much = mc.player.isCrouching() ? 0.55 : 1;
        if (now > next) {
            next = now + 4000 + mc.player.getRandom().nextInt(6000);
            twitchX = mc.player.getRandom().nextGaussian() * 26;
            twitchY = mc.player.getRandom().nextGaussian() * 15;
        }
        twitchX *= Math.exp(-dt * 7);
        twitchY *= Math.exp(-dt * 7);
        double x = much * (1.25 * Math.sin(t * 1.9) + 0.75 * Math.sin(t * 4.7 + 1) + 0.16 * Math.sin(t * 23)), y = much * (0.9 * Math.sin(t * 2.3 + 2) + 0.55 * Math.sin(t * 5.3) + 0.14 * Math.sin(t * 27 + 1));
        if (!Double.isNaN(lastX)) {
            float yaw = (float) (x - lastX + twitchX * dt * much), pitch = (float) (y - lastY + twitchY * dt * much);
            mc.player.setYRot(mc.player.getYRot() + yaw);
            mc.player.yRotO += yaw;
            mc.player.setXRot(Mth.clamp(mc.player.getXRot() + pitch, -90, 90));
            mc.player.xRotO = Mth.clamp(mc.player.xRotO + pitch, -90, 90);
        }
        lastX = x;
        lastY = y;
    }

    // ------------------------------------------------------------------ in a hand, on a floor, on its way into somebody

    /** Its middle at the origin, about half a block high. */
    private static void loose(Graft kind, PoseStack stack, MultiBufferSource buffers, int light, float t) {
        if (PIECES.isEmpty() || kind == Graft.NONE) return;
        if (kind == Graft.LONG_ARM) { // folded up on itself, and it still opens and closes
            Vector3f[] line = {new Vector3f(0.10f, -0.36f, -0.03f), new Vector3f(-0.16f, -0.12f, 0.05f), new Vector3f(0.14f, 0.10f, 0.02f), new Vector3f(0.02f, -0.20f, 0.13f), new Vector3f(-0.06f, 0.06f, 0.15f)};
            limb(line, stack.last().pose(), stack.last().normal(), buffers, light, t, 0.4f * Math.max(0, Mth.sin(t * 0.06f)), 0, 0, 1, false, 0);
            return;
        }
        if (kind == Graft.SEWING_HANDS) {
            hands(new Matrix4f(stack.last().pose()).translate(0, 0, -0.06f), stack.last().normal(), buffers, light, t, 0, 0, 1.15f);
            return;
        }
        if (kind == Graft.HOUND_HEAD) {
            HoundPose dog = PIECES.get("dog").pose;
            dog.clip("idle", (t * 0.011f) % 1, 1);
            dog.solve();
        }
        stack.pushPose();
        stack.scale(1.25f, 1.25f, 1.25f);
        stack.translate(0, kind == Graft.BROOD_POUCH ? -0.08f : kind == Graft.BILE_SAC ? -0.13f : -0.20f, -0.18f);
        swell(LOOKS.get(kind), stack.last().pose(), stack.last().normal(), 1 + 0.03f * Mth.sin(t * 0.12f), 1, buffers, light, 0.6f + 0.2f * Mth.sin(t * 0.09f));
        stack.popPose();
    }

    private static float time() {
        return (net.minecraft.Util.getMillis() % 3_600_000) / 50f;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        poses.pushPose();
        poses.translate(0.5f, 0.5f, 0.5f);
        loose(Graft.of(stack), poses, buffers, light, time());
        poses.popPose();
    }

    /** In a dish, between the jaws of the forceps, or in the open chest: small, wherever the matrix says. */
    static void small(Graft kind, Matrix4f at, Matrix3f turn, float size, MultiBufferSource buffers, int light) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(at).scale(size * 2);
        stack.last().normal().set(turn);
        loose(kind, stack, buffers, light, time());
    }

    // ------------------------------------------------------------------ what the pouch lets out

    private static final class Crying extends EntityRenderer<Foundling> {
        Crying(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.2f;
        }

        @Override
        public void render(Foundling f, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float t = f.tickCount + partial;
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-f.getYRot()));
            stack.scale(0.8f, 0.8f, 0.8f);
            if (!f.onGround()) stack.mulPose(Axis.XP.rotationDegrees(t * 22));
            CrawlerRenderer.prop(t % 52 < 26 ? "idle" : "flinch", t % 26 / 26f, stack, buffers, light);
            stack.popPose();
            super.render(f, yaw, partial, stack, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Foundling f) {
            return texture("graft_pouch");
        }
    }
}
