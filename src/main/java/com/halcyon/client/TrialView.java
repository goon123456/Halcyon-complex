package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Fixture;
import com.halcyon.entity.Proctor;
import com.halcyon.entity.Taken;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The floor of the trials as it is seen: going under and coming to, for whoever it happens to, what is locked round a head, from outside and from inside, and
 * the bodies and devices. The one who comes for them in the gas is only there for them, and is moved about from here. The clock is that of entity/Taken.
 */
public final class TrialView {
    private static final Map<String, Piece> PIECES = new HashMap<>();
    /** What is behind the pane, from the corner of the rooms. */
    private static final Vec3 PANE = new Vec3(15.0, 1.75, 16.6);
    /** When their eyes fall shut on the floor. Each time they open, it is nearer: see AT. */
    private static final int[] SHUT = {161, 179, 197};
    private static final double[] AT = {5, 2.7, 1.25};
    /** The kill clip has the needles in 14 ticks after it begins. */
    private static final int KILL = Taken.NEEDLE - 14;

    private static float yaw, pitch;
    @Nullable private static Taken seen;
    @Nullable private static CameraType before;

    private TrialView() {}

    /** Something without a life of its own. */
    private static final class Piece {
        final HoundMesh mesh;
        final HoundPose pose;
        final RenderType wet, pack;

