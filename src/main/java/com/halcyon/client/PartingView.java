package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.lift.Parting;
import com.halcyon.lift.Parting.Kind;
import com.halcyon.limb.Arms;
import com.halcyon.limb.Severed;
import com.halcyon.network.PartingPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.api.event.common.GunShootEvent;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What {@link Parting} looks like: from inside the car, from outside, and for anybody who stands by. The arms of the two are not those of their
 * models but are drawn from shoulder to hand, so that the hands really meet, and both of them see the same ones.
 * Everything is worked out from the ticks since it began, in the places of {@link Parting}: x left, y up, z out through the doors.
 */
public final class PartingView {
    @Nullable private static PartingPayload now;
    private static int age;
    private static int last = Integer.MAX_VALUE;

    private PartingView() {}

    public static void on(PartingPayload payload) {
        if (payload.kind().isEmpty()) {
            if (now != null && now.middle().equals(payload.middle())) now = null;
            return;
        }
        now = payload;
        age = 0;
        Kind kind = payload.kind().get();
        last = switch (kind) {
            case ARM -> Parting.CALM;
            case TAKEN -> Parting.EATEN + 26;
            case HAULED -> payload.run() + 32;
            case SLIP, ALONE -> payload.deadly() ? Parting.DIES + 4 : 112;
            case CLAW -> Parting.CLAWED + 10;
        };
        Minecraft mc = Minecraft.getInstance();
        if (mine() && mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
    }

    private static Kind kind() { return now.kind().orElseThrow(); }

    /** For scripted checks: how far it is, -1 before the first one and something large after it. */
    static int age() { return now != null ? age : last == Integer.MAX_VALUE ? -1 : Integer.MAX_VALUE; }

    private static int ends(boolean inside) {
        return switch (kind()) {
            case ARM -> inside ? Parting.CALM : Parting.DIES;
            case TAKEN -> inside ? Parting.EATEN + 26 : Parting.EATEN;
            case SLIP, ALONE -> inside ? 92 : last;
            default -> last;
        };
    }

    /** 1 for the one in the car, -1 for the one outside, 0 for anybody else. */
    private static int side(@Nullable Entity who) {
        if (now == null || who == null) return 0;
        int s = who.getId() == now.in() ? 1 : who.getId() == now.out() ? -1 : 0;
        return s != 0 && age < ends(s > 0) ? s : 0;
    }

    private static boolean mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() && side(me) != 0;
    }

