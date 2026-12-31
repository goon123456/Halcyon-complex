package com.halcyon.client;

import com.halcyon.lift.Parting;
import com.halcyon.lift.Rush;
import com.halcyon.network.RushPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.bus.api.EventPriority;

/** {@link Rush} from beside the doors: all of them come down the hallway and past, themselves among them, and then it is their own eyes again and the doors are before them. */
public final class RushView {
    /** Beside the doors, near the floor. */
    private static final Vec3 STANDS = new Vec3(2.35, 0.8, 5.3);
    @Nullable private static RushPayload now;
    private static int age, cut, ends;

    private RushView() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(RushView::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RushView::onInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RushView::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RushView::onHand);
        NeoForge.EVENT_BUS.addListener(RushView::onScreen);
        NeoForge.EVENT_BUS.addListener(RushView::onName);
        NeoForge.EVENT_BUS.addListener(RushView::onGui);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RushView::onPlayer);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RushView::afterPlayer);
    }

    public static void on(RushPayload payload) {
        now = payload;
        age = 0;
        cut = Rush.cut(payload.from());
        ends = Rush.ends(payload.from());
        Minecraft mc = Minecraft.getInstance();
        if (mine() && mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
        if (mine()) put(mc.player);
    }

    private static int number(@Nullable Entity who) { return now == null || who == null ? -1 : now.who().indexOf(who.getId()); }

    static boolean mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() && number(me) >= 0;
    }

    /** Whether they see themselves from outside. */
    public static boolean outside() { return mine() && age < cut; }

    private static Vec3 world(Vec3 at) { return Parting.world(now.middle(), now.facing(), at); }

    private static Vec3 feet(int i, float t) { return Rush.feet(t, now.from().get(i), i); }

    private static void put(LocalPlayer me) {
        Vec3 at = world(feet(number(me), age));
        me.setPos(at.x, at.y, at.z);
        me.setDeltaMovement(Vec3.ZERO);
        float yaw = (age < cut ? now.facing().getOpposite() : now.facing()).toYRot();
        me.setYRot(yaw);
        me.setXRot(0);
        me.setYBodyRot(yaw);
        me.setYHeadRot(yaw);
        me.yBodyRotO = me.yHeadRotO = me.yRotO = yaw;
        me.xRotO = 0;
        if (age < cut) me.walkAnimation.setSpeed(1.6f); // the game thinks they stand still, and takes some of it away again
    }

    /** For scripted checks: like PartingView. */
    static int age() { return now != null ? age : ends > 0 ? Integer.MAX_VALUE : -1; }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (now == null || mc.isPaused()) return;
        if (mc.player == null || mc.level == null || ++age >= ends) {
            now = null;
            return;
        }
        if (mine()) put(mc.player);
    }

    // ---- nothing they press does anything
    static void onInput(MovementInputUpdateEvent event) {
        if (!mine()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!mine()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onScreen(ScreenEvent.Opening event) {
        if (mine() && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    static void onHand(RenderHandEvent event) {
        if (outside()) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (mine() && number(event.getEntity()) >= 0 || Daylight.playing()) event.setCanRender(TriState.FALSE);
    }

    // ---- the view
    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        if (entity != Minecraft.getInstance().player || !mine()) return;
        float t = age + partial;
        if (age >= cut) { // out of breath, and turned round
            Vec3 eye = world(feet(number(entity), t).add(0, 1.62 + 0.02 * Mth.sin(t * 0.5f), 0));
            turn.to(eye, now.facing().toYRot(), 3 + 1.5f * Mth.sin(t * 0.5f), 0);
            return;
        }
        Vec3 all = Vec3.ZERO;
        for (int i = 0; i < now.from().size(); i++) all = all.add(feet(i, t));
        all = all.scale(1.0 / now.from().size());
        Vec3 at = STANDS.add(0, 0, -0.5 * Parting.ramp(t, 0, cut)), to = new Vec3(all.x * 0.6, 1.05, Math.max(2.6, all.z)), way = world(to).subtract(world(at));
        turn.to(world(at), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG), 2.5f);
    }

    /** Where they are to the hair, and not where the game last heard they were. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        int i = number(event.getEntity());
        if (i < 0 || event.isCanceled()) return;
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        Vec3 off = world(feet(i, age + event.getPartialTick())).subtract(event.getEntity().getPosition(event.getPartialTick()));
        stack.translate(off.x, off.y, off.z);
    }

    static void afterPlayer(RenderPlayerEvent.Post event) {
        if (number(event.getEntity()) >= 0) event.getPoseStack().popPose();
    }

    static void onGui(RenderGuiEvent.Pre event) {
        if (!mine() || LastMoments.dying()) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        float t = age + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.095f * (1 - Parting.ramp(t, ends - 10, ends)));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float black = age < cut ? 1 - Parting.ramp(t, 0, 3) : 1 - Parting.ramp(t, cut, cut + 4);
        if (black > 0.01f) g.fill(0, 0, w, h, (int) (black * 255) << 24);
        g.flush();
    }
}
