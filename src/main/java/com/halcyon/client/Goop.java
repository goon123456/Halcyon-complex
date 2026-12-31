package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.network.GoopPayload;
import com.halcyon.registry.ModSounds;
import com.halcyon.trade.Goods;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Vector3f;

/**
 * Some of what hangs on the Quartermaster has been inside it for too long. You hold it up, wipe the slime off with your other hand in two strokes, and shake
 * that hand clean. It is only for show: the thing itself is already in your pockets. Worked out for a right-handed player, as in CureRenderer.
 */
public final class Goop {
    static final ResourceLocation SLIME = Halcyon.id("textures/entity/goo.png"), ON_ARM = Halcyon.id("textures/entity/goo_arm.png"), DROP = Halcyon.id("textures/entity/goo_drop.png");
    /** Ticks: it is on its way until 0. Then two strokes, three shakes, and both hands go. */
    private static final int WAIT = 5, UP = 8, FIRST = 10, SECOND = 23, WIPED = 35, SHAKE = 39, EVERY = 4, SHAKES = 3, DOWN = 53, END = 61;
    private static final Vector3f GUN = new Vector3f(0.66f, 0.24f, 0.24f), THING = new Vector3f(0.24f, 0.24f, 0.24f), AT = new Vector3f(-0.02f, -0.13f, -0.74f);
    private static ItemStack item = ItemStack.EMPTY;
    private static int age;

    private Goop() {}

    public static void on(GoopPayload goop) {
        if (!item.isEmpty() || goop.item().isEmpty()) return;
        item = goop.item();
        age = -WAIT;
    }

    private static float time(float partial) {
        return item.isEmpty() ? -1000 : age + partial;
    }

    static boolean playing() {
        return !item.isEmpty() && age >= 0;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (item.isEmpty() || mc.isPaused()) return;
        if (mc.player == null || !mc.player.isAlive() || mc.player.hurtTime > 0 || ++age >= END) {
            item = ItemStack.EMPTY;
            return;
        }
        if (age == FIRST || age == SECOND) sound(ModSounds.GOOP_WIPE.get(), age == FIRST ? 0.92f : 1.06f);
        for (int i = 0; i < SHAKES; i++) if (age == SHAKE + EVERY * i) sound(ModSounds.GOOP_FLICK.get(), 0.94f + 0.08f * i);
    }

    private static void sound(SoundEvent what, float pitch) {
        Minecraft.getInstance().player.playSound(what, 0.8f, pitch);
    }

