package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import com.halcyon.entity.Fallen;
import com.halcyon.entity.Surgery;
import com.halcyon.hunt.Down;
import com.halcyon.network.SurgeryPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** What it is like to lie on a table with eggs in you, and to be the one who has to get them out: bent over it, with the tool where they look. */
public final class SurgeryView {
    private static PostChain blur;
    private static int width, height;
    private static boolean broken, held, face;
    @Nullable private static Operating hand;
    @Nullable private static Bound on;
    /** From the camera to the chest, as it was last drawn. */
    @Nullable private static Matrix4f body;
    /** 0 to 1: how far they have bent over it. */
    private static float bent, nap = 5, napping;
    private static float fromYaw, fromPitch;
    private static long last;
    private static boolean slung, hauled;
    private static float hauledYaw;
    private static int beat;

    private SurgeryView() {}

    static void reload(ResourceManager resources) {
        if (blur != null) blur.close();
        blur = null;
        broken = false;
    }

    /** From the server: the scalpel is theirs, or it is not any more. */
    public static void on(SurgeryPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (p.act() == SurgeryPayload.Act.PUT_DOWN) hand = null;
        else if (p.act() == SurgeryPayload.Act.TAKE_UP && mc.level.getEntity(p.table()) instanceof Surgery s) {
            boolean own = s.occupant() == mc.player;
            Vec3 to = mc.player.position().subtract(s.position()).yRot(s.getYRot() * Mth.DEG_TO_RAD);
            hand = new Operating(s, own, to.x < 0 ? -1 : 1);
            bent = 0;
            body = null;
            fromYaw = mc.player.getYRot();
            fromPitch = mc.player.getXRot();
            if (own) {
                over = 0.2f;
                steer(mc.player, false);
            } else look(mc.player, eye(hand).vectorTo(s.out(hand.y * Operating.SIZE, 0.28, -Chest.restY(hand.x))));
        }
    }

    @Nullable
    static Operating at(@Nullable Surgery s) {
        return hand != null && hand.on == s ? hand : null;
    }

    static void seen(Surgery s, Matrix4f chest) {
        if (at(s) != null) body = chest;
    }

    /** By themselves they look straight down on it, from this far and with this lens, a little from above their head. Their feet are at the top. */
    private static final float NEAR = 0.54f, LENS = 57, TILT = 8;
    /** What they look at then, along the line. It goes along with the hand, so that the whole line is there, and the dish when they need it. */
    private static float over = 0.2f;
    /** How far the hand goes for each degree of the mouse. */
    private static final float PER = 0.04f;

    /** Where their eyes are, bent over it: from the side, or right over it. */
    private static Vec3 eye(Operating h) {
        if (!h.alone) return h.on.out(0.25 * h.side, 0.72, -0.45);
        float tilt = TILT * Mth.DEG_TO_RAD;
        return h.on.out(0, 0.28 + NEAR * Mth.cos(tilt), -Chest.restY(over) - NEAR * Mth.sin(tilt));
    }

    /** They hold still, and the mouse moves only the hand. */
    private static void steer(LocalPlayer me, boolean listens) {
        float rest = hand.on.getYRot(), right = Mth.wrapDegrees(me.getYRot() - rest), down = me.getXRot() - 45;
        me.setYRot(me.getYRot() - right);
        me.setXRot(45);
        me.yRotO = me.getYRot();
        me.xRotO = 45;
        if (!listens) return;
        hand.toX = Mth.clamp(hand.toX - down * PER, -1.1f, 1.6f);
        hand.toY = Mth.clamp(hand.toY + right * PER * (hand.on.behind() ? 1 : -1), -0.95f, 0.95f);
    }

