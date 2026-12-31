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
    /** The skins that stand there, and the one that is looked at. */
    private static List<Husk> skins = List.of();
    @Nullable private static Husk star;
    /** From where most of them can be seen at once, and how far back that is from what is looked at. */
    private static Vector3f all = new Vector3f(), middle = new Vector3f();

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
        skins = List.of();
        star = null;
        if (kind() == Kind.MOLT_WAKES) {
            skins = new ArrayList<>(mc.level.getEntitiesOfClass(Husk.class, new net.minecraft.world.phys.AABB(payload.base(), payload.base()).inflate(34, 8, 34), Husk::isAlive));
            skins.sort(Comparator.comparingInt(Entity::getId));
            star = skins.stream().filter(Husk::full).findFirst().orElse(skins.isEmpty() ? null : skins.get(0));
            survey(mc);
        }
    }

    private static void survey(Minecraft mc) {
        float best = -1;
        for (int i = 0; i < 24; i++) for (int far = 1; far <= 9; far += 2) {
            Vector3f way = v(Mth.sin(i * Mth.TWO_PI / 24), 0, Mth.cos(i * Mth.TWO_PI / 24)), at = new Vector3f(way).mul(far).add(0, 1.9f, 0), sum = new Vector3f();
            if (mc.level.clip(new ClipContext(now.base().add(0, 1.6, 0), world(new Vector3f(way).mul(far + 0.6f).add(0, 1.9f, 0)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;
            float much = 0;
            int n = 0;
            for (Husk h : skins) {
                Vector3f to = local(h.position()).sub(at).mul(1, 0, 1);
                float d = to.length();
                if (d < 1.8f && way.dot(to) < 0) much -= 0.5f; // right in front of it
                if (-way.dot(to) / d < 0.80f) continue;
                much += 1 / (3 + d);
                sum.add(local(h.position()));
                n++;
            }
            if (much <= best || n == 0) continue;
            best = much;
            all = at;
            middle = sum.div(n);
        }
    }

    private static Kind kind() { return now.kind().orElseThrow(); }

    @Nullable
    private static Entity boss() { return now == null || Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(now.boss()); }

    /** For scripted checks: how far it is, -1 before the first one and something large after it. */
    static int age() { return now != null ? age : last < 0 ? -1 : Integer.MAX_VALUE; }

    private static boolean mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return now != null && now.watch() && me != null && me.isAlive();
    }

    private static boolean leads(@Nullable Entity who) { return now != null && who != null && who.getId() == now.lead(); }

    private static float ramp(float t, float a, float b) { return Showing.ramp(t, a, b); }

    private static void close() {
        if (mine()) after = 0;
        now = null;
        skins = List.of();
        star = null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            now = null;
            FELL.clear();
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
            e.setPos(now.base());
            e.setYRot(now.yaw());
            e.yBodyRot = e.yBodyRotO = e.yHeadRot = e.yHeadRotO = now.yaw();
        }
        gobs(mc);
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

    /** One of the empty skins, which is not so empty just now. */
    static void skin(Husk h, HoundPose pose, float partial) {
        if (now == null || kind() != Kind.MOLT_WAKES || age >= Showing.GONE || !skins.contains(h)) return;
        float t = age + partial, at = h == star ? Showing.TURNS - 9 : Showing.TURNS + 5 + Math.floorMod(skins.indexOf(h) * 3, Math.max(1, skins.size())) * 3, k = ramp(t, at, at + 4);
        if (k <= 0) return;
        Vec3 to = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(h.position());
        float off = Mth.clamp(-Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90 - h.getYRot()), -150, 150), shiver = 2 * Mth.sin(t * 2.3f + h.getId()) * (1 - ramp(t, at + 4, at + 16));
        pose.turn("chest", 0, off * 0.35f * k, 0);
        pose.turn("head", -8 * k, off * 0.65f * k + shiver, 14 * k * (h.getId() % 2 == 0 ? 1 : -1));
    }

    // ------------------------------------------------------------------ places

    private static Vec3 world(Vec3 at) { return Showing.world(now.base(), now.yaw(), at); }

    private static Vec3 world(Vector3f at) { return world(new Vec3(at.x, at.y, at.z)); }

    private static Vector3f local(Vec3 at) {
        Vec3 d = at.subtract(now.base()).yRot(now.yaw() * Mth.DEG_TO_RAD);
        return new Vector3f((float) d.x, (float) d.y, (float) d.z);
    }

    private static Vector3f v(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }

    /** 1 as something hits, and gone some ticks later. */
    private static float hit(float t, float at, float lasts) { return t < at ? 0 : Math.max(0, 1 - (t - at) / lasts); }

    /** How far the one who does it is down on their knees. */
    private static float knees(float t) {
        return switch (kind()) {
            case MOLT_ENDS -> ramp(t, Showing.OUT - 9, Showing.OUT) * (1 - ramp(t, kind().falls + 2, kind().falls + 10));
            default -> 0;
        };
    }

    /** How far they lean towards it. */
    private static float lean(float t) {
        return switch (kind()) {
            case MOLT_ENDS -> {
                float hits = 0;
                for (int h : Showing.HITS) hits = Math.max(hits, ramp(t, h - 3, h) * (1 - ramp(t, h + 1, h + 5)));
                yield ramp(t, Showing.IN - 5, Showing.IN) * (1 - 0.8f * ramp(t, Showing.IN + 4, Showing.OPEN)) * (1 - ramp(t, Showing.OPEN, Showing.OPEN + 3)) + 0.9f * ramp(t, Showing.GRIP - 6, Showing.GRIP) * (1 - ramp(t, Showing.GRIP + 3, Showing.GRIP + 12)) + 0.35f * ramp(t, Showing.OUT, Showing.OUT + 5) * (1 - ramp(t, kind().falls, kind().falls + 6)) + 0.6f * hits;
            }
            default -> 0;
        };
    }

    private static Vector3f eye(float t) {
        Vec3 f = Showing.feet(kind(), t);
        return v(f.x, f.y + 1.62 - 0.62 * knees(t) - 0.12 * lean(t), f.z - 0.28 * lean(t));
    }

    private static Vector3f shoulder(float t, int way) {
        return own(t) ? eye(t).add(0.40f * way, -0.50f, 0.16f) : eye(t).add(0.31f * way, -0.30f, 0.05f); // their own would fill everything they see
    }

    // ------------------------------------------------------------------ the Molt

    /** How far its belly is open. It takes three pulls. */
    private static float open(float t) {
        return (ramp(t, Showing.IN + 4, Showing.IN + 8) + ramp(t, Showing.IN + 11, Showing.IN + 15) + ramp(t, Showing.IN + 18, Showing.OPEN)) / 3;
    }

    private static float depth = -1;

    /** The middle of its belly, on the outside, and which way that looks. */
    private static Vector3f belly(@Nullable Quaternionf turn) {
        if (!(boss() instanceof Molt m) || !(m.clientAnimation instanceof Mover mover)) return v(0, 1.9, 0.9);
        if (depth < 0) {
            float[] made = mover.mesh.made();
            for (int i = 0; i < made.length; i += 8) if (Math.abs(made[i]) < 0.05f && Math.abs(made[i + 1] - 1.05f) < 0.05f) depth = Math.max(depth, made[i + 2]);
        }
        if (turn != null) turn.set(mover.pose.globalRotation[mover.mesh.bone.get("spine")]);
        return mover.place("spine", 0, 1.05f, depth).mul(m.size());
    }

    /** The head of what is in there, and its feet. */
    private static Vector3f head(float t) {
        Vector3f in = belly(null).add(0, 0, -0.75f + 0.40f * ramp(t, Showing.OPEN, Showing.GRIP));
        float up = 0;
        for (int h : Showing.HITS) up = Math.max(up, ramp(t, h - 7, h - 3) * (1 - Mth.square(Mth.clamp((t - h + 3) / 3, 0, 1))));
        return in.lerp(v(0, 1.42, 2.05), ramp(t, Showing.GRIP + 2, Showing.GRIP + 10)).lerp(v(0, 0.20, 2.42), ramp(t, Showing.GRIP + 9, Showing.OUT)).add(0, 0.62f * up, 0.10f * up);
    }

    private static Vector3f tail(float t) {
        return belly(null).add(0, 1.3f, -0.75f).lerp(v(0.05, 1.75, 0.65), ramp(t, Showing.GRIP + 5, Showing.GRIP + 13)).lerp(v(0.16, 0.16, 0.95), ramp(t, Showing.GRIP + 12, Showing.OUT + 3));
    }

    private static final float YOUNG = 0.82f;

    private static void young(float t, PoseStack stack, MultiBufferSource buffers) {
        HoundMesh mesh = MoltRenderer.young();
        if (mesh == null || t < Showing.OPEN - 3 || t > kind().falls + 36) return;
        HoundPose pose = new HoundPose(mesh);
        boolean dead = t >= Showing.HITS[2];
        float fights = dead ? 0.35f * hit(t, Showing.HITS[2], 26) : ramp(t, Showing.OPEN, Showing.GRIP);
        pose.clip("hold", t / 44 % 1, 1);
        pose.turn("jaw", 26 * fights, 0, 0);
        pose.turn("head", -10, 16 * fights * Mth.sin(t * 0.9f), 10 * fights * Mth.sin(t * 0.7f));
        for (String s : new String[] {"l", "r"}) {
            float x = s.equals("l") ? 1 : -1;
            pose.turn("arm_" + s, 40 * fights * Mth.sin(t * 0.8f + x), 0, x * (18 + 30 * ramp(t, Showing.OUT, Showing.OUT + 6)));
            pose.turn("fore_" + s, 24 * fights * Mth.sin(t * 1.1f + 2 * x), 0, 0);
            pose.turn("thigh_" + s, 26 * fights * Mth.sin(t * 0.75f + 3 * x), 0, 0);
        }
        pose.solve();
        Vector3f head = head(t), up = new Vector3f(head).sub(tail(t)).normalize(), out = v(0, 0.8, 0.6);
        out.sub(new Vector3f(up).mul(out.dot(up))).normalize();
        Vector3f side = new Vector3f(up).cross(out), at = new Vector3f(pose.globalPosition[mesh.bone.get("head")]);
        stack.pushPose();
        stack.translate(head.x, head.y, head.z);
        stack.mulPose(new Matrix4f(side.x, side.y, side.z, 0, up.x, up.y, up.z, 0, out.x, out.y, out.z, 0, 0, 0, 0, 1).getNormalizedRotation(new Quaternionf()));
        stack.scale(YOUNG, YOUNG, YOUNG);
        stack.translate(-at.x, -at.y, -at.z);
        mesh.detail(stack.last().pose());
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        int light = light(0, 0.8, 2.2);
        var skin = buffers.getBuffer(MoltRenderer.youngLook());
        if (dead) { // there is not much left above the neck
            mesh.draw(body(mesh), skin, light);
            Vector3f neck = new Vector3f(pose.globalPosition[mesh.bone.get("neck")]);
            EndingRenderer.scrap(neck.add(0, 0.05f, 0), new Quaternionf(), 0.12f, stack.last(), buffers, light);
        } else mesh.draw("all", skin, light);
        stack.popPose();
    }

    private static int[] body;

    /** Everything but the head. */
    private static int[] body(HoundMesh mesh) {
        if (body == null) {
            Set<Integer> rest = new java.util.HashSet<>();
            for (int b = 0; b < mesh.boneCount; b++) if (b != mesh.bone.get("head") && b != mesh.bone.get("jaw")) rest.add(b);
            body = mesh.of("all", rest);
        }
        return body;
    }

    private static void wound(float t, PoseStack stack, MultiBufferSource buffers) {
        float open = open(t), in = ramp(t, Showing.IN - 1, Showing.IN + 2);
        if (in <= 0 || t > kind().falls + 40 || EndingRenderer.bones == null) return;
        Quaternionf turn = new Quaternionf();
        Vector3f at = belly(turn), out = v(0, 0, 1).rotate(turn);
        int light = light(at.x, at.y, at.z + 0.6);
        stack.pushPose();
        stack.translate(at.x - 0.04f * out.x, at.y - 0.04f * out.y, at.z - 0.04f * out.z);
        stack.mulPose(turn);
        stack.scale(0.35f + 1.35f * open, 1.25f, 0.5f);
        EndingRenderer.scrap(new Vector3f(), new Quaternionf().rotationX(Mth.HALF_PI), 0.44f * in, stack.last(), buffers, light);
        stack.popPose();
        for (int way = -1; way <= 1; way += 2) { // what is folded back
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(turn);
            stack.translate(way * (0.10f + 0.46f * open), 0, 0.02f);
            stack.mulPose(Axis.YP.rotationDegrees(way * 70 * open));
            stack.scale(0.45f, 1, 0.5f);
            EndingRenderer.scrap(new Vector3f(), new Quaternionf().rotationX(Mth.HALF_PI), 0.36f * in, stack.last(), buffers, light);
            stack.popPose();
        }
    }

    // ------------------------------------------------------------------ whoever does it

    /** Their hands. way: 1 for the right one, which is on its left, and -1. */
    private static Vector3f hand(float t, int way) {
        Vec3 f = Showing.feet(kind(), t);
        Vector3f rest = v(f.x + 0.36 * way, 0.85 - 0.45 * knees(t), f.z - 0.05);
        if (kind() != Kind.MOLT_ENDS) return rest;
        float open = open(t), shake = 0.014f * Mth.sin(t * 2.1f + way) * ramp(t, Showing.IN, Showing.IN + 4);
        Vector3f belly = belly(null), hand = new Vector3f(rest).lerp(v(f.x + 0.20 * way, 1.62, f.z - 0.42), ramp(t, 9, Showing.IN - 5));
        hand.lerp(new Vector3f(belly).add(0.07f * way, 0, -0.08f), ramp(t, Showing.IN - 4, Showing.IN));
        hand.add(0.50f * open * way, 0, 0.10f * open).add(shake, shake * 0.6f, 0);
        hand.lerp(head(t).add(0.12f * way, 0.03f, 0.06f), ramp(t, Showing.GRIP - 7, Showing.GRIP));
        return hand.lerp(rest, ramp(t, kind().falls + 2, kind().falls + 9));
    }

    private static int light(double x, double y, double z) {
        int a = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(world(new Vec3(x, y, z))));
        return LightTexture.pack(Math.max(LightTexture.block(a), 6), LightTexture.sky(a));
    }

    private static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || now == null || !kind().ends() || age < Showing.DARK) return;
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
                PartingView.limb(p, right, false, hand(t, way), shoulder(t, way), v(0.5 * way, -0.4, -0.2), own(t) ? 0.80f : 0.95f, 0, stack, buffers, light);
            }
        }
        if (kind() == Kind.MOLT_ENDS) {
            wound(t, stack, buffers);
            young(t, stack, buffers);
        }
        stack.popPose();
        buffers.endBatch();
    }

    /** What comes out with it. */
    private static void gobs(Minecraft mc) {
        if (kind() != Kind.MOLT_ENDS || mc.level == null) return;
        Vec3 out = world(new Vec3(0, 0, 1)).subtract(now.base());
        if (age >= Showing.OPEN && age < Showing.OUT && age % 3 == 0) Gobbets.spit(world(belly(null)), out.scale(0.08), age / 3 * 5 + now.boss());
        for (int i = 0; i < 3; i++) if (age == Showing.HITS[i]) for (int n = 0; n < 1 + 3 * i; n++) Gobbets.spit(world(v(0, 0.3, 2.42)), new Vec3((n % 3 - 1) * 0.07, 0.16, (n % 2 - 0.5) * 0.10), n * 7 + i);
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
        float t = age + partial, knees = knees(t), lean = lean(t);
        model.body.xRot = 0.42f * lean;
        for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
            leg.z += 4.4f * lean * (1 - knees);
            leg.xRot = Mth.lerp(knees, leg.xRot, 1.45f);
        }
        Vector3f to = look(t).sub(eye(t));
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
        stack.translate(at.x, at.y - 0.60 * knees(t), at.z);
    }

    private static boolean between(Vector3f at) {
        return Math.abs(at.x) < 1.5f && at.z > -1.5f && at.z < 4.2f;
    }

    private static void afterPlayer(RenderPlayerEvent.Post event) {
        if (now != null && leads(event.getEntity())) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ the pictures

    /** Whether it is seen from behind the eyes of whoever does it, by them. */
    private static boolean own(float t) {
        return leads(Minecraft.getInstance().player) && t < kind().falls + 3;
    }

    /** What the one who does it looks at. */
    private static Vector3f look(float t) {
        if (kind() != Kind.MOLT_ENDS) return v(0, 1.6, 0);
        return v(0, 3.0, 0.7).lerp(belly(null), ramp(t, 10, Showing.IN - 4)).lerp(head(t).mul(1, 0.8f, 1), ramp(t, Showing.OPEN - 2, Showing.GRIP)).lerp(v(0, 2.4, 1.2), ramp(t, kind().falls + 1, kind().falls + 8));
    }

    private static Vector3f mix(Vector3f a, Vector3f b, float t, float from, float to) {
        return a.lerp(b, Mth.clamp((t - from) / (to - from), 0, 1));
    }

    /** From where, and at what. */
    private static Vector3f[] shot(float t) {
        switch (kind()) {
            case MOLT_WAKES -> {
                if (star == null || t < 30) return new Vector3f[] {mix(v(-2.6, 1.5, 2.8), v(-1.0, 1.45, 2.2), t, 6, 30), v(middle.x, 1.25, middle.z)};
                if (t < Showing.TURNS + 4) {
                    Vec3 face = Vec3.directionFromRotation(0, star.getYRot()), side = face.yRot(Mth.HALF_PI);
                    float s = star.size();
                    Vector3f at = local(star.position().add(0, 1.56 * s, 0));
                    return new Vector3f[] {mix(local(star.position().add(face.scale(1.5 * s)).add(side.scale(0.45)).add(0, 1.5 * s, 0)), local(star.position().add(face.scale(0.72 * s)).add(side.scale(0.12)).add(0, 1.55 * s, 0)), t, 30, Showing.TURNS), at};
                }
                return new Vector3f[] {mix(new Vector3f(all), new Vector3f(all).lerp(v(middle.x, all.y, middle.z), 0.12f), t, Showing.TURNS + 4, Showing.GONE), v(middle.x, 1.25, middle.z)};
            }
            case MOLT_ENDS -> {
                if (t < Showing.OPEN + 3) return new Vector3f[] {mix(v(-2.7, 2.0, 3.6), v(-2.1, 1.9, 3.1), t, 6, Showing.OPEN), v(0, 1.9, 1.0)};
                if (t < Showing.OUT + 3) return new Vector3f[] {mix(v(2.5, 1.3, 3.5), v(2.3, 1.1, 3.9), t, Showing.OPEN, Showing.OUT), v(0, 1.3, 1.7)};
                if (t < kind().falls + 3) return new Vector3f[] {mix(v(-1.7, 0.6, 3.5), v(-1.5, 0.5, 3.3), t, Showing.OUT, kind().falls), v(0, 0.7, 2.6)};
                return new Vector3f[] {mix(v(4.0, 1.3, 6.6), v(4.4, 1.5, 7.2), t, kind().falls, kind().length), v(0, 1.9, 1.6).lerp(v(0, 0.9, 2.8), ramp(t, kind().falls + 6, kind().falls + 34))};
            }
        }
        return new Vector3f[] {v(0, 2, 6), v(0, 1.5, 0)};
    }

    /** Where it is looked at just now, for a little light to be put there. */
    @Nullable
    static Vec3 light(float partial) {
        if (!mine() || age < Showing.DARK || !kind().ends() && age >= Showing.GONE) return null;
        Vector3f[] shot = shot(age + partial);
        return world(new Vector3f(shot[1]).lerp(shot[0], 0.5f).add(0, 0.9f, 0));
    }

    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player || !mine() || age < Showing.DARK) return;
        float t = age + partial, shake = ClientConfig.SHAKE.get() ? 1 : 0.25f, roll = 0, nod = 0;
        boolean own = own(age);
        if (!kind().ends() && age >= Showing.GONE + 3) return;
        Vector3f from, to;
        if (own) {
            from = eye(t);
            to = look(t);
        } else {
            Vector3f[] shot = shot(t);
            from = shot[0];
            to = shot[1];
            roll = 0.7f * Mth.sin(t * 0.09f);
            nod = 0.4f * Mth.sin(t * 0.13f);
        }
        if (kind() == Kind.MOLT_ENDS) {
            float much = shake * (own ? 1 : 0.45f), tears = t < Showing.IN || t > Showing.OPEN ? 0 : 1;
            for (int h : Showing.HITS) nod += much * 5 * hit(t, h, 6);
            nod += much * (4 * hit(t, Showing.IN, 7) + 1.3f * tears * Mth.sin(t * 1.9f));
            roll += much * (4 * hit(t, Showing.OPEN, 10) * Mth.sin(t * 1.3f) + 1.5f * tears * Mth.sin(t * 1.4f));
            nod += shake * 4 * hit(t, kind().falls + 34, 10) * Mth.sin(t * 1.7f);
        }
        Vec3 at = world(from), way = world(to);
        if (!own) { // not from behind a wall
            var hit = mc.level.clip(new ClipContext(way, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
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
            else if (t >= Showing.GONE) dark = 1;
            bars = ramp(t, 0, Showing.DARK);
        }
        int strip = Math.round(h * 0.095f * bars);
        g.fill(0, 0, w, strip, 0xFF000000);
        g.fill(0, h - strip, w, h, 0xFF000000);
        if (dark > 0.01f) g.fill(0, 0, w, h, (int) (255 * Math.min(1, dark)) << 24);
    }
}