    static void onHand(RenderHandEvent event) {
        if (!playing()) return;
        event.setCanceled(true);
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getHand() != InteractionHand.MAIN_HAND || player == null) return;
        float t = time(event.getPartialTick());
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        PoseStack poses = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        poses.pushPose();
        if (!right) poses.scale(-1, 1, 1);
        draw(new CureRenderer.Hands(player, poses, buffers, light, right), poses, buffers, light, t, right ? 1 : -1);
        poses.popPose();
    }

    private static float ramp(float t, float a, float b) {
        return CureRenderer.ramp(t, a, b);
    }

    private static void draw(CureRenderer.Hands hands, PoseStack poses, MultiBufferSource buffers, int light, float t, int side) {
        boolean gun = Goods.isGun(item);
        Vector3f room = gun ? GUN : THING;
        float reach = room.x / 2, gone = 1 - ramp(t, 0, UP) + ramp(t, DOWN, END), first = ramp(t, FIRST, FIRST + 11), second = ramp(t, SECOND, WIPED);
        float tilt = 0.10f * Mth.sin(first * Mth.PI) - 0.10f * Mth.sin(second * Mth.PI);
        Vector3f at = new Vector3f(AT).add(0.02f * Mth.sin(first * Mth.PI) - 0.02f * Mth.sin(second * Mth.PI), -0.75f * gone + 0.006f * Mth.sin(t * 0.35f), 0);
        // ---- the thing
        poses.pushPose();
        poses.translate(at.x, at.y, at.z);
        poses.mulPose(com.mojang.math.Axis.ZP.rotation(tilt));
        poses.mulPose(com.mojang.math.Axis.YP.rotation(-0.16f));
        Vector3f size = Fitted.draw(item, room, false, poses, buffers, light);
        if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch(); // the slime hides whatever is drawn after it, even where it is clear
        float half = size.x / 2, from = at.x + half + 0.05f, to = at.x - half - 0.09f;
        boolean covers = gun || Minecraft.getInstance().getItemRenderer().getModel(item, null, null, 0).isCustomRenderer();
        float front1 = Mth.lerp(first, from, to), front2 = Mth.lerp(second, from, to);
        if (second < 1) Fitted.draw(item, room, false, true, poses, type -> type.mode() != VertexFormat.Mode.QUADS ? new Slime(null, false, 0, 0, 1)
                : new Slime(buffers.getBuffer(RenderType.entityTranslucent(covers ? SLIME : InventoryMenu.BLOCK_ATLAS)), covers, front1, front2, side), light);
        poses.popPose();
        for (int i = 0; i < (gun ? 16 : 9); i++) { // lumps of it
            float x = at.x + size.x * (0.92f * (i + 0.5f) / (gun ? 16 : 9) - 0.46f), on = much(x, front1, front2) * (1 - gone);
            if (on > 0.05f) blob(poses, buffers, light, new Vector3f(x, at.y + size.y * (gun ? 0.42f : 0.7f) * (rand(i, 30) - (gun ? 0.30f : 0.5f)), at.z + size.z / 2 + 0.012f), (0.006f + 0.020f * rand(i, 31) * rand(i, 34)) * on, (0.006f + 0.016f * rand(i, 32) * rand(i, 34)) * on, rand(i, 33) * 3);
        }
        // ---- the hand under it
        Vector3f under = new Vector3f(at).add(gun ? -0.10f : 0.02f, -size.y / 2 - 0.055f, -0.015f);
        hands.smeared(false, new Vector3f(under).add(0.09f, 0, -0.05f), new Vector3f(under).add(-0.46f, -0.50f, 0.42f), new Vector3f(0, 1, 0.2f), ON_ARM, 0.55f);
        // ---- what hangs from it, until it is wiped away
        for (int i = 0; i < 6; i++) {
            float x = at.x + size.x * ((i + 0.5f) / 6 - 0.5f), on = Math.min(much(x, front1, front2), 1) * (1 - gone);
            if (on < 0.5f) continue;
            float length = (0.05f + 0.10f * rand(i, 1)) * ramp(t, 1 + 3 * rand(i, 2), 14) + 0.012f * Mth.sin(t * 0.5f + i), y = at.y - size.y * (gun ? 0.12f : 0.36f);
            blob(poses, buffers, light, new Vector3f(x, y - length / 2, at.z + 0.05f), 0.007f, length / 2 + 0.01f, 0);
            blob(poses, buffers, light, new Vector3f(x, y - length, at.z + 0.052f), 0.012f, 0.016f, 0);
        }
        // ---- the hand that wipes
        float come = ramp(t, UP - 3, FIRST), back = ramp(t, FIRST + 11, SECOND), off = ramp(t, WIPED, SHAKE - 1), leave = ramp(t, DOWN - 2, END);
        Vector3f start = new Vector3f(at.x + half + 0.10f, at.y + 0.02f, at.z + 0.10f), end = new Vector3f(at.x - half - 0.03f, at.y - 0.02f, at.z + 0.10f);
        Vector3f palm = new Vector3f(0.75f, -0.75f, -0.45f).lerp(start, come);
        if (t > FIRST) palm = new Vector3f(start).lerp(end, first);
        if (t > FIRST + 11) palm = new Vector3f(end).lerp(start, back).add(0, 0.05f * Mth.sin(back * Mth.PI), 0.10f * Mth.sin(back * Mth.PI));
        if (t > SECOND) palm = new Vector3f(start).lerp(end, second);
        Vector3f shaken = new Vector3f(0.34f, 0.06f, -0.66f);
        float flick = t > SHAKE - 2 && t < SHAKE + EVERY * SHAKES ? Mth.sin((t - SHAKE + EVERY * 0.5f) / EVERY * Mth.TWO_PI) : 0;
        shaken.add(-0.03f * flick, -0.13f * flick, -0.05f * flick);
        palm.lerp(shaken, off).add(0.35f * leave, -0.8f * leave, 0);
        Vector3f elbow = new Vector3f(palm.x * 0.45f + 0.52f, -0.62f, -0.12f).lerp(new Vector3f(0.62f, -0.52f, -0.20f), off).add(0.25f * leave, -0.6f * leave, 0);
        float slimy = ramp(t, FIRST, FIRST + 8) * (1 - 0.72f * ramp(t, SHAKE, SHAKE + EVERY * SHAKES));
        hands.smeared(true, palm, elbow, new Vector3f(-0.25f, 0.35f, 1), ON_ARM, slimy);
        // ---- a roll of it in front of the hand, strings behind it
        float push = t < WIPED ? Mth.sin(first * Mth.PI) + Mth.sin(second * Mth.PI) * 0.8f : 0;
        if (push > 0.05f) for (int i = 0; i < 7; i++)
            blob(poses, buffers, light, new Vector3f(palm.x - 0.105f - 0.03f * rand(i, 3), palm.y + (i - 3) * 0.022f, palm.z + 0.005f * i), 0.016f + 0.016f * push * rand(i, 4), 0.018f + 0.014f * push, rand(i, 5));
        if (slimy > 0.2f && t < SHAKE + EVERY) for (int i = 0; i < 4; i++) {
            float length = 0.05f + 0.09f * rand(i, 6) * ramp(t, FIRST + 6, SHAKE);
            blob(poses, buffers, light, new Vector3f(palm.x - 0.07f + 0.045f * i, palm.y - 0.08f - length / 2, palm.z + 0.02f), 0.007f, length / 2, 0);
        }
        // ---- what flies off
        for (int s = 0; s < SHAKES; s++) for (int i = 0; i < 12 - 3 * s; i++) {
            float a = t - (SHAKE + EVERY * s) - 0.5f * rand(i, 7 + s);
            if (a < 0 || a > 14) continue;
            float vx = -0.075f + 0.11f * rand(i, 11 + s), vy = -0.010f + 0.055f * rand(i, 15 + s), vz = -0.05f + 0.045f * rand(i, 19 + s), fall = 0.0085f, w = 0.006f + 0.012f * rand(i, 23 + s) * (1 - a / 18);
            float x = 0.30f + vx * a, y = -0.02f + vy * a - fall * a * a, z = -0.70f + vz * a, down = vy - 2 * fall * a;
            blob(poses, buffers, light, new Vector3f(x, y, z), w, w * (1 + 14 * Mth.sqrt(vx * vx + down * down)), (float) Math.atan2(-vx, down));
        }
        for (int i = 0; i < 7; i++) { // and what drops while it is wiped
            float a = t - (i < 4 ? FIRST + 4 + 2 * i : SECOND + 3 + 3 * (i - 4));
            if (a < 0 || a > 12) continue;
            float x = (i < 4 ? Mth.lerp((4 + 2 * i) / 11f, from, to) : Mth.lerp((3 + 3 * (i - 4)) / 12f, from, to));
            blob(poses, buffers, light, new Vector3f(x, at.y - 0.05f - 0.010f * a * a, at.z + 0.10f), 0.012f, 0.014f + 0.004f * a, 0);
        }
    }

    private static float rand(int i, int salt) {
        float f = Mth.sin(i * 127.1f + salt * 311.7f) * 43758.547f;
        return f - Mth.floor(f);
    }

    /** How much slime is left there: all of it, what the first stroke leaves, next to nothing. */
    private static float much(float x, float front1, float front2) {
        float one = Mth.clamp((x - front1) / 0.05f + 0.5f, 0, 1), two = Mth.clamp((x - front2) / 0.05f + 0.5f, 0, 1);
        return Mth.lerp(two, Mth.lerp(one, 1, 0.45f), 0);
    }

    /** A drop or a string of it, turned towards the eye. */
    static void blob(PoseStack poses, MultiBufferSource buffers, int light, Vector3f at, float wide, float tall, float turn) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(DROP));
        float c = Mth.cos(turn), s = Mth.sin(turn);
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? -1 : 1, v = i < 2 ? -1 : 1, x = u * wide, y = v * tall;
            out.addVertex(poses.last(), at.x + x * c - y * s, at.y + x * s + y * c, at.z).setColor(-1).setUv(u / 2 + 0.5f, 0.5f - v / 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
        }
    }

    /** Draws whatever it is given again, a little larger, as slime. Vertices come one part at a time, and the normal is the last of them. */
    private static final class Slime implements VertexConsumer {
        private final VertexConsumer out;
        /** Whether it has the picture of slime on it, or its own one in the colour of slime: flat things have holes in theirs. */
        private final boolean covers;
        private final float front1, front2;
        private final int side;
        private float x, y, z, u, v;
        private int light;

        Slime(VertexConsumer out, boolean covers, float front1, float front2, int side) {
            this.out = out;
            this.covers = covers;
            this.front1 = front1;
            this.front2 = front2;
            this.side = side;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { this.x = x; this.y = y; this.z = z; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { this.u = u; this.v = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { light = u & 0xFFFF | v << 16; return this; }

        @Override
        public VertexConsumer setNormal(float nx, float ny, float nz) {
            if (out == null) return this;
            float thick = 0.0045f, alpha = 255 * much(x * side, front1, front2);
            if (covers) {
                u = (Math.abs(nx) > 0.7f ? z : x) * 3.2f;
                v = (Math.abs(ny) > 0.7f ? z : y) * 3.2f;
            }
            out.addVertex(x + nx * thick, y + ny * thick, z + nz * thick).setColor(covers ? 255 : 205, covers ? 255 : 118, covers ? 255 : 84, (int) (covers ? alpha : alpha * 0.8f)).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
            return this;
        }
    }
}