    private static void look(LocalPlayer me, Vec3 way) {
        float yaw = me.getYRot() + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - me.getYRot());
        me.setYRot(yaw);
        me.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        me.yRotO = yaw;
        me.xRotO = me.getXRot();
    }

    @Nullable
    private static Surgery lies() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() && me.getVehicle() instanceof Surgery s ? s : null;
    }

    /** They are down, and nobody has them on a table yet. */
    @Nullable
    private static Fallen fallen() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() && me.getVehicle() instanceof Fallen f ? f : null;
    }

    /** What is left in them while they are down, 0 to 1. */
    private static float blood(LocalPlayer me) {
        return Mth.clamp(me.getData(ModAttachments.BLEEDING) / (float) Down.full(), 0, 1);
    }

    /** What it is to lie there: their own heart, slower and slower, and the floor going by. */
    private static void lie(Minecraft mc) {
        Fallen f = fallen();
        boolean up = f != null && f.lifted();
        if (up && !slung) look(mc.player, Vec3.directionFromRotation(35, f.holder().yBodyRot + 180)); // down their back
        else if (!up && slung && f != null) look(mc.player, Vec3.directionFromRotation(-35, f.getYRot()));
        slung = up;
        if (f != null && f.dragged()) {
            if (!hauled) look(mc.player, Vec3.directionFromRotation(20, f.getYRot()));
            else if (!Float.isNaN(hauledYaw)) mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(f.getYRot() - hauledYaw));
            hauledYaw = f.getYRot();
        }
        hauled = f != null && f.dragged();
        if (f == null || f.asleep() || mc.isPaused()) return;
        if (--beat > 0) return;
        float left = blood(mc.player);
        beat = 16 + (int) (18 * (1 - left));
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(ModSounds.HEARTBEAT.get(), 0.75f + 0.15f * left, 0.35f + 0.5f * (1 - left)));
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (hand != null && (mc.player == null || !mc.player.isAlive() || hand.on.isRemoved() || hand.on.occupant() == null || LastMoments.dying())) hand = null;
        if (hand != null) hand.tick();
        if (mc.player != null) lie(mc);
        Bound in = Bound.of(mc.player);
        boolean down = in instanceof Surgery x && x.behind();
        if (in != null && in.lying() && (in != on || down != face)) look(mc.player, down ? Vec3.directionFromRotation(48, in.getYRot() + 180) : Vec3.directionFromRotation(in instanceof Fallen ? 12 : 38, in.getYRot())); // down along themselves, or at the floor
        face = down;
        on = in != null && in.lying() ? in : null;
        Surgery s = lies();
        boolean use = mc.options.keyUse.isDown() && mc.screen == null;
        if (s != null && !s.wound() && hand == null && use && !held && s.tickCount > 12) PacketDistributor.sendToServer(new SurgeryPayload(s.getId(), SurgeryPayload.Act.TAKE_UP, 0));
        held = use;
    }

    /** Either button is the hand. Nothing else hears of it, guns included. */
    static void onMouse(InputEvent.MouseButton.Pre event) {
        if (hand == null || Minecraft.getInstance().screen != null || event.getButton() > 1) return;
        boolean down = event.getAction() == GLFW.GLFW_PRESS;
        if (Operating.auto.equals("off")) hand.press(down);
        if (down) event.setCanceled(true);
    }

    /** Whoever bends over somebody stands still, until they step back from it. */
    static void onInput(MovementInputUpdateEvent event) {
        if (hand == null || hand.alone) return;
        var in = event.getInput();
        if (in.shiftKeyDown || in.jumping) {
            PacketDistributor.sendToServer(new SurgeryPayload(hand.on.getId(), SurgeryPayload.Act.PUT_DOWN, 0));
            hand = null;
        }
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    /** Bends over, and moves the hand to where they look now. Once a frame. */
    public static void camera(float partial, Camera camera, Torn.Turn view) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Math.min(0.4f, (now - last) / 1000f);
        last = now;
        if (hand == null || mc.player == null) return;
        bent = Math.min(1, bent + dt * 2.2f);
        float k = bent * bent * (3 - 2 * bent), t = hand.clock;
        if (hand.alone) {
            if (!mc.isPaused()) steer(mc.player, k > 0.6f && Operating.auto.equals("off"));
            over += (Mth.clamp(0.2f + 0.55f * Math.max(0, hand.x - 0.5f), 0.2f, 0.65f) - over) * (1 - (float) Math.exp(-dt * 4));
        } else if (!Operating.auto.equals("off") && body != null) { // for checks: they look where it goes
            Vector3f to = body.transformPosition(new Vector3f(hand.y * Operating.SIZE, Chest.restY(hand.x), Operating.SKIN));
            look(mc.player, new Vec3(to));
        } else if (aimed != null && body != null) look(mc.player, new Vec3(body.transformPosition(aimed.at(now))));
        float yaw = hand.alone ? hand.on.getYRot() : mc.player.getViewYRot(partial), pitch = hand.alone ? 90 - TILT : mc.player.getViewXRot(partial), shake = hand.jolt * hand.jolt;
        float weak = hand.alone ? 1 - 0.7f * hand.on.vitals() : 0;
        Vec3 at = camera.getPosition().lerp(eye(hand), k).add(0, 0.006 * Mth.sin(t * 1.7f), 0);
        view.to(at, fromYaw + Mth.wrapDegrees(yaw - fromYaw) * k + 2.5f * shake * Mth.sin(t * 47), Mth.lerp(k, fromPitch, pitch) + 2.5f * shake * Mth.sin(t * 39), 5 * weak * Mth.sin(t * 0.7f));
        if (mc.isPaused()) return;
        if (!hand.alone && body != null && k > 0.6f && Operating.auto.equals("off")) {
            Matrix4f in = new Matrix4f(body).invert();
            Vector3f from = in.transformPosition(new Vector3f()), way = in.transformDirection(new Vector3f(camera.getLookVector()));
            float far = way.z > -0.01f ? 3 : (Operating.SKIN - from.z) / way.z;
            hand.toX = Mth.clamp(Chest.px(from.y + way.y * far), -1.6f, 1.6f);
            hand.toY = Mth.clamp((from.x + way.x * far) / Operating.SIZE, -0.95f, 0.95f);
        }
        if (k > 0.6f) hand.frame(dt);
    }

    /** For checks: their head turns from one place on whoever lies there to another, like somebody's who moves the mouse. In seconds. */
    private record Aim(float x0, float y0, float x1, float y1, long from, float takes) {
        Vector3f at(long now) {
            float k = Mth.clamp((now - from) / 1000f / takes, 0, 1);
            return new Vector3f(Mth.lerp(k, y0, y1) * Operating.SIZE, Chest.restY(Mth.lerp(k, x0, x1)), Operating.SKIN);
        }
    }

    @Nullable private static Aim aimed;

    static void aim(float x, float y, float takes) {
        aimed = hand == null ? null : new Aim(hand.toX, hand.toY, x, y, Util.getMillis(), takes);
    }

    static String tells() {
        return hand == null ? "nobody" : String.format("at %.2f %.2f wants %.2f %.2f holds %d gone %d down %s vitals %.2f out %s", hand.x, hand.y, hand.toX, hand.toY, hand.holding, hand.gone, hand.down, hand.on.vitals(), hand.on.out(0));
    }

    /** For checks: how far the one with the scalpel has got. */
    static boolean check(String what) {
        if (hand == null) return what.equals("DONE");
        int out = 0;
        for (int i = 0; i < Surgery.EGGS; i++) if (hand.on.out(i)) out++;
        return switch (what) {
            case "CUT" -> hand.cut > 0.45f;
            case "OPEN" -> hand.cut >= 1;
            case "HOLD" -> hand.holding >= 0 && hand.x > 0.3f;
            case "TIE" -> hand.tying() && (hand.on.putsIn() ? hand.holding > 0 && hand.x > 0 : true);
            case "TIED" -> hand.on.behind() && hand.on.out(2) && hand.on.out(3);
            case "THREE" -> out >= 3 && hand.holding >= 0;
            case "EMPTY" -> hand.on.empty() && hand.on.closed(1);
            default -> false;
        };
    }

    static void onFov(ViewportEvent.ComputeFov event) {
        if (hand != null && event.usedConfiguredFov()) event.setFOV(hand.alone ? Mth.lerp(bent, event.getFOV(), LENS) : event.getFOV() * (1 - 0.18 * bent));
    }

    // ------------------------------------------------------------------ what is not drawn meanwhile

    private static boolean lying(@Nullable Entity who) {
        return who != null && who.isAlive() && Bound.of(who) != null && Bound.of(who).lying();
    }

    static void onHand(RenderHandEvent event) {
        if (hand != null || lying(Minecraft.getInstance().player)) event.setCanceled(true);
    }

    /** BoundRenderer draws them. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (lying(event.getEntity())) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (lying(event.getEntity())) event.setCanRender(TriState.FALSE);
    }

    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (hand == null && lies() == null && fallen() == null || event.getName().equals(VanillaGuiLayers.CHAT) || event.getName().equals(VanillaGuiLayers.DEBUG_OVERLAY)) return;
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------ what they can still see

    /** Whoever is open sees little, and whoever does it themselves even less: all of it is soft, the wound and the tool too, and they keep fading. */
    static void onGui(RenderGuiEvent.Pre event) {
        if (fallen() != null && !LastMoments.dying()) fading(event.getGuiGraphics(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        Surgery s = lies();
        if (s == null || LastMoments.dying()) return;
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), t = s.tickCount + partial, low = 1 - s.vitals(), soft = 0;
        int w = g.guiWidth(), h = g.guiHeight();
        if (hand != null && hand.alone) soft = 1.5f + 0.7f * Mth.sin(t * 0.045f) + 1.8f * low + 2 * hand.jolt;
        else if (s.cutOpen()) soft = 2.5f + 6 * low + 2.5f * Math.max(0, Mth.sin(t * 0.09f));
        if (hand != null && hand.alone && s.behind()) soft *= 0.55f; // enough to see what beats
        float numb = com.halcyon.infection.Numb.of(Minecraft.getInstance().player);
        soft *= 1 - 0.5f * numb;
        if (soft <= 0) return;
        float dt = Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() / 20f;
        if (hand != null) {
            nap -= dt;
            if (nap < 0) { // they are not always there
                nap = (5.5f + 4 * RandomSource.create().nextFloat()) * (1 + 2 * numb); // it is the pain that does it
                napping = 1;
            }
        }
        napping = Math.max(0, napping - dt * 1.25f);
        if (hand != null && hand.alone && s.behind()) mirror(g, w, h, t);
        float dark = Math.min(1, Mth.sin(Mth.PI * napping) * 0.8f);
        blur(g, soft + 5 * dark, partial);
        int lid = Math.round(h * 0.45f * dark);
        if (dark > 0.02f) for (int i = 0; i < 6; i++) {
            int e = lid + i * h / 40, a = (int) (230 * dark * (1 - i / 6f)) << 24;
            g.fill(0, 0, w, e, a);
            g.fill(0, h - e, w, h, a);
        }
        g.fill(0, 0, w, h, (int) (170 * low * low * (0.75f + 0.25f * Mth.sin(t * 0.2f))) << 24 | 0x080000);
    }

    /** Whoever is down sees worse as it runs out of them, a little at every beat, and in the end only the middle. */
    private static void fading(GuiGraphics g, float partial) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (Fallen.asleep(me)) { // nothing at all, or everything
            if (!fallen().strapped()) g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xF8000000);
            return;
        }
        float low = 1 - blood(me), t = me.tickCount + partial, pulse = 0.5f + 0.5f * Mth.sin(t * 0.09f);
        int w = g.guiWidth(), h = g.guiHeight();
        blur(g, (1.2f + 5 * low * low + (1 + 2 * low) * pulse) * (1 - 0.35f * com.halcyon.infection.Numb.of(me)), partial);
        g.fill(0, 0, w, h, (int) (200 * low * low * (0.7f + 0.3f * pulse)) << 24 | 0x080000);
        int deep = (int) (h * (0.16f + 0.30f * low));
        for (int i = 0; i < 24; i++) { // from the edges
            int a = (int) (Math.min(1, 0.35f + 0.65f * low) * 38 * (1 - i / 24f)) << 24, e = deep * (i + 1) / 24, s = e * w / Math.max(1, h);
            g.fill(0, 0, w, e, a);
            g.fill(0, h - e, w, h, a);
            g.fill(0, e, s, h - e, a);
            g.fill(w - s, e, w, h - e, a);
        }
    }

    /** Round, on an arm that does not hold quite still. Nothing but the glass shows anything. */
    private static void mirror(GuiGraphics g, int w, int h, float t) {
        float r = h * 0.50f, cx = w / 2f + 2 * Mth.sin(t * 0.03f), cy = h / 2f + 1.5f * Mth.sin(t * 0.041f);
        for (int y = 0; y < h; y++) {
            float d = Math.abs(y + 0.5f - cy), in = d < r ? Mth.sqrt(r * r - d * d) * 1.12f : 0, rim = d < r + 7 ? Mth.sqrt((r + 7) * (r + 7) - d * d) * 1.12f : 0;
            int a = Math.round(cx - in), b = Math.round(cx + in), c = Math.round(cx - rim), e = Math.round(cx + rim), s = (int) (52 + 40 * Mth.sin(y * 0.021f + 0.8f));
            g.fill(0, y, c, y + 1, 0xFF040405);
            g.fill(e, y, w, y + 1, 0xFF040405);
            g.fill(c, y, a, y + 1, 0xFF000000 | s << 16 | s << 8 | s + 3);
            g.fill(b, y, e, y + 1, 0xFF000000 | s * 2 / 3 << 16 | s * 2 / 3 << 8 | s * 2 / 3 + 3);
        }
    }

    /** Everything that has been drawn so far goes soft. radius in pixels of a screen 480 high. */
    private static void blur(GuiGraphics g, float radius, float partial) {
        if (broken || radius < 0.5f) return;
        g.flush();
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (blur == null) {
                blur = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, ResourceLocation.withDefaultNamespace("shaders/post/blur.json"));
                width = 0;
            }
            if (width != main.width || height != main.height) blur.resize(width = main.width, height = main.height);
        } catch (Exception e) {
            Halcyon.LOGGER.error("The blur could not be loaded, so it is off", e);
            broken = true;
            return;
        }
        blur.setUniform("Radius", Math.min(24, radius * main.height / 480f));
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        blur.process(partial);
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }
}