    private static float ramp(float t, float a, float b) { return Parting.ramp(t, a, b); }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (now == null) return;
        if (mc.level == null || mc.player == null) {
            now = null;
            return;
        }
        if (mc.isPaused()) return;
        if (++age > last) {
            now = null;
            return;
        }
        LocalPlayer me = mc.player;
        int s = side(me);
        if (s == 0 || !me.isAlive()) return;
        Vec3 at = world(feet(s > 0, age));
        me.setPos(at.x, at.y, at.z);
        me.setDeltaMovement(Vec3.ZERO);
        float yaw = (s > 0 ? now.facing() : now.facing().getOpposite()).toYRot();
        me.setYRot(me.getYRot() + Mth.wrapDegrees(yaw - me.getYRot()));
        me.setXRot(0);
        me.setYBodyRot(me.getYRot());
        me.setYHeadRot(me.getYRot());
    }

    // ------------------------------------------------------------------ nothing they press does anything

    static void onInput(MovementInputUpdateEvent event) {
        if (!mine()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!mine()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onShoot(GunShootEvent event) {
        if (event.getLogicalSide().isClient() && event.getShooter() == Minecraft.getInstance().player && mine()) event.setCanceled(true);
    }

    static void onScreen(ScreenEvent.Opening event) {
        if (mine() && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    static void onHand(RenderHandEvent event) {
        if (mine()) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (side(event.getEntity()) != 0) event.setCanRender(TriState.FALSE);
    }

    // ------------------------------------------------------------------ places

    private static Vec3 world(Vec3 at) { return Parting.world(now.middle(), now.facing(), at); }

    private static Vec3 feet(boolean inside, float t) { return Parting.feet(kind(), inside, t, inside ? now.inAt() : now.outAt(), now.run(), now.back()); }

    /** A place that moves: {t, x, y, z} again and again, gently from each to the next. */
    private static Vector3f along(float t, float[]... keys) {
        int i = 0;
        while (i < keys.length - 1 && t >= keys[i + 1][0]) i++;
        if (i == keys.length - 1 || t <= keys[0][0]) return new Vector3f(keys[i][1], keys[i][2], keys[i][3]);
        float k = ramp(t, keys[i][0], keys[i + 1][0]);
        return new Vector3f(keys[i][1], keys[i][2], keys[i][3]).lerp(new Vector3f(keys[i + 1][1], keys[i + 1][2], keys[i + 1][3]), k);
    }

    private static float[] key(float t, double x, double y, double z) { return new float[] {t, (float) x, (float) y, (float) z}; }

    /** 1 as something hits, and gone some ticks later. */
    private static float hit(float t, float at, float lasts) { return t < at ? 0 : Math.max(0, 1 - (t - at) / lasts); }

    /** How far the one in the car is down on the floor, and the one outside. */
    private static float down(boolean inside, float t) {
        int run = now.run();
        return switch (kind()) {
            case ARM -> inside ? ramp(t, Parting.CRAWL - 3, Parting.CRAWL + 5) * (1 - ramp(t, Parting.CALM - 13, Parting.CALM - 1)) : ramp(t, Parting.CUT + 3, Parting.CUT + 13);
            case HAULED -> (inside ? 0.75f * ramp(t, run + 10, run + 16) : ramp(t, run + 7, run + 14)) * (1 - ramp(t, run + 22, run + 31));
            case SLIP, ALONE -> inside || !now.deadly() ? 0 : ramp(t, Parting.BEATS[3] + 2, Parting.BEATS[3] + 14);
            default -> 0;
        };
    }

    /** How far the one outside has been pulled off their feet, flat on their front. */
    private static float flat(boolean inside, float t) {
        return !inside && kind() == Kind.TAKEN ? ramp(t, Parting.SNATCH, Parting.SNATCH + 7) : 0;
    }

    /** How far somebody leans into the doorway. */
    private static float lean(boolean inside, float t) {
        int run = now.run();
        return switch (kind()) {
            case ARM -> inside ? 0.7f * ramp(t, 6, 16) * (1 - ramp(t, Parting.CUT, Parting.CUT + 5)) : ramp(t, run - 6, run + 2) * (1 - ramp(t, Parting.CUT, Parting.CUT + 5));
            case TAKEN -> (inside ? 0.8f * ramp(t, 6, 16) : ramp(t, run - 6, run + 2)) * (1 - ramp(t, Parting.SNATCH + (inside ? 8 : 0), Parting.SNATCH + (inside ? 14 : 6)));
            case HAULED -> (inside ? 0.7f * ramp(t, 6, 14) : ramp(t, run - 6, run + 2)) * (1 - ramp(t, run + 5, run + 12));
            case SLIP -> (inside ? 0.8f * ramp(t, 6, 16) : ramp(t, run - 6, run + 2)) * (1 - ramp(t, Parting.LETS_GO, Parting.LETS_GO + 8));
            case ALONE -> ramp(t, run - 6, run + 2) * (1 - ramp(t, Parting.LETS_GO, Parting.LETS_GO + 8));
            case CLAW -> 0;
        };
    }

    private static Vector3f eye(boolean inside, float t) {
        Vec3 f = feet(inside, t);
        float down = down(inside, t), flat = flat(inside, t), lean = lean(inside, t), out = inside ? 1 : -1;
        float bob = !inside && t < now.run() ? 0.05f * Mth.abs(Mth.sin(t * 0.62f)) : 0;
        return new Vector3f((float) f.x, (float) f.y + 1.62f - 0.80f * down - 1.32f * flat - 0.10f * lean + bob, (float) f.z + out * 0.24f * lean - out * 0.10f * down - (flat > 0 ? 0.5f * flat : 0));
    }

    /** Which side an arm is on, as x: the one held out, or the other. The one inside holds out the hand they hold things with, the one outside the other one, which is the one that goes. */
    private static int way(AbstractClientPlayer who, boolean inside, boolean held) {
        boolean right = (inside || kind() != Kind.ARM && Arms.lost(who) ? who.getMainArm() : Arms.side(who)) == HumanoidArm.RIGHT;
        if (!held) right = !right;
        return right == inside ? -1 : 1; // whoever looks out has their right at -x
    }

    private static Vector3f shoulder(boolean inside, float t, int way) {
        Vector3f e = eye(inside, t);
        float flat = flat(inside, t), out = inside ? 1 : -1;
        return e.add(0.31f * way, -0.33f + 0.18f * flat, -out * 0.03f + 0.16f * flat);
    }

    private static final Vector3f CLASP = new Vector3f(0.01f, 1.20f, 2.56f);

    /** Where the hand is that is held out. */
    private static Vector3f held(boolean inside, float t, int way) {
        int run = now.run();
        Vec3 f = feet(inside, t);
        float shake = 0.012f * Mth.sin(t * 1.9f + (inside ? 0 : 2)), clasp = run + 3, out = inside ? 1 : -1;
        float x = (float) f.x, z = (float) f.z;
        Vector3f rest = new Vector3f(x + 0.36f * way, 0.85f, z - 0.05f * out), hand;
        if (inside) hand = along(t, key(3, rest.x, rest.y, rest.z), key(14, 0.06 * way, 1.30, 2.44), key(Math.max(16, clasp - 5), 0.05 * way, 1.27, 2.47), key(Math.max(19, clasp), CLASP.x, CLASP.y, CLASP.z));
        else {
            float swing = Mth.sin(t * 0.62f);
            hand = along(t, key(Math.min(run - 9, 0), rest.x, rest.y + 0.25 * swing, rest.z - 0.3 * swing), key(run - 9, rest.x, rest.y + 0.25 * swing, rest.z - 0.3 * swing), key(run - 1, 0.04 * way, 1.34, 2.95), key(clasp, CLASP.x, CLASP.y, CLASP.z));
        }
        hand.add(shake, shake * 0.7f, 0);
        switch (kind()) {
            case ARM -> {
                float jam = ramp(t, Parting.JAM, Parting.JAM + 2) * (t < Parting.CUT ? 1 : 0);
                hand.add(0.03f * jam * Mth.sin(t * 2.3f), 0.03f * jam * Mth.sin(t * 1.7f + 1), 0.05f * jam * Mth.sin(t * 1.1f));
                if (t < Parting.CUT) return hand;
                if (!inside) return hand;
                Vector3f hold = new Vector3f(x + 0.25f * way, 1.16f + 0.012f * Mth.sin(t * 1.3f), z + 0.56f).add(0.012f * Mth.sin(t * 2.7f), 0, 0);
                Vector3f open = new Vector3f(x + 0.34f * way, 1.32f, z + 0.42f), floor = planted(t, way, x, z, 0);
                hand.lerp(hold, ramp(t, Parting.CUT, Parting.CUT + 9));
                return hand.lerp(open, ramp(t, Parting.DROP, Parting.DROP + 4)).lerp(floor, ramp(t, Parting.CRAWL - 2, Parting.CRAWL + 4)).lerp(rest, ramp(t, Parting.CALM - 12, Parting.CALM - 2));
            }
            case TAKEN -> {
                float gone = Parting.SNATCH + 3;
                if (inside) return hand.add(0, 0, 0.10f * ramp(t, Parting.SNATCH, gone)).lerp(new Vector3f(0.06f * way, 1.24f, 2.62f), ramp(t, gone, gone + 5)).lerp(new Vector3f(x + 0.20f * way, 1.05f, z + 0.40f), ramp(t, Parting.SNATCH + 11, Parting.SNATCH + 18)).lerp(rest, ramp(t, Parting.EATEN + 10, Parting.EATEN + 24));
                return hand.lerp(clawing(t, way, x, z, 0), ramp(t, gone, gone + 5));
            }
            case HAULED -> {
                float pull = ramp(t, run + 4, run + 13);
                Vector3f mid = new Vector3f(0.02f, 1.20f - 0.35f * pull, Mth.lerp(pull, 2.56f, 0.45f));
                hand.lerp(mid, ramp(t, run + 3, run + 5));
                return hand.lerp(new Vector3f(x + 0.42f * way, inside ? 0.45f : 0.06f, z + 0.12f * out), ramp(t, run + 13, run + 17)).lerp(rest, ramp(t, run + 23, run + 31));
            }
            default -> { // SLIP, ALONE
                float slip = ramp(t, Parting.LETS_GO - 13, Parting.LETS_GO);
                if (inside) return hand.add(0, 0.02f * slip, -0.02f * slip).lerp(new Vector3f(0.16f * way, 1.42f, 2.66f), ramp(t, Parting.LETS_GO, 76)).lerp(rest, ramp(t, 84, 92));
                hand.add(0, -0.02f * slip, 0.24f * slip);
                return hand.lerp(beating(t, way, 0), ramp(t, Parting.LETS_GO, Parting.LETS_GO + 8)).lerp(rest, now.deadly() ? ramp(t, Parting.BEATS[3] + 4, Parting.BEATS[3] + 14) : ramp(t, 104, 112));
            }
        }
    }

    /** A hand on the floor beside somebody who pushes themselves backwards: it stays put, is lifted, and is put down further back. */
    private static Vector3f planted(float t, int way, float x, float z, float late) {
        float step = Mth.frac((t - Parting.CRAWL + late) / 10);
        return new Vector3f(x + 0.42f * way, 0.05f + (t < Parting.WALL ? 0.16f * Mth.sin(Mth.PI * Mth.clamp(step * 1.7f, 0, 1)) : 0), z + 0.10f - (t < Parting.WALL ? 0.22f * step : 0));
    }

    /** A hand that tries to hold on to a floor that is going by. */
    private static Vector3f clawing(float t, int way, float x, float z, float late) {
        float step = Mth.frac((t + late) / 7);
        return new Vector3f(x + (0.24f + 0.05f * Mth.sin(t + late)) * way, 0.05f + 0.14f * ramp(step, 0.7f, 0.85f) * (1 - ramp(step, 0.85f, 1)), z - 1.12f + 0.30f * step);
    }

    /** A fist on the doors. */
    private static Vector3f beating(float t, int way, int which) {
        float back = 1;
        for (int i = 0; i < Parting.BEATS.length; i++) if (i % 2 == which) back = Math.min(back, Math.max(ramp(t, Parting.BEATS[i], Parting.BEATS[i] + 6), 1 - ramp(t, Parting.BEATS[i] - 4, Parting.BEATS[i])));
        return new Vector3f(0.24f * way, 1.52f + 0.06f * back, 3.30f + 0.22f * back);
    }

    /** And where the other one is. */
    private static Vector3f other(boolean inside, float t, int way) {
        int run = now.run();
        Vec3 f = feet(inside, t);
        float x = (float) f.x, z = (float) f.z, out = inside ? 1 : -1, swing = !inside && t < run ? -Mth.sin(t * 0.62f) : 0;
        Vector3f rest = new Vector3f(x + 0.36f * way, 0.85f + 0.25f * swing, z - (0.05f + 0.3f * swing) * out), hand = new Vector3f(rest);
        float to = inside ? ramp(t, 8, 16) : ramp(t, run - 2, run + 4);
        Vector3f brace = inside ? new Vector3f(0.92f * way, 1.32f, 2.60f) : new Vector3f(0.40f * way, 1.42f, 3.34f); // on the frame, and on the leaf as it comes
        switch (kind()) {
            case ARM -> {
                hand.lerp(brace, to);
                if (inside) return hand.lerp(new Vector3f(x + 0.30f * way, 0.98f + 0.01f * Mth.sin(t), z + 0.40f), ramp(t, Parting.CUT, Parting.CUT + 8)).lerp(new Vector3f(x + 0.36f * way, 1.30f, z + 0.40f), ramp(t, Parting.DROP, Parting.DROP + 4)).lerp(planted(t, way, x, z, 5), ramp(t, Parting.CRAWL - 2, Parting.CRAWL + 4)).lerp(rest, ramp(t, Parting.CALM - 12, Parting.CALM - 2));
                Vector3f stump = shoulder(false, t, -way).add(0.02f * -way, -0.12f, -0.16f);
                return hand.lerp(stump, ramp(t, Parting.CUT + 4, Parting.CUT + 11));
            }
            case TAKEN -> {
                hand.lerp(brace, to);
                if (inside) return hand.lerp(new Vector3f(x + 0.22f * way, 1.00f, z + 0.42f), ramp(t, Parting.SNATCH + 11, Parting.SNATCH + 18)).lerp(rest, ramp(t, Parting.EATEN + 10, Parting.EATEN + 24));
                return hand.lerp(clawing(t, way, x, z, 3.5f), ramp(t, Parting.SNATCH + 1, Parting.SNATCH + 6));
            }
            case HAULED -> {
                hand.lerp(brace, to * (1 - ramp(t, run + 4, run + 7)));
                if (inside) hand.lerp(new Vector3f(0.05f, 1.12f - 0.30f * ramp(t, run + 4, run + 13), Mth.lerp(ramp(t, run + 4, run + 13), 2.62f, 0.55f)), ramp(t, run + 3, run + 6)); // both on it
                return hand.lerp(new Vector3f(x + 0.42f * way, inside ? 0.35f : 0.06f, z - 0.05f * out), ramp(t, run + 12, run + 17)).lerp(rest, ramp(t, run + 23, run + 31));
            }
            default -> {
                hand.lerp(brace, to * (1 - ramp(t, Parting.LETS_GO, Parting.LETS_GO + 8)));
                return inside ? hand : hand.lerp(beating(t, way, 1), ramp(t, Parting.LETS_GO + 4, Parting.LETS_GO + 14)).lerp(rest, now.deadly() ? ramp(t, Parting.BEATS[3] + 4, Parting.BEATS[3] + 14) : ramp(t, 104, 112));
            }
        }
    }

    // ------------------------------------------------------------------ the view

    /** What they look at. */
    private static Vector3f look(boolean inside, float t, AbstractClientPlayer me) {
        int run = now.run();
        Vector3f face = now.out() < 0 ? new Vector3f(0, 1.4f, 5) : eye(!inside, t), hands = new Vector3f(CLASP).add(0, 0.06f, 0);
        if (now.in() < 0) face = new Vector3f(0, 1.45f, 0);
        Vec3 f = feet(inside, t);
        float x = (float) f.x, z = (float) f.z;
        Vector3f at = face.lerp(hands, 0.45f * ramp(t, run + 1, run + 7));
        switch (kind()) {
            case ARM -> {
                at.lerp(hands, 0.8f * ramp(t, Parting.JAM, Parting.JAM + 5));
                if (inside) {
                    at.lerp(new Vector3f(0, 1.35f, 3), ramp(t, Parting.CUT, Parting.CUT + 4)); // the doors are shut
                    at.lerp(new Vector3f(x, 1.08f, z + 0.70f), ramp(t, Parting.CUT + 13, Parting.CUT + 24)); // and this is still in their hand
                    at.lerp(new Vector3f(0, 0.05f, z + 0.95f), ramp(t, Parting.DROP + 1, Parting.DROP + 6));
                    return at.lerp(new Vector3f(0, 0.45f, 2.2f), ramp(t, Parting.CRAWL + 2, Parting.CRAWL + 12)).lerp(new Vector3f(0, 1.1f, 3), ramp(t, Parting.CALM - 14, Parting.CALM));
                }
                at.lerp(new Vector3f(0, 1.75f, 3), ramp(t, Parting.CUT, Parting.CUT + 4));
                Vector3f stump = shoulder(false, t, way(me, false, true)).add(0, -0.08f, -0.30f);
                return at.lerp(stump, ramp(t, Parting.CUT + 12, Parting.CUT + 22)).lerp(new Vector3f(0, 1.3f, 3), ramp(t, Parting.CUT + 38, Parting.CUT + 48));
            }
            case TAKEN -> {
                if (inside) return at.lerp(new Vector3f(0, 0.5f, 7), 0.85f * ramp(t, Parting.SNATCH, Parting.SNATCH + 9)).lerp(new Vector3f(0, 1.3f, 3), ramp(t, 72, 80));
                return at.lerp(new Vector3f(0, 1.1f, 2.2f), ramp(t, Parting.SNATCH, Parting.SNATCH + 8));
            }
            case HAULED -> {
                at.lerp(new Vector3f(0, inside ? 0.8f : 0.4f, inside ? 1.4f : -0.8f), ramp(t, run + 5, run + 12));
                return at.lerp(new Vector3f(0, 1.2f, 3), ramp(t, run + 16, run + 25));
            }
            default -> {
                if (inside) return at.lerp(new Vector3f(0, 1.45f, 3.4f), ramp(t, 66, 78));
                return at.lerp(new Vector3f(0, 1.5f, 2.9f), ramp(t, 62, 74)).lerp(new Vector3f(0, 0.6f, 3), now.deadly() ? ramp(t, Parting.BEATS[3] + 4, Parting.BEATS[3] + 20) : 0);
            }
        }
    }

    public static void camera(Entity entity, float partial, Camera camera, Torn.Turn turn) {
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player || !mine()) return;
        boolean inside = side(mc.player) > 0;
        float t = age + partial, ends = ends(inside), shake = ClientConfig.SHAKE.get() ? 1 : 0.25f;
        Vector3f eye = eye(inside, t), to = look(inside, t, mc.player).sub(eye);
        Vec3 at = world(new Vec3(eye.x, eye.y, eye.z)), way = world(new Vec3(eye.x + to.x, eye.y + to.y, eye.z + to.z)).subtract(at);
        float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, pitch = (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG), roll = 0;
        if (!inside && t < now.run()) roll += 1.6f * Mth.sin(t * 0.62f);
        switch (kind()) {
            case ARM -> {
                float jam = t >= Parting.JAM && t < Parting.CUT ? 1 : 0, off = hit(t, Parting.CUT, 12), fear = inside ? ramp(t, Parting.DROP, Parting.CRAWL) * (1 - ramp(t, Parting.WALL, Parting.CALM)) : ramp(t, Parting.CUT, Parting.CUT + 5);
                roll += shake * (jam * (inside ? 1.2f : 3) * Mth.sin(t * 1.7f) + off * 7 * Mth.sin(t * 1.3f) + fear * 2.6f * Mth.sin(t * 0.63f));
                pitch += shake * (jam * (inside ? 0.8f : 2) * Mth.sin(t * 2.3f) + off * 5 * Mth.sin(t * 1.9f + 1) + fear * 1.7f * Mth.sin(t * 1.26f));
                yaw += shake * fear * 2.2f * Mth.sin(t * 0.63f + 1);
                if (inside && t > Parting.CUT + 10 && t < Parting.DROP) { // they stand there and breathe
                    pitch += 0.8f * Mth.sin(t * 0.5f);
                    roll += 0.6f * Mth.sin(t * 0.23f);
                }
            }
            case TAKEN -> {
                float off = hit(t, Parting.SNATCH, 14), drag = inside ? 0 : ramp(t, Parting.SNATCH, Parting.SNATCH + 4);
                roll += shake * (off * 6 * Mth.sin(t * 1.4f) + drag * 5 * Mth.sin(t * 0.9f));
                pitch += shake * (off * 4 * Mth.sin(t * 1.8f + 1) + drag * 2.5f * Mth.sin(t * 1.5f));
            }
            case HAULED -> roll += 9 * ramp(t, now.run() + 5, now.run() + 13) * (1 - ramp(t, now.run() + 18, now.run() + 28)) * (inside ? 0.5f : -1);
            default -> { if (!inside) for (int beat : Parting.BEATS) pitch += shake * 2.5f * hit(t, beat, 7); }
        }
        float in = ramp(t, 0, 7) * (now.deadly() && !inside && kind() != Kind.HAULED ? 1 : 1 - ramp(t, ends - 7, ends)); // from where they were, and back to where they are
        Vec3 from = camera.getPosition();
        yaw = camera.getYRot() + in * Mth.wrapDegrees(yaw - camera.getYRot());
        turn.to(from.lerp(at, in), yaw, Mth.lerp(in, camera.getXRot(), pitch), roll * in);
    }

    /** Red as it happens, and then less and less of anything. */
    static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mine() || LastMoments.dying() || !mc.options.getCameraType().isFirstPerson()) return;
        boolean inside = side(mc.player) > 0;
        float t = age + event.getPartialTick().getGameTimeDeltaPartialTick(false), red = 0, dark = 0;
        if (kind() == Kind.ARM) {
            red = inside ? 0.18f * hit(t, Parting.CUT, 10) : 0.18f * ramp(t, Parting.JAM, Parting.JAM + 4) + 0.5f * hit(t, Parting.CUT, 14) + 0.10f * ramp(t, Parting.CUT, Parting.CUT + 10) * (1 + Mth.sin(t * 0.5f));
            dark = inside ? 0 : 0.6f * ramp(t, Parting.CUT + 20, Parting.DIES);
        } else if (kind() == Kind.TAKEN && !inside) {
            red = 0.35f * hit(t, Parting.SNATCH, 12);
            dark = 0.35f * ramp(t, Parting.SNATCH + 8, Parting.SWALLOWED) + 0.65f * ramp(t, Parting.SWALLOWED, Parting.EATEN - 7);
        }
        GuiGraphics g = event.getGuiGraphics();
        if (dark > 0.01f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (255 * Math.min(1, dark)) << 24);
        if (red > 0.01f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (255 * Math.min(1, red)) << 24 | 0x6A0505);
    }

    // ------------------------------------------------------------------ the doors

    /** How far open a lift's doors look: while something is between them they do not get any further. */
    static float ajar(SlidingDoorEntity door, float open, float partial) {
        if (now == null || door.getBlockPos().distManhattan(now.middle()) > 5) return open;
        Direction f = now.facing();
        if (!door.getBlockPos().equals(now.middle().relative(f.getClockWise(), 1).relative(f, 3))) return open;
        float t = age + partial, until = kind() == Kind.ARM ? Parting.CUT : kind() == Kind.CLAW ? Parting.CLAWED : 0;
        if (t >= until + 2 || t < 20) return open;
        float stuck = (kind() == Kind.CLAW ? 0.30f : 0.262f) - 0.022f * ramp(t, Parting.JAM, until) + 0.006f * Mth.sin(t * 2.7f);
        return Math.max(open, t < until ? stuck : stuck * (1 - (t - until) / 2));
    }

    // ------------------------------------------------------------------ the two of them, as others see them

    /** An arm of a model that is drawn here instead. The same model is used for everybody, so this size is also how to know that it has to be put back. */
    private static final float NONE = 0.0007f;

    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        int s = side(who);
        for (ModelPart arm : new ModelPart[] {model.leftArm, model.rightArm}) {
            if (s != 0) arm.xScale = arm.yScale = arm.zScale = NONE;
            else if (arm.xScale == NONE) arm.xScale = arm.yScale = arm.zScale = 1;
        }
        if (s == 0) return;
        boolean inside = s > 0;
        float t = age + partial, down = down(inside, t), flat = flat(inside, t), lean = lean(inside, t) * (1 - down);
        model.body.xRot = 0.36f * lean - 0.38f * down;
        for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
            leg.z += 4.0f * lean - 4.0f * down;
            float kick = Mth.sin(t * 0.63f + (leg == model.rightLeg ? 0 : Mth.PI));
            leg.xRot = Mth.lerp(down, leg.xRot, -1.45f + 0.28f * kick) + flat * 0.35f * kick;
            leg.yRot = Mth.lerp(down, leg.yRot, leg == model.rightLeg ? 0.18f : -0.18f);
        }
        Vector3f eye = eye(inside, t), to = (who instanceof AbstractClientPlayer p ? look(inside, t, p) : new Vector3f(eye).add(0, 0, inside ? 1 : -1)).sub(eye);
        model.head.xRot = flat > 0.5f ? -0.9f : Mth.clamp((float) -Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)), -0.8f, 0.9f);
        model.head.yRot = Mth.clamp((float) Mth.atan2(inside ? -to.x : to.x, inside ? to.z : -to.z), -0.9f, 0.9f);
        model.hat.copyFrom(model.head);
    }

    static void onPlayer(RenderPlayerEvent.Pre event) {
        int s = side(event.getEntity());
        if (s == 0 || event.isCanceled()) return;
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        float t = age + event.getPartialTick(), down = down(s > 0, t), flat = flat(s > 0, t);
        Vec3 at = world(feet(s > 0, t)).subtract(event.getEntity().getPosition(event.getPartialTick())); // they are where the arms are, to the hair
        stack.translate(at.x, at.y - 0.62f * down, at.z);
        if (flat > 0) { // head to the doors
            Vector3f over = now.facing().step().cross(new Vector3f(0, 1, 0));
            stack.translate(0, 0.14f * flat, 0);
            stack.mulPose(new Quaternionf().rotationAxis(Mth.HALF_PI * 0.96f * flat, over.x, over.y, over.z));
        }
    }

    static void afterPlayer(RenderPlayerEvent.Post event) {
        if (side(event.getEntity()) != 0) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ arms

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || now == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = age + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack stack = event.getPoseStack();
        Vec3 origin = world(Vec3.ZERO).subtract(event.getCamera().getPosition());
        stack.pushPose();
        stack.translate(origin.x, origin.y, origin.z);
        stack.mulPose(Axis.YP.rotationDegrees(-now.facing().toYRot())); // +Z is out through the doors, +X to the left
        for (boolean inside : new boolean[] {true, false})
            if (mc.level.getEntity(inside ? now.in() : now.out()) instanceof AbstractClientPlayer p && side(p) != 0 && p.isAlive()) arms(p, inside, t, stack, buffers);
        if (!now.limb().isEmpty()) {
            if (kind() == Kind.CLAW) claw(t, stack, buffers);
            if (kind() == Kind.TAKEN && t > Parting.SNATCH - 9) grabs(t, stack, buffers);
        }
        stack.popPose();
        buffers.endBatch();
    }

    private static int light(double x, double y, double z) {
        int a = 0;
        for (double dz : new double[] {0, 1, -1}) {
            int b = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(world(new Vec3(x, y, z + dz))));
            a = LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
        }
        return a;
    }

    private static void arms(AbstractClientPlayer who, boolean inside, float t, PoseStack stack, MultiBufferSource buffers) {
        boolean cut = kind() == Kind.ARM && t >= Parting.CUT;
        int held = way(who, inside, true), other = -held;
        int light = light(0, 1.2, feet(inside, t).z);
        for (int way : new int[] {held, other}) {
            boolean right = (way < 0) == inside, first = way == held;
            Vector3f from = shoulder(inside, t, way);
            if (!inside && first && cut) { // what is left of it
                Vector3f to = new Vector3f(from).add(0.05f * way, -0.10f + 0.03f * Mth.sin(t * 1.9f), -0.24f);
                limb(who, right, false, to, from, new Vector3f(0, -1, 0), 0.95f, 0.38f, stack, buffers, light);
                scrap(to, new Vector3f(to).sub(from), 0.15f, stack, buffers, light);
                continue;
            }
            if (!first && Arms.lost(who) && (Arms.side(who) == HumanoidArm.RIGHT) == right) continue;
            Vector3f hand = first ? held(inside, t, way) : other(inside, t, way);
            limb(who, right, false, hand, from, new Vector3f(-0.5f * way, first ? -0.2f : -0.6f, inside ? 0.2f : -0.2f), 0.95f, 0, stack, buffers, light);
            if (inside && first && cut && t < Parting.DROP) chunk(hand, t, held, stack, buffers, light);
        }
        LocalPlayer me = Minecraft.getInstance().player;
        float down = down(inside, t);
        if (who == me && down > 0.05f && Minecraft.getInstance().options.getCameraType().isFirstPerson()) for (int way = -1; way <= 1; way += 2) { // their own legs, kicking
            Vec3 f = feet(inside, t);
            float out = inside ? 1 : -1, kick = Mth.sin(t * 0.63f + (way < 0 ? 0 : Mth.PI));
            Vector3f hip = new Vector3f((float) f.x + 0.12f * way, 0.95f - 0.80f * down, (float) f.z + 0.02f * out);
            Vector3f foot = new Vector3f((float) f.x + (0.12f + 0.07f * down) * way, Mth.lerp(down, 0, 0.08f + 0.10f * Math.max(0, kick)), (float) f.z + out * (0.72f + 0.06f * kick) * down);
            limb(who, (way < 0) == inside, true, foot, hip, new Vector3f(0, 1, 0.01f), 0.95f, 0, stack, buffers, light);
        }
    }

    /** An arm or a leg of somebody from one place to another. short: how much of it, 0 for as long as it has to be. */
    private static void limb(AbstractClientPlayer who, boolean right, boolean leg, Vector3f end, Vector3f from, Vector3f front, float size, float stretch, PoseStack stack, MultiBufferSource buffers, int light) {
        PlayerSkin skin = who.getSkin();
        Armor armor = Armor.of(who);
        String name = (leg ? "leg" : "arm") + (right ? "_r" : "_l");
        PlayerModel<?> model = ((PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getSkinMap().get(skin.model())).getModel();
        ModelPart[] parts = leg ? new ModelPart[] {right ? model.rightLeg : model.leftLeg, right ? model.rightPants : model.leftPants} : new ModelPart[] {right ? model.rightArm : model.leftArm, right ? model.rightSleeve : model.leftSleeve};
        PlayerModelPart over = leg ? right ? PlayerModelPart.RIGHT_PANTS_LEG : PlayerModelPart.LEFT_PANTS_LEG : right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE;
        Vector3f along = new Vector3f(end).sub(from);
        float length = along.length();
        if (length < 0.02f) return;
        along.div(length);
        if (stretch == 0) stretch = Mth.clamp(length / (0.72f * size), 0.8f, 1.45f);
        Vector3f z = new Vector3f(front).sub(new Vector3f(along).mul(front.dot(along)));
        if (z.lengthSquared() < 1e-4f) z.set(1, 0, 0);
        z.normalize().negate();
        Vector3f x = new Vector3f(along).cross(z);
        stack.pushPose();
        stack.translate(end.x, end.y, end.z);
        stack.mulPose(new Matrix4f(x.x, x.y, x.z, 0, along.x, along.y, along.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1).getNormalizedRotation(new Quaternionf()));
        stack.scale(size, size * stretch, size);
        float middle = leg ? 0 : (skin.model() == PlayerSkin.Model.SLIM ? 0.5f : 1) / 16;
        stack.translate(right ? middle : -middle, leg ? -12 / 16f : -10 / 16f, 0);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture()));
        for (ModelPart part : parts) {
            if (part == parts[1] && (!who.isModelPartShown(over) || armor.bare.contains(name))) continue;
            boolean was = part.visible;
            PartPose before = part.storePose();
            float sx = part.xScale, sy = part.yScale, sz = part.zScale;
            part.loadPose(PartPose.ZERO);
            part.xScale = part.yScale = part.zScale = 1;
            part.visible = true;
            part.render(stack, out, light, OverlayTexture.NO_OVERLAY);
            part.loadPose(before);
            part.xScale = sx;
            part.yScale = sy;
            part.zScale = sz;
            part.visible = was;
        }
        armor.limb(name, 0, stack.last(), null, buffers, light);
        stack.popPose();
    }

    private static void scrap(Vector3f at, Vector3f along, float size, PoseStack stack, MultiBufferSource buffers, int light) {
        if (EndingRenderer.bones != null) EndingRenderer.scrap(at, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(along).normalize()), size, stack.last(), buffers, light);
    }

    /** What is left in their hand. First it still points at the doors, then it lies across in front of them. */
    private static void chunk(Vector3f hand, float t, int way, PoseStack stack, MultiBufferSource buffers, int light) {
        if (EndingRenderer.bones == null || !(Minecraft.getInstance().level.getEntity(now.out()) instanceof AbstractClientPlayer owner)) return;
        boolean right = Arms.side(owner) == HumanoidArm.RIGHT;
        float hangs = ramp(t, Parting.CUT + 1, Parting.CUT + 14), swing = 0.16f * (1 - ramp(t, Parting.CUT + 10, Parting.CUT + 34)) * Mth.sin((t - Parting.CUT) * 0.42f);
        Vector3f end = new Vector3f(-0.85f * way * hangs, (-0.12f + swing) * hangs, Mth.lerp(hangs, 0.72f, 0.30f)).normalize();
        EndingRenderer.wear(owner.getSkin(), Armor.of(owner), right ? "arm_r" : "arm_l", new Vector3f(end).mul(0.56f).add(hand).sub(0, 0.02f, 0), new Quaternionf().rotationTo(new Vector3f(0, 1, 0), end), 0.86f, stack.last(), buffers, light);
    }

    // ------------------------------------------------------------------ the arms of something else

    /** One limb of a creature: its mesh, and what of it hangs on the bones of one arm. */
    private record Limb(HoundMesh mesh, HoundPose pose, RenderType wet, RenderType pack, int[][] triangles, Vector3f[] shoulder, Vector3f[] reach) {
        static Limb load(String name) {
            try {
                HoundMesh mesh = HoundMesh.load(Minecraft.getInstance().getResourceManager(), Halcyon.id("creature/" + name + ".hmdl"));
                int[][] triangles = new int[2][];
                Vector3f[] shoulder = new Vector3f[2], reach = new Vector3f[2];
                for (int i = 0; i < 2; i++) {
                    String s = i == 0 ? "l" : "r";
                    Set<Integer> bones = new HashSet<>();
                    for (String b : new String[] {"arm_", "fore_", "elbow_", "hand_", "fing_"}) if (mesh.bone.containsKey(b + s)) bones.add(mesh.bone.get(b + s));
                    for (int b = 0; b < mesh.boneCount; b++) if (mesh.parent[b] >= 0 && bones.contains(mesh.parent[b])) bones.add(b);
                    triangles[i] = mesh.of("body", bones);
                    if (mesh.groups.containsKey("fore_" + s)) triangles[i] = java.util.stream.IntStream.concat(java.util.Arrays.stream(triangles[i]), java.util.Arrays.stream(mesh.groups.get("fore_" + s))).toArray(); // an Inkhound's come off, so they are apart
                    shoulder[i] = new Vector3f(mesh.rest[mesh.bone.get("arm_" + s)]);
                    reach[i] = new Vector3f(mesh.rest[mesh.bone.get("fing_" + s)]).sub(shoulder[i]);
                }
                for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
                HoundPose pose = new HoundPose(mesh);
                return new Limb(mesh, pose, InkhoundRenderer.Types.flesh(name), InkhoundRenderer.Types.pack(name, Halcyon.id("textures/entity/" + name + ".png")), triangles, shoulder, reach);
            } catch (IOException | RuntimeException e) {
                Halcyon.LOGGER.error("No limb of {}", name, e);
                return null;
            }
        }

        /** From its shoulder to the root of its fingers. */
        void draw(int which, Vector3f from, Vector3f to, float curl, float scale, PoseStack stack, MultiBufferSource buffers, int light) {
            Vector3f along = new Vector3f(to).sub(from);
            float size = scale > 0 ? scale : along.length() / reach[which].length();
            Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(reach[which]).normalize(), along.normalize());
            for (Quaternionf q : pose.rotation) q.identity();
            String s = which == 0 ? "l" : "r";
            if (mesh.bone.containsKey("hand_" + s)) pose.turn("hand_" + s, -curl * 0.6f, 0, 0);
            if (mesh.bone.containsKey("fing_" + s)) pose.turn("fing_" + s, -curl, 0, 0);
            pose.solve();
            Matrix4f m = new Matrix4f(stack.last().pose()).translate(from).rotate(turn).scale(size).translate(new Vector3f(shoulder[which]).negate());
            Matrix3f n = new Matrix3f(stack.last().normal()).rotate(turn);
            mesh.detail(m);
            mesh.skin(pose, m, n);
            mesh.draw(triangles[which], buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : wet), light);
        }
    }

    private static final Map<String, Limb> LIMBS = new HashMap<>();

    @Nullable
    private static Limb limb(String name) { return name.isEmpty() ? null : LIMBS.computeIfAbsent(name, Limb::load); }

    /** It feels about in the car for whoever is in there, then the doors are on it. */
    private static void claw(float t, PoseStack stack, MultiBufferSource buffers) {
        Limb limb = limb(now.limb());
        if (limb == null || t < Parting.REACHES_IN || t >= Parting.CLAWED) return;
        float in = ramp(t, Parting.REACHES_IN, Parting.REACHES_IN + 7), stuck = ramp(t, Parting.JAM, Parting.JAM + 3), rage = 1 + stuck;
        Vector3f from = new Vector3f(0.02f, 1.42f + 0.05f * Mth.sin(t * 0.7f) * rage, 3.45f + 0.9f * (1 - in));
        Vector3f to = new Vector3f(0.34f * Mth.sin(t * 0.46f) * (0.6f + 0.4f * stuck), 1.18f + 0.26f * Mth.sin(t * 0.61f + 1) * (0.6f + 0.4f * stuck), 1.35f + 1.9f * (1 - in) + 0.18f * Mth.sin(t * 0.9f) * stuck);
        limb.draw(0, from, to, 24 + 26 * Mth.sin(t * 0.8f), 0, stack, buffers, light(0, 1.2, 1.8));
    }

    /** Out of the dark behind them, round them, and back into it. */
    private static void grabs(float t, PoseStack stack, MultiBufferSource buffers) {
        Limb limb = limb(now.limb());
        if (limb == null || t > Parting.EATEN) return;
        Vec3 f = feet(false, t);
        float come = ramp(t, Parting.SNATCH - 9, Parting.SNATCH - 1), flat = flat(false, t);
        for (int i = 0; i < 2; i++) {
            float way = i == 0 ? 1 : -1;
            Vector3f on = new Vector3f((float) f.x + 0.20f * way, 1.32f, (float) f.z - 0.12f).lerp(new Vector3f((float) f.x + 0.13f * way, 0.20f, (float) f.z + 0.15f), flat); // their shoulders, and then their legs
            Vector3f from = new Vector3f((float) f.x + 0.42f * way, Mth.lerp(flat, 1.75f, 0.85f), (float) f.z + 1.35f);
            Vector3f to = new Vector3f(from).add(0, 0.2f, 0.9f).lerp(on, come);
            from.z += 1.2f * (1 - come);
            limb.draw(i, from, to, 34 * come, 0, stack, buffers, light(0, 1, f.z));
        }
    }

    // ------------------------------------------------------------------ what lies there

    static final class Off extends EntityRenderer<Severed> {
        Off(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.2f;
            LIMBS.clear();
        }

        @Override
        public void render(Severed s, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            if (EndingRenderer.bones == null || now != null && age < (kind() == Kind.ARM ? Parting.DROP : kind() == Kind.CLAW ? Parting.CLAWED : 0) && s.position().distanceTo(Vec3.atCenterOf(now.middle())) < 6 && s.tickCount < 100) return; // still in their hand here
            float t = s.since() + partial, left = Math.max(0, 1 - t / 340), jerk = left * Math.max(0, Mth.sin(t * 0.11f) * Mth.sin(t * 0.37f)) * Mth.sin(t * 1.9f); // it does not know yet
            float flat = Mth.clamp((s.tickCount + partial) / 6, 0, 1);
            if (s.since() > s.tickCount) flat = 1;
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-s.getYRot() + 7 * jerk));
            Limb limb = limb(s.limb());
            if (limb != null) {
                stack.translate(0, 0.10f, 0);
                float curl = 40 * (1 - left) + 30 * Math.abs(jerk) + 22 * left * Mth.sin(t * 0.3f);
                Vector3f from = new Vector3f(0.05f, 0.35f * (1 - flat), 0.75f), to = new Vector3f(-0.05f, 0.02f + 0.10f * Math.abs(jerk), -0.55f);
                limb.draw(0, from, to, curl, 0, stack, buffers, light);
                EndingRenderer.scrap(from, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(from).sub(to).normalize()), 0.16f, stack.last(), buffers, light);
            } else if (s.owner().isPresent()) {
                Vector3f end = new Vector3f(0, 0.95f * (1 - flat) + 0.05f * Math.abs(jerk), 1).normalize(); // from the hand to where it came off
                EndingRenderer.wear(ArmRenderer.skin(s.owner().get()), Armor.kept(s, s.owner().get()), s.right() ? "arm_r" : "arm_l", new Vector3f(end).mul(0.32f).add(0, 0.12f, 0), new Quaternionf().rotationTo(new Vector3f(0, 1, 0), end).rotateY(0.5f), 0.86f, stack.last(), buffers, light);
            }
            stack.popPose();
            super.render(s, yaw, partial, stack, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Severed s) {
            return net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
        }
    }
}
