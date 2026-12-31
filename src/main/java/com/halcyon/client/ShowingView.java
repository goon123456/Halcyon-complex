package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Husk;
import com.halcyon.entity.Molt;
import com.halcyon.entity.Showing;
import com.halcyon.entity.Showing.Kind;
import com.halcyon.limb.Arms;
import com.halcyon.network.ShowingPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.api.event.common.GunMeleeEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What {@link Showing} looks like. Everybody who watches gets the same pictures, only the one who finishes it does that from behind their own eyes.
 * Everything is worked out from the ticks since it began, in the places of {@link Showing}: x to the left of the boss, y up, z out in front of it.
 */
public final class ShowingView {
    @Nullable private static ShowingPayload now;
    private static int age, since, after = 1000, last = -1;
    /** What they looked through before. */
    @Nullable private static CameraType before;
    /** For each boss that was finished, how long it had been dead when it fell. */
    private static final Map<Integer, Integer> FELL = new HashMap<>();
    /** What is particular to this one. */
    private static BossScene scene;
    private static boolean put;

    private ShowingView() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ShowingView::onTick);
        bus.addListener(EventPriority.LOW, ShowingView::onInput);
        bus.addListener(EventPriority.HIGHEST, ShowingView::onUse);
        bus.addListener((GunShootEvent e) -> { if (e.getLogicalSide().isClient() && e.getShooter() == Minecraft.getInstance().player && mine()) e.setCanceled(true); });
        bus.addListener((GunMeleeEvent e) -> { if (e.getLogicalSide().isClient() && e.getShooter() == Minecraft.getInstance().player && mine()) e.setCanceled(true); });
        bus.addListener((ScreenEvent.Opening e) -> { if (mine() && e.getNewScreen() instanceof AbstractContainerScreen<?>) e.setCanceled(true); });
        bus.addListener(EventPriority.HIGHEST, (RenderHandEvent e) -> { if (mine()) e.setCanceled(true); });
        bus.addListener((RenderNameTagEvent e) -> { if (mine()) e.setCanRender(TriState.FALSE); });
        bus.addListener((RenderGuiLayerEvent.Pre e) -> { if (mine() && !e.getName().getNamespace().equals(Halcyon.MODID) && !e.getName().equals(VanillaGuiLayers.CHAT)) e.setCanceled(true); });
        bus.addListener(ShowingView::onGui);
        bus.addListener(EventPriority.LOWEST, ShowingView::onPlayer);
        bus.addListener(EventPriority.HIGHEST, ShowingView::afterPlayer);
        bus.addListener(ShowingView::onStage);
    }

    public static void on(ShowingPayload payload) {
        if (payload.kind().isEmpty()) {
            if (now == null || now.boss() != payload.boss()) return;
            if (kind().ends() && age < kind().falls && boss() instanceof LivingEntity e) FELL.put(e.getId(), e.deathTime);
            close();
            return;
        }
        boolean joins = now != null && now.boss() == payload.boss();
        now = payload;
        if (!joins) age = payload.age();
        last = 0;
        since = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (payload.watch() && mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
        if (joins) return;
        put = false;
        scene = switch (kind()) {
            case MOLT_WAKES, MOLT_ENDS -> new MoltScene();
            case LITTER_WAKES, LITTER_ENDS -> new LitterScene();
            case WARD_WAKES, WARD_ENDS -> new WardScene();
            case PAUNCH_WAKES, PAUNCH_ENDS -> new PaunchScene();
            case LONGMAN_WAKES, LONGMAN_ENDS -> new LongManScene();
        };
        scene.begins(mc);
    }

    static Kind kind() { return now.kind().orElseThrow(); }

    @Nullable
    static Entity boss() { return now == null || Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(now.boss()); }

    /** For scripted checks: how far it is, -1 before the first one and something large after it. */
    static int age() { return now != null ? age : last < 0 ? -1 : Integer.MAX_VALUE; }

    /** What there is of this sort going on with it, or null. */
    @Nullable
    static BossScene with(Entity e) { return now != null && now.boss() == e.getId() ? scene : null; }

    @Nullable
    static BossScene scene() { return scene; }

    static float time(float partial) { return age + partial; }

    @Nullable
    static ShowingPayload now() { return now; }

    private static boolean mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return now != null && now.watch() && me != null && me.isAlive();
    }

    private static boolean leads(@Nullable Entity who) { return now != null && who != null && who.getId() == now.lead(); }

    static float ramp(float t, float a, float b) { return Showing.ramp(t, a, b); }

    private static void close() {
        if (mine()) after = 0;
        now = null;
        scene = null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            now = null;
            scene = null;
            FELL.clear();
            LongManScene.HEADLESS.clear();
            LitterScene.BROKEN.clear();
        }
        if (now != null && !mc.isPaused()) {
            age++;
            since++;
            if (kind().ends() && age == kind().falls && boss() instanceof LivingEntity e) FELL.put(e.getId(), e.deathTime);
            if (age >= kind().length) close();
        } else if (!mc.isPaused()) after++;
        view(mc);
        if (now == null) return;
        if (kind().ends() && age >= Showing.DARK && boss() instanceof LivingEntity e) {
            if (!put && e instanceof Showing.Staged it) it.put(now.base(), now.yaw());
            put = true;
            e.setPos(now.base());
            e.setYRot(now.yaw());
            e.yBodyRot = e.yBodyRotO = e.yHeadRot = e.yHeadRotO = now.yaw();
        }
        scene.gobs(age);
        if (!mine()) return;
        LocalPlayer me = mc.player;
        me.setDeltaMovement(0, Math.min(0, me.getDeltaMovement().y), 0);
        if (!leads(me) || age < Showing.DARK) return;
        Vec3 at = world(Showing.feet(kind(), age));
        me.setPos(at.x, at.y, at.z);
        me.setDeltaMovement(Vec3.ZERO);
        me.setYRot(me.getYRot() + Mth.wrapDegrees(now.yaw() + 180 - me.getYRot()));
        me.setXRot(0);
        me.setYBodyRot(me.getYRot());
        me.setYHeadRot(me.getYRot());
    }

    /** Their own body is only drawn when the game itself thinks that they look at it from outside. */
    private static void view(Minecraft mc) {
        boolean on = mine() && age >= Showing.DARK && !LastMoments.dying();
        if (on) {
            CameraType want = own(age) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
            if (before == null) before = mc.options.getCameraType();
            if (mc.options.getCameraType() != want) mc.options.setCameraType(want);
        } else if (before != null) {
            mc.options.setCameraType(before);
            before = null;
        }
    }

    private static void onInput(MovementInputUpdateEvent event) {
        if (!mine()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    private static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!mine()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    // ------------------------------------------------------------------ what the boss does

    /** Whether it was finished by somebody, and so was on its knees already when it fell. */
    static boolean held(LivingEntity e) {
        return now != null && now.boss() == e.getId() && kind().ends() || FELL.containsKey(e.getId());
    }

    /** Ticks since it fell down dead. Below 0 for as long as somebody is still at it. */
    static float falls(LivingEntity e, float partial) {
        if (e.deathTime == 0) return 0;
        Integer fell = FELL.get(e.getId());
        if (fell != null) return Math.max(0, e.deathTime - fell + partial);
        if (now != null && now.boss() == e.getId() && kind().ends()) return -1;
        return e.deathTime - 1 + partial;
    }

    // ------------------------------------------------------------------ places

    static Vec3 world(Vec3 at) { return Showing.world(now.base(), now.yaw(), at); }

    static Vec3 world(Vector3f at) { return world(new Vec3(at.x, at.y, at.z)); }

    static Vector3f local(Vec3 at) {
        Vec3 d = at.subtract(now.base()).yRot(now.yaw() * Mth.DEG_TO_RAD);
        return new Vector3f((float) d.x, (float) d.y, (float) d.z);
    }

    static Vector3f v(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }

    /** 1 as something hits, and gone some ticks later. */
    static float hit(float t, float at, float lasts) { return t < at ? 0 : Math.max(0, 1 - (t - at) / lasts); }

    static Vector3f eye(float t) {
        Vec3 f = Showing.feet(kind(), t);
        return v(f.x, f.y + 1.62 - 0.62 * scene.knees(t) - 0.12 * scene.lean(t), f.z - 0.28 * scene.lean(t));
    }

    private static Vector3f shoulder(float t, int way) {
        return own(t) ? eye(t).add(scene.apart() * way, -1.25f * scene.apart(), 0.16f) : eye(t).add(0.31f * way, -0.30f, 0.05f); // their own would fill everything they see
    }

    // ------------------------------------------------------------------ whoever does it

    static int light(double x, double y, double z) {
        int a = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(world(new Vec3(x, y, z))));
        return LightTexture.pack(Math.max(LightTexture.block(a), 6), LightTexture.sky(a));
    }

    private static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || now == null || age < Showing.DARK) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = age + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack stack = event.getPoseStack();
        Vec3 origin = now.base().subtract(event.getCamera().getPosition());
        stack.pushPose();
        stack.translate(origin.x, origin.y, origin.z);
        stack.mulPose(Axis.YP.rotationDegrees(-now.yaw()));
        if (mc.level.getEntity(now.lead()) instanceof AbstractClientPlayer p && p.isAlive()) {
            Vec3 f = Showing.feet(kind(), t);
            int light = light(f.x, 1.2, f.z);
            for (int way = -1; way <= 1; way += 2) {
                boolean right = way > 0;
                if (Arms.lost(p) && (Arms.side(p) == HumanoidArm.RIGHT) == right) continue;
                PartingView.limb(p, right, false, scene.hand(t, way), shoulder(t, way), v(0.5 * way, -0.4, -0.2), own(t) ? 0.80f : 0.95f, 0, stack, buffers, light);
            }
        }
        scene.draw(t, stack, buffers);
        stack.popPose();
        buffers.endBatch();
    }

    // ------------------------------------------------------------------ how others see them

    /** An arm of a model that is drawn here instead, see PartingView. */
    private static final float NONE = 0.0008f;

    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        boolean on = leads(who) && age >= Showing.DARK;
        for (ModelPart arm : new ModelPart[] {model.leftArm, model.rightArm}) {
            if (on) arm.xScale = arm.yScale = arm.zScale = NONE;
            else if (arm.xScale == NONE) arm.xScale = arm.yScale = arm.zScale = 1;
        }
        if (!on) return;
        float t = age + partial, knees = scene.knees(t), lean = scene.lean(t);
        model.body.xRot = 0.42f * lean;
        for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
            leg.z += 4.4f * lean * (1 - knees);
            leg.xRot = Mth.lerp(knees, leg.xRot, 1.45f);
        }
        Vector3f to = scene.look(t).sub(eye(t));
        model.head.xRot = Mth.clamp((float) -Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)), -0.9f, 1.0f);
        model.head.yRot = Mth.clamp((float) Mth.atan2(to.x, -to.z), -0.9f, 0.9f);
        model.hat.copyFrom(model.head);
    }

    private static void onPlayer(RenderPlayerEvent.Pre event) {
        if (now == null || event.isCanceled()) return;
        if (!leads(event.getEntity())) {
            if (!mine() || age < Showing.DARK) return;
            Vec3 at = event.getEntity().getPosition(event.getPartialTick());
            if (at.add(0, 1, 0).distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 1.7 || kind().ends() && between(local(at))) event.setCanceled(true); // in the middle of the picture
            return;
        }
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        if (age < Showing.DARK) return;
        float t = age + event.getPartialTick();
        Vec3 at = world(Showing.feet(kind(), t)).subtract(event.getEntity().getPosition(event.getPartialTick()));
        stack.translate(at.x, at.y - 0.60 * scene.knees(t), at.z);
    }

    private static boolean between(Vector3f at) {
        return Math.abs(at.x) < 1.5f && at.z > -1.5f && at.z < 4.2f;
    }

    private static void afterPlayer(RenderPlayerEvent.Post event) {
        if (now != null && leads(event.getEntity())) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ the pictures

    /** Whether it is seen from behind the eyes of whoever does it, by them. */
    static boolean own(float t) {
        return leads(Minecraft.getInstance().player) && t < kind().falls + 3 && scene.own(t);
    }

    /** Where it is looked at just now, for a little light to be put there. */
    @Nullable
    static Vec3 light(float partial) {
        if (!mine() || age < Showing.DARK || !kind().ends() && age >= kind().gone()) return null;
        Vector3f[] shot = scene.shot(age + partial);
        return world(new Vector3f(shot[1]).lerp(shot[0], 0.5f).add(0, 0.9f, 0));
    }

    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player || !mine() || age < Showing.DARK) return;
        float t = age + partial, shake = ClientConfig.SHAKE.get() ? 1 : 0.25f, roll = 0, nod = 0;
        boolean own = own(age);
        if (!kind().ends() && age >= kind().gone() + 3) return;
        Vector3f from, to;
        if (own) {
            from = eye(t);
            to = scene.look(t);
        } else {
            Vector3f[] shot = scene.shot(t);
            from = shot[0];
            to = shot[1];
            roll = 0.7f * Mth.sin(t * 0.09f);
            nod = 0.4f * Mth.sin(t * 0.13f);
        }
        float much = shake * (own ? 1 : 0.45f), falls = scene.lands();
        nod += much * scene.nod(t);
        roll += much * scene.roll(t);
        if (falls > 0) nod += shake * 4 * hit(t, falls, 10) * Mth.sin(t * 1.7f);
        Vec3 at = world(from), way = world(to);
        if (!own) { // not from behind a wall
            var hit = mc.level.clip(new ClipContext(way.add(at.subtract(way).normalize().scale(scene.inside())), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != HitResult.Type.MISS) at = hit.getLocation().add(way.subtract(at).normalize().scale(0.3));
        }
        Vec3 d = way.subtract(at);
        turn.to(at, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG) + nod, roll);
    }

    /** Dark while everybody is put where they belong, and strips above and below for as long as nobody can do anything. */
    private static void onGui(RenderGuiEvent.Pre event) {
        if (LastMoments.dying()) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), dark, bars;
        if (!mine()) {
            if (now != null || after > 8) return;
            dark = bars = 1 - Mth.clamp((after + partial) / 7, 0, 1);
        } else {
            float t = age + partial;
            dark = t < Showing.DARK ? t / (Showing.DARK - 1) : 1 - ramp(t, Showing.DARK + 1, Showing.LIGHT);
            if (since < t - 1) dark = Math.max(dark, 1 - ramp(since + partial, 1, 6)); // came in halfway
            if (kind().ends()) dark = Math.max(dark, ramp(t, kind().length - 8, kind().length - 1));
            else if (t >= kind().gone()) dark = 1;
            bars = ramp(t, 0, Showing.DARK);
        }
        int strip = Math.round(h * 0.095f * bars);
        g.fill(0, 0, w, strip, 0xFF000000);
        g.fill(0, h - strip, w, h, 0xFF000000);
        if (dark > 0.01f) g.fill(0, 0, w, h, (int) (255 * Math.min(1, dark)) << 24);
    }
}