        Piece(ResourceManager resources, String name) {
            try {
                mesh = HoundMesh.load(resources, Halcyon.id("creature/" + name + ".hmdl"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            pose = new HoundPose(mesh);
            pose.solve();
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
            wet = InkhoundRenderer.Types.flesh(name);
            pack = InkhoundRenderer.Types.pack(name, Halcyon.id("textures/entity/" + name + ".png"));
        }

        RenderType type() {
            return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : wet;
        }
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) resources -> {
            for (String name : new String[] {"cadaver", "cadaver_sewn", "tithe", "scale", "jawtrap"}) PIECES.put(name, new Piece(resources, name));
        }));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(ModEntities.PROCTOR.get(), c -> new ButcherRenderer<>(c, "proctor", 0.6f));
            e.registerEntityRenderer(ModEntities.FIXTURE.get(), Things::new);
            e.registerEntityRenderer(ModEntities.TAKEN.get(), Comes::new);
        });
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model kind : e.getSkins()) if (e.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Worn(renderer));
        });
        NeoForge.EVENT_BUS.addListener(TrialView::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, TrialView::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, TrialView::onHand);
        NeoForge.EVENT_BUS.addListener(TrialView::onLayer);
        NeoForge.EVENT_BUS.addListener(TrialView::onScreen);
        NeoForge.EVENT_BUS.addListener(TrialView::onGui);
        NeoForge.EVENT_BUS.addListener(TrialView::onStage);
    }

    @Nullable
    private static Taken mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() ? Taken.of(me) : null;
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    // ------------------------------------------------------------------ whoever comes

    private static int falls(Taken t) {
        return t.masked() ? Taken.DROP : Taken.FALL;
    }

    /** Which way they look from the floor: down the longer half of the room. */
    private static Vec3 along(Taken t) {
        Vec3 at = t.position().subtract(t.corner());
        return new Vec3(at.x > 25 ? 19.2 - at.x : 29.8 - at.x, 0, 17 - at.z).normalize();
    }

    private static Vec3 inRoom(Taken t, Vec3 at) {
        Vec3 c = t.corner();
        return new Vec3(Mth.clamp(at.x, c.x + 18.6, c.x + 30.4), at.y, Mth.clamp(at.z, c.z + 12.6, c.z + 20.6));
    }

    private static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    private static float yaw0(Taken t) {
        return yaw(t.corner().add(PANE).subtract(t.position()));
    }

    private static void put(Proctor p, Vec3 at, float yaw) {
        p.setPos(at);
        p.setYRot(yaw);
        p.yBodyRot = p.yHeadRot = yaw;
    }

    /** Where it is now, and what it does. */
    private static void puppet(Taken t) {
        int age = (int) t.age(0);
        boolean gas = t.state() == Taken.State.GAS, there = gas && (age >= (t.masked() ? KILL - 4 : SHUT[0])) || t.state() == Taken.State.DARK && age >= Taken.DRAG - 8 && age <= Taken.DRAGGED;
        if (!there) {
            t.puppet = null;
            return;
        }
        Proctor p = t.puppet;
        boolean fresh = p == null;
        if (fresh) t.puppet = p = new Proctor(ModEntities.PROCTOR.get(), t.level());
        p.tickCount++;
        p.clientStateAge++;
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.yBodyRotO = p.yBodyRot;
        p.yHeadRotO = p.yHeadRot;
        boolean jump = fresh;
        if (!gas) {
            put(p, t.corner().add(35.1 + 9 * (age - Taken.DRAG) / (double) (Taken.DRAGGED - Taken.DRAG), 0, 17.45), -90);
        } else if (t.masked() && age < 158) {
            Vec3 way = Vec3.directionFromRotation(0, yaw0(t) + 180);
            put(p, inRoom(t, t.position().add(way.scale(0.78 + (age > 144 ? (age - 144) * 0.05 : 0)))), yaw0(t));
            if (age >= KILL && p.state() != Butcher.State.KILL && age < 144) p.pose(Butcher.State.KILL);
            if (age >= 144) p.pose(Butcher.State.ROAM);
        } else {
            int n = age < SHUT[1] ? 0 : age < SHUT[2] ? 1 : 2;
            Vec3 way = along(t);
            double walked = n < 2 ? Math.min(age - SHUT[n], 17) * 0.035 : 0;
            Vec3 to = inRoom(t, t.position().add(way.scale(AT[n] - walked)));
            jump |= to.distanceToSqr(p.position()) > 0.25;
            put(p, to, yaw(way.scale(-1)));
            p.pose(Butcher.State.ROAM);
        }
        if (!jump) return;
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.yBodyRotO = p.yBodyRot;
        p.yHeadRotO = p.yHeadRot;
        p.clientAnimation = null;
    }

    /** Draws it, for the one person it comes for. */
    private static final class Comes extends EntityRenderer<Taken> {
        Comes(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public boolean shouldRender(Taken t, Frustum frustum, double x, double y, double z) {
            return t == mine() && t.puppet != null;
        }

        @Override
        public void render(Taken t, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            Proctor p = t.puppet;
            if (p == null || t != mine()) return;
            Vec3 from = t.getPosition(partial), at = new Vec3(Mth.lerp(partial, p.xo, p.getX()), Mth.lerp(partial, p.yo, p.getY()), Mth.lerp(partial, p.zo, p.getZ()));
            int there = LevelRenderer.getLightColor(t.level(), BlockPos.containing(at.add(0, 1.4, 0)));
            Minecraft.getInstance().getEntityRenderDispatcher().render(p, at.x - from.x, at.y - from.y, at.z - from.z, p.yBodyRot, partial, stack, buffers, there);
        }

        @Override
        public ResourceLocation getTextureLocation(Taken t) {
            return Halcyon.id("textures/entity/proctor.png");
        }
    }

    // ------------------------------------------------------------------ all the time

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || mc.isPaused()) return;
        Taken t = mine();
        if (t != null && !mc.options.getCameraType().isFirstPerson()) {
            if (before == null) before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (t == null && before != null) {
            mc.options.setCameraType(before);
            before = null;
        }
        if (t == null) {
            seen = null;
            return;
        }
        if (t != seen) {
            seen = t;
            yaw = me.getYRot();
            pitch = me.getXRot();
        }
        puppet(t);
        float to = t.state() == Taken.State.GAS ? yaw0(t) : t.getYRot(); // they end up looking where the camera does
        if (t.state() != Taken.State.GAS || t.age(0) > 36) {
            me.setYRot(me.getYRot() + Mth.wrapDegrees(to - me.getYRot()));
            me.setXRot(0);
            me.yRotO = me.getYRot();
            me.xRotO = 0;
        }
    }

    public static void camera(Entity who, float partial, Camera camera, Torn.Turn view) {
        Taken t = mine();
        if (t == null || who != Minecraft.getInstance().player) return;
        float a = t.age(partial);
        Vec3 feet = t.getPosition(partial);
        switch (t.state()) {
            case GAS -> {
                int falls = falls(t);
                float pane = yaw0(t), turn = ramp(a, 16, 36), drug = t.masked() ? ramp(a, Taken.NEEDLE + 4, Taken.DROP) : ramp(a, Taken.HISS + 34, Taken.FALL), cough = 0;
                if (!t.masked()) for (int at : new int[] {Taken.HISS + 30, Taken.HISS + 52, Taken.HISS + 74}) cough += Mth.sin(Mth.PI * ramp(a, at, at + 5)) + 0.6f * Mth.sin(Mth.PI * ramp(a, at + 6, at + 12));
                float y = yaw + Mth.wrapDegrees(pane - yaw) * turn, x = Mth.lerp(turn, pitch, -1), roll = drug * 9 * Mth.sin(a * 0.11f);
                y += drug * 11 * Mth.sin(a * 0.083f) + 0.6f * Mth.sin(a * 0.05f);
                x += cough * 15 + drug * 6 * Mth.sin(a * 0.13f + 1);
                float high = 1.62f - 0.10f * cough;
                Vec3 at = feet;
                if (t.masked()) { // a hand on the shoulder turns them round
                    float round = ramp(a, Taken.GRAB, Taken.GRAB + 7);
                    y += 180 * round;
                    x += -13 * round + 9 * Mth.sin(Mth.PI * ramp(a, Taken.NEEDLE, Taken.NEEDLE + 6));
                    roll += 6 * Mth.sin(Mth.PI * ramp(a, Taken.GRAB, Taken.GRAB + 10));
                } else {
                    float knees = ramp(a, 118, 133);
                    high -= 0.66f * knees + 0.05f * Mth.sin(Mth.PI * ramp(a, 130, 138));
                    x += 14 * knees;
                }
                float down = Mth.clamp((a - falls) / 15f, 0, 1);
                down *= down;
                Vec3 way = along(t);
                y += Mth.wrapDegrees(yaw(way) - y) * ramp(a, falls, falls + 15);
                high = Mth.lerp(down, high, 0.21f) + 0.05f * Mth.sin(Mth.PI * ramp(a, falls + 15, falls + 21));
                int n = a < SHUT[1] ? 0 : a < SHUT[2] ? 1 : 2;
                x = Mth.lerp(down, x, a < SHUT[0] ? -4 : n == 0 ? -9 : n == 1 ? -21 : -44);
                roll = Mth.lerp(down, roll, 74 + 2 * Mth.sin(a * 0.06f));
                view.to(at.add(0, high, 0), y, x, roll);
            }
            case DARK -> {
                float k = (a - Taken.DRAG) / (Taken.DRAGGED - Taken.DRAG), jerk = Mth.sin(a * 0.52f);
                view.to(t.corner().add(33.0 + 9 * k + 0.05 * jerk, 0.30 + 0.02 * jerk, 17.62), -90 + 5 * Mth.sin(a * 0.13f), -17 + 2 * jerk, -14 + 4 * Mth.sin(a * 0.26f));
            }
            case WAKE -> {
                float up = ramp(a, 34, 72), look = Mth.sin(Mth.PI * ramp(a, 14, 50));
                view.to(feet.add(0, Mth.lerp(up, 0.78f, 1.62f), 0), t.getYRot() + 34 * look, Mth.lerp(ramp(a, 6, 30), 38, 0) + 8 * Mth.sin(Mth.PI * up), 16 * (1 - ramp(a, 4, 40)) - 4 * Mth.sin(Mth.PI * up));
            }
        }
    }

    // ------------------------------------------------------------------ in front of their eyes

    /** 0 open, 1 shut. */
    private static float lids(Taken t, float a) {
        return switch (t.state()) {
            case GAS -> {
                float k = 0.45f * Mth.sin(Mth.PI * ramp(a, 128, 142)) + 0.30f * ramp(a, 150, 170);
                for (int at : SHUT) k = Math.max(k, a < at ? ramp(a, at - 7, at - 1) : 1 - 0.68f * ramp(a, at + 1, at + 8));
                yield Math.max(k, ramp(a, 207, Taken.GAS - 1));
            }
            case DARK -> Math.max(1 - 0.72f * ramp(a, Taken.DRAG, Taken.DRAG + 8), Math.max(ramp(a, Taken.DRAGGED - 8, Taken.DRAGGED), Mth.sin(Mth.PI * ramp(a, 47, 57))));
            case WAKE -> Math.max(1 - ramp(a, 4, 16), 0.9f * Mth.sin(Mth.PI * ramp(a, 18, 30)));
        };
    }

    private static void onGui(RenderGuiEvent.Pre event) {
        Taken t = mine();
        if (t == null) return;
        float a = t.age(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float drug = switch (t.state()) {
            case GAS -> t.masked() ? ramp(a, Taken.NEEDLE, Taken.NEEDLE + 30) : ramp(a, Taken.HISS + 6, Taken.FALL);
            case DARK -> 1;
            case WAKE -> 1 - ramp(a, 10, 60);
        };
        g.fill(0, 0, w, h, (int) (52 * drug) << 24 | (t.masked() ? 0x140A10 : 0x4A5A20));
        int bands = 26;
        for (int i = 0; i < bands; i++) { // dark comes in from the sides
            int c = (int) (30 * drug * (1 - i / (float) bands)) << 24, x = Math.round(w * 0.42f * (i + 1) / bands), y = Math.round(h * 0.42f * (i + 1) / bands);
            g.fill(0, 0, w, y, c);
            g.fill(0, h - y, w, h, c);
            g.fill(0, y, x, h - y, c);
            g.fill(w - x, y, w, h - y, c);
        }
        float shut = lids(t, a);
        if (shut <= 0.01f) return;
        int soft = h / 7, edge = Math.round((h / 2f + soft) * shut);
        g.fill(0, 0, w, edge - soft, 0xFF000000);
        g.fill(0, h - edge + soft, w, h, 0xFF000000);
        g.fillGradient(0, Math.max(0, edge - soft), w, edge, 0xFF000000, 0);
        g.fillGradient(0, h - edge, w, Math.min(h, h - edge + soft), 0, 0xFF000000);
        if (shut > 0.97f) g.fill(0, 0, w, h, 0xFF000000);
    }

    private static void onHand(RenderHandEvent event) {
        if (mine() != null) event.setCanceled(true);
    }

    private static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (mine() == null || event.getName().getNamespace().equals(Halcyon.MODID) || event.getName().equals(VanillaGuiLayers.CHAT)) return;
        event.setCanceled(true);
    }

    private static void onScreen(ScreenEvent.Opening event) {
        if (mine() != null && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    private static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (mine() == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** What others see while they still stand: a hand at the throat, and then no strength in anything. */
    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        Taken t = Taken.of(who);
        if (t == null) return;
        if (t.lies()) {
            model.head.xRot = 0.1f;
            model.head.yRot = 0.5f;
            model.hat.copyFrom(model.head);
            return;
        }
        if (t.state() != Taken.State.GAS) return;
        float a = t.age(partial), k = t.masked() ? ramp(a, Taken.GRAB, Taken.GRAB + 5) : ramp(a, Taken.HISS + 22, Taken.HISS + 30);
        model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, -2.0f);
        model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, -0.75f);
        model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, -0.5f + 0.2f * Mth.sin(a * 0.2f));
        model.head.xRot += 0.35f * k * Math.abs(Mth.sin(a * 0.15f));
        model.hat.copyFrom(model.head);
    }

    // ------------------------------------------------------------------ what is round a head

    private static final float UNIT = 0.0586f;

    /** at: the head, which way round the skeleton of art/creatures/body.py has it. */
    private static void trap(int left, float time, Matrix4f at, Matrix3f turn, MultiBufferSource buffers, int light) {
        Piece piece = PIECES.get("jawtrap");
        if (piece == null) return;
        for (org.joml.Quaternionf q : piece.pose.rotation) q.identity();
        float open = left < 0 ? Math.min(1, -left / 2f) : 0, ticks = left > 0 && left < 200 ? 1.2f * Mth.sin(time * 2.4f) : 0;
        piece.pose.turn("upper", -58 * open - Math.abs(ticks), 0, 0);
        piece.pose.turn("lower", 52 * open + Math.abs(ticks), 0, 0);
        piece.pose.solve();
        piece.mesh.skin(piece.pose, at, turn);
        piece.mesh.draw("body", buffers.getBuffer(piece.type()), light);
    }

    private static final class Worn extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Worn(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
            int left = player.getData(ModAttachments.JAW_TRAP);
            if (left == 0 || player.isInvisible() || player.isSpectator()) return;
            stack.pushPose();
            getParentModel().head.translateAndRotate(stack);
            stack.scale(1 / 0.9375f, -1 / 0.9375f, -1 / 0.9375f);
            stack.translate(0, -9.4f * UNIT, 0);
            trap(left, age, stack.last().pose(), new Matrix3f().set(new Matrix4f(stack.last().pose())).normal(), buffers, light);
            stack.popPose();
        }
    }

    /** Their own, at the edges of what they see. */
    private static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || !me.isAlive() || !mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != me || LastMoments.dying()) return;
        int left = me.getData(ModAttachments.JAW_TRAP);
        Taken t = mine();
        if (left == 0 || t != null && t.state() != Taken.State.WAKE) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = event.getCamera();
        Matrix4f at = new Matrix4f().rotate(camera.rotation()).rotateY(Mth.PI).translate(-0.12f, -0.835f, 0);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        trap(left, me.tickCount + partial, at, new Matrix3f(at), buffers, LevelRenderer.getLightColor(me.level(), BlockPos.containing(camera.getPosition())));
        buffers.endBatch(PIECES.get("jawtrap").type());
    }

    // ------------------------------------------------------------------ the bodies and the devices

    private static final class Things extends EntityRenderer<Fixture> {
        Things(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Fixture f, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            Piece piece = PIECES.get(switch (f.kind()) {
                case CADAVER -> f.state() < 1 ? "cadaver_sewn" : "cadaver"; // it stays shut until somebody has been all the way through it
                case TITHE -> "tithe";
                case SCALE -> "scale";
            });
            if (piece == null) return;
            float state = Mth.lerp(partial, f.shownBefore, f.shown);
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-f.getYRot()));
            if (f.kind() == Fixture.Kind.CADAVER) {
                if (f.state() > 0) HdTexture.ready(Halcyon.id("textures/entity/cadaver.png")); // what is seen when it comes open
                float push = Math.abs(f.state() - f.shown) > 0.01f ? 0.012f * Mth.sin((f.tickCount + partial) * 1.1f) : 0; // it moves with whoever is in it
                stack.translate(0, 0.135f + push, 0);
                stack.mulPose(Axis.XP.rotationDegrees(-90));
            }
            Matrix4f at = stack.last().pose();
            piece.mesh.skin(piece.pose, at, stack.last().normal());
            VertexConsumer out = buffers.getBuffer(piece.type());
            piece.mesh.draw("body", out, light);
            if (f.kind() == Fixture.Kind.SCALE) for (int i = 0; i < 3; i++) if (((int) f.state() >> i & 1) != 0) piece.mesh.draw("o" + i, out, light);
            if (f.kind() == Fixture.Kind.TITHE && state > 0.01f) {
                float low = 0.785f;
                Matrix4f full = new Matrix4f(at).translate(0, low, 0).scale(1, Math.min(1, state), 1).translate(0, -low, 0);
                piece.mesh.skin(piece.pose, full, stack.last().normal());
                piece.mesh.draw("blood", out, LightTexture.pack(Math.max(5, LightTexture.block(light)), LightTexture.sky(light)));
            }
            stack.popPose();
            super.render(f, yaw, partial, stack, buffers, light);
        }

        @Override
        protected boolean shouldShowName(Fixture f) {
            return false;
        }

        @Override
        public ResourceLocation getTextureLocation(Fixture f) {
            return Halcyon.id("textures/entity/cadaver.png");
        }
    }
}
