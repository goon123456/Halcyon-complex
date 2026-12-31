package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.network.GoopPayload;
import com.halcyon.registry.ModSounds;
import com.halcyon.trade.Goods;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * Some of what hangs on the Quartermaster has been inside it for too long. You hold it as you always would, and the other hand lets go of it, wipes it from the
 * back to the front in one sweep, as one clears a mask, shakes the slime off to the side, and goes back. The server has already put the thing in your hand; this
 * is only for show, and firing, aiming or putting it away ends it. Guns are drawn by TaCZ: see mixin/GunModelMixin and mixin/LeftHandRenderMixin.
 */
public final class Goop {
    static final ResourceLocation SLIME = Halcyon.id("textures/entity/goo.png");
    private static final ResourceLocation ON_ARM = Halcyon.id("textures/entity/goo_arm.png"), DROP = Halcyon.id("textures/entity/goo_drop.png");
    /** Ticks. Before 0 it is still on its way into the hand. */
    private static final int WAIT = 4, LIFT = 20, WIPE = 30, WIPED = 45, ASIDE = 52, SHAKE = 54, EVERY = 7, SHAKES = 3, BACK = 75, END = 88;
    private static final int PARTS = 14;
    private static ItemStack item = ItemStack.EMPTY;
    private static int age;

    /** Where the thing is, in the space of the eye, along the way that is wiped: found out while it is drawn, and used for the next frame. */
    private static Shape shape = new Shape(), next = new Shape();
    /** Where TaCZ puts the hand under the gun: its end, its elbow, and how large its arms are. */
    private static final Vector3f restHand = new Vector3f(), restElbow = new Vector3f();
    private static float restSize;
    private static boolean slimed;

    private Goop() {}

    public static void on(GoopPayload goop) {
        if (!item.isEmpty() || goop.item().isEmpty()) return;
        if (com.halcyon.limb.Arms.lost(Minecraft.getInstance().player)) return; // nothing to wipe it with
        item = goop.item();
        age = -WAIT;
        shape = new Shape();
        restSize = 0;
    }

    static boolean playing() {
        return !item.isEmpty() && age >= 0;
    }

    /** Whether the hand under the gun is busy with this, so that TaCZ must not draw it. */
    public static boolean letGo() {
        return playing() && restSize > 0 && age >= LIFT && age < END;
    }

    private static float time(float partial) {
        return age + partial;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (item.isEmpty() || mc.isPaused()) return;
        LocalPlayer player = mc.player;
        boolean busy = player != null && (player.hurtTime > 0 || age > 0 && (player.getMainHandItem().getItem() != item.getItem() || mc.screen == null && (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())));
        if (player == null || !player.isAlive() || busy || ++age >= END) {
            item = ItemStack.EMPTY;
            return;
        }
        if (age == WIPE) sound(ModSounds.GOOP_WIPE.get(), 1);
        for (int i = 0; i < SHAKES; i++) if (age == SHAKE + 1 + EVERY * i) sound(ModSounds.GOOP_FLICK.get(), 0.94f + 0.08f * i);
    }

    private static void sound(SoundEvent what, float pitch) {
        Minecraft.getInstance().player.playSound(what, 0.8f, pitch);
    }

    // ------------------------------------------------------------------ what is held

    /** Guns are left to TaCZ. Everything else is drawn here, where the game itself would have it. */
    static void onHand(RenderHandEvent event) {
        if (!playing()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            event.setCanceled(true);
            return;
        }
        if (Goods.isGun(player.getMainHandItem())) { // a little up, over and to the left, for the hand to get at it
            float h = hold(time(event.getPartialTick()));
            event.getPoseStack().translate(-0.05f * h, 0.035f * h, 0);
            event.getPoseStack().mulPose(Axis.ZP.rotation(0.10f * h));
            return;
        }
        event.setCanceled(true);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        int side = right ? 1 : -1, light = event.getPackedLight();
        float t = time(event.getPartialTick());
        ItemDisplayContext how = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(side * (0.56f - 0.10f * hold(t)), -0.52f + 0.14f * ramp(t, 0, 10) * (1 - ramp(t, BACK, END)) - 0.6f * event.getEquipProgress(), -0.72f);
        Consumer<MultiBufferSource> draw = to -> Minecraft.getInstance().getItemRenderer().renderStatic(player, player.getMainHandItem(), how, !right, poses, to, player.level(), light, OverlayTexture.NO_OVERLAY, 0);
        MultiBufferSource buffers = event.getMultiBufferSource();
        draw.accept(buffers);
        slime(draw, buffers, false, side, t);
        poses.popPose();
        hands(player, buffers, light, t, false, right);
    }

    /** After TaCZ has drawn a gun in the hands of whoever looks. `again` draws the same once more, without the hands. */
    public static void onGun(Consumer<MultiBufferSource> again, MultiBufferSource buffers, int light) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!playing() || slimed || player == null) return;
        float t = time(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        slimed = true;
        try {
            slime(again, buffers, true, 1, t);
        } finally {
            slimed = false;
        }
        hands(player, buffers, light, t, true, true);
    }

    /** The matrix TaCZ is about to draw the second hand with. */
    public static void onLeftHand(Matrix4f at) {
        if (!playing()) return;
        restHand.set(-6 / 16f, -12 / 16f, 0).mulPosition(at).mulPosition(RenderSystem.getModelViewMatrix()); // the arm's own place in the player's model, turned over
        restElbow.set(-6 / 16f, 0, 0).mulPosition(at).mulPosition(RenderSystem.getModelViewMatrix());
        restSize = at.transformDirection(new Vector3f(1, 0, 0)).length();
    }

    /** 0 to 1: it is held a little nearer while it is wiped. */
    private static float hold(float t) {
        return ramp(t, LIFT, WIPE) * (1 - ramp(t, BACK - 4, END - 3));
    }

    private static float ramp(float t, float a, float b) {
        return CureRenderer.ramp(t, a, b);
    }

    private static void slime(Consumer<MultiBufferSource> draw, MultiBufferSource buffers, boolean gun, int side, float t) {
        if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch(); // the slime hides whatever is drawn after it, even where it is clear
        next = new Shape();
        float front = t < WIPE ? -1 : Mth.lerp(ramp(t, WIPE, WIPED), -0.1f, 1.15f);
        Shape was = shape;
        boolean gone = front > 1.1f;
        // it is first drawn as itself, a little larger, for its depth: the slime then leaves out what is clear, such as the glass of a scope
        if (!gone) {
            Fitted.loose(() -> draw.accept(type -> new Slime(type, solid(type) ? buffers.getBuffer(type) : null, null, gun, front, side)));
            if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch();
        }
        Fitted.loose(() -> draw.accept(type -> !solid(type) ? new Slime(type, null, null, gun, front, side) : new Slime(type, gone ? null : buffers.getBuffer(Film.OVER), was, gun, front, side)));
        if (next.any()) shape = next.settle();
    }

    /** Not the marks in a scope, which are only let through where its glass is. */
    private static boolean solid(RenderType type) {
        return (type.mode() == VertexFormat.Mode.QUADS || type.mode() == VertexFormat.Mode.TRIANGLES) && !(GL11.glIsEnabled(GL11.GL_STENCIL_TEST) && GL11.glGetInteger(GL11.GL_STENCIL_FUNC) == GL11.GL_EQUAL && GL11.glGetInteger(GL11.GL_STENCIL_REF) != 0);
    }

    /** What it looks like from the back to the front, or for anything that is no gun from the near side to the far one. */
    private static final class Shape {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        final float[][] raw = new float[64][];
        final Vector3f[] middle = new Vector3f[PARTS];
        final float[] tall = new float[PARTS], left = new float[PARTS], close = new float[PARTS];
        private static final float START = -1.6f, STEP = 0.055f;

        /** along: how far that is, for a gun as it looks: what is twice as far is one step further. The rest is where. */
        void add(float along, float x, float y, float z) {
            int i = Mth.clamp((int) ((along - START) / STEP), 0, 63);
            float[] r = raw[i] == null ? raw[i] = new float[] {x, x, y, y, z, z} : raw[i];
            r[0] = Math.min(r[0], x); r[1] = Math.max(r[1], x); r[2] = Math.min(r[2], y); r[3] = Math.max(r[3], y); r[4] = Math.min(r[4], z); r[5] = Math.max(r[5], z);
            low = Math.min(low, along);
            high = Math.max(high, along);
        }

        boolean any() { return high > low; }

        /** Spreads what was seen over the parts. A long side has corners only at its ends, so the gaps are filled from their neighbours. */
        Shape settle() {
            for (int p = 0; p < PARTS; p++) {
                float at = (low + (high - low) * (p + 0.5f) / PARTS - START) / STEP - 0.5f;
                int a = (int) Math.floor(at), b = a + 1;
                while (a > 0 && (a > 63 || raw[a] == null)) a--;
                while (b < 63 && (b < 0 || raw[b] == null)) b++;
                float[] one = a >= 0 && raw[a] != null ? raw[a] : raw[Math.min(b, 63)], two = b <= 63 && raw[b] != null ? raw[b] : one;
                if (one == null) one = two;
                if (one == null) return new Shape();
                float k = b == a ? 0 : Mth.clamp((at - a) / (b - a), 0, 1);
                float[] m = new float[6];
                for (int i = 0; i < 6; i++) m[i] = Mth.lerp(k, one[i], two[i]);
                middle[p] = new Vector3f((m[0] + m[1]) / 2, (m[2] + m[3]) / 2, (m[4] + m[5]) / 2);
                tall[p] = m[3] - m[2];
                left[p] = m[0];
                close[p] = m[5];
            }
            return this;
        }

        float share(float along) { return any() ? (along - low) / (high - low) : 0; }

        /** The middle of it there, 0 at the back and 1 at the front. */
        Vector3f at(float share) {
            float p = Mth.clamp(share * PARTS - 0.5f, 0, PARTS - 1.001f);
            int i = (int) p;
            return new Vector3f(middle[i]).lerp(middle[i + 1], p - i);
        }

        float tall(float share) { return tall[Mth.clamp((int) (share * PARTS), 0, PARTS - 1)]; }
        /** On the side of it that is seen: a gun shows its left, other things what is towards the eye. up: -0.5 to 0.5. */
        Vector3f skin(float share, float up, boolean gun) {
            int i = Mth.clamp((int) (share * PARTS), 0, PARTS - 1);
            Vector3f at = at(share).add(0, tall[i] * up, 0);
            if (gun) at.x = left[i] - 0.004f; else at.z = close[i] + 0.004f;
            return at;
        }
    }

    /** Slime only where the very same thing has just been drawn, so that it leaves out the holes in it. */
    private static final class Film extends RenderStateShard {
        static final RenderType OVER = RenderType.create("halcyon_goop", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
                RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(SLIME, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(EQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(false));

        private Film() { super("", () -> {}, () -> {}); }
    }

    // ------------------------------------------------------------------ the hand that wipes

    private static void hands(LocalPlayer player, MultiBufferSource buffers, int light, float t, boolean gun, boolean right) {
        if (shape.middle[0] == null) return;
        PoseStack poses = new PoseStack(); // everything here is where the eye sees it
        poses.mulPose(new Matrix4f(RenderSystem.getModelViewMatrix()).invert()); // what is drawn gets turned by this afterwards
        if (!right) poses.scale(-1, 1, 1);
        float wiped = t < WIPE ? 0 : ramp(t, WIPE, WIPED), front = t < WIPE ? -1 : Mth.lerp(wiped, -0.1f, 1.15f), size = gun ? 1 : 0.55f;
        // ---- lumps on it, and what hangs from it
        for (int i = 0; i < 18; i++) {
            float s = (i + 0.5f) / 18;
            if (s < front) continue;
            Vector3f at = shape.skin(s, 0.8f * (rand(i, 30) - 0.5f), gun);
            float far = gun ? Math.max(0.6f, -at.z) : 1, big = (0.008f + 0.022f * rand(i, 31) * rand(i, 34)) * size * far * ramp(t, -2, 3);
            blob(poses, buffers, light, at, big, big * (0.7f + 0.5f * rand(i, 32)), rand(i, 33) * 3);
            if (i % 2 != 0) continue;
            Vector3f drip = shape.skin(s, -0.30f, gun).add(0, 0, 0.01f);
            float length = ((0.06f + 0.13f * rand(i, 1)) * size * ramp(t, 2 * rand(i, 2), 18) + 0.010f * Mth.sin(t * 0.5f + i)) * far;
            blob(poses, buffers, light, new Vector3f(drip).add(0, -length / 2, 0), 0.012f * far * size, length / 2 + 0.01f, 0);
            blob(poses, buffers, light, new Vector3f(drip).add(0, -length, 0.002f), 0.021f * far * size, 0.027f * far * size, 0);
        }
        // ---- where the hand is: at rest, over the back of it, along it, out to the side, and back
        boolean two = gun && restSize > 0;
        Vector3f rest = two ? new Vector3f(restHand) : new Vector3f(-0.50f, -0.95f, -0.60f), restArm = two ? new Vector3f(restElbow) : new Vector3f(-0.75f, -1.5f, -0.2f);
        Vector3f off = new Vector3f(gun ? -0.07f : 0, gun ? 0.10f : 0.09f, 0.08f), from = shape.at(gun ? 0.12f : 0).add(off), to = shape.at(1).add(off).add(gun ? new Vector3f(-0.08f, 0.02f, -0.02f) : new Vector3f(-0.16f, -0.02f, 0));
        if (gun && from.z > -0.42f) from.z = -0.42f; // not into the eye
        reach(to);
        Vector3f side = new Vector3f(-0.46f, 0.02f, -0.86f), hand = new Vector3f(rest), elbow = new Vector3f(restArm);
        Vector3f low = new Vector3f(-0.42f, -0.82f, -0.18f), out = new Vector3f(-0.62f, -0.72f, -0.28f);
        if (t > LIFT) {
            hand.lerp(from, ramp(t, LIFT, WIPE)).add(-0.10f * Mth.sin(ramp(t, LIFT, WIPE) * Mth.PI), 0, 0.04f * Mth.sin(ramp(t, LIFT, WIPE) * Mth.PI));
            elbow.lerp(low, ramp(t, LIFT, WIPE));
        }
        if (t > WIPE) {
            Vector3f along = reach(shape.at(Mth.lerp(wiped, gun ? 0.12f : 0, 1)).add(off));
            hand.set(from).lerp(to, wiped).lerp(along, 0.5f * Mth.sin(wiped * Mth.PI)).add(0, 0.05f * Mth.sin(wiped * Mth.PI), 0.03f * Mth.sin(wiped * Mth.PI));
        }
        if (t > WIPED) {
            hand.set(to).lerp(side, ramp(t, WIPED, ASIDE));
            elbow.set(low).lerp(out, ramp(t, WIPED, ASIDE));
        }
        float flick = t > SHAKE && t < SHAKE + EVERY * SHAKES ? Mth.sin((t - SHAKE) / EVERY * Mth.TWO_PI) : 0;
        hand.add(-0.05f * flick, -0.11f * flick, -0.05f * flick);
        if (t > BACK) {
            hand.lerp(rest, ramp(t, BACK, END - 1));
            elbow.lerp(restArm, ramp(t, BACK, END - 1));
        }
        float slimy = ramp(t, WIPE + 1, WIPED) * (1 - 0.75f * ramp(t, SHAKE + 2, BACK)) * (1 - ramp(t, BACK, END - 2));
        if (t >= LIFT || !two && t > LIFT - 1) {
            float busy = ramp(t, LIFT, LIFT + 6) * (1 - ramp(t, END - 7, END - 1));
            Vector3f back = new Vector3f(-0.15f, 0.55f, 0.85f); // of the hand: that is what is seen
            float thick = Mth.lerp(busy, two ? restSize : 0.8f, 0.8f), whole = 1.15f * hand.distance(elbow) / (0.75f * thick); // the end of the arm must not be seen
            new CureRenderer.Hands(player, poses, buffers, light, right).wiping(hand, elbow, back, thick, Mth.lerp(busy, 1, Math.max(1.55f, whole)), ON_ARM, slimy);
        }
        // ---- a roll of it before the hand, and strings from it afterwards
        float push = t > WIPE && t < WIPED ? Mth.sin(wiped * Mth.PI) : 0;
        if (push > 0.05f) for (int i = 0; i < 9; i++) {
            Vector3f ahead = shape.at(Math.min(1, front + 0.10f + 0.05f * rand(i, 3))).add(off.x * 0.3f, (rand(i, 6) - 0.4f) * 0.13f * size, 0.04f);
            blob(poses, buffers, light, ahead, (0.010f + 0.018f * push * rand(i, 4)) * size, (0.012f + 0.016f * push) * size, rand(i, 5) * 2);
        }
        if (slimy > 0.25f && t < SHAKE + EVERY * 2) for (int i = 0; i < 4; i++) {
            float length = (0.04f + 0.10f * rand(i, 7)) * ramp(t, WIPE + 5, ASIDE);
            blob(poses, buffers, light, new Vector3f(hand).add(-0.06f + 0.04f * i, -0.09f - length / 2, 0.05f), 0.006f, length / 2, 0);
        }
        // ---- what flies off, away to the side
        for (int s = 0; s < SHAKES; s++) for (int i = 0; i < 13 - 3 * s; i++) {
            float a = t - (SHAKE + 1.5f + EVERY * s) - 0.6f * rand(i, 7 + s);
            if (a < 0 || a > 13) continue;
            float vx = -0.070f + 0.085f * rand(i, 11 + s), vy = -0.012f + 0.050f * rand(i, 15 + s), vz = -0.045f + 0.040f * rand(i, 19 + s), fall = 0.0075f, w = 0.010f + 0.020f * rand(i, 23 + s) * (1 - a / 18), down = vy - 2 * fall * a;
            blob(poses, buffers, light, new Vector3f(side.x - 0.02f + vx * a, side.y + 0.04f + vy * a - fall * a * a, side.z + 0.04f + vz * a), w, w * (1 + 14 * Mth.sqrt(vx * vx + down * down)), (float) Math.atan2(-vx, down));
        }
        for (int i = 0; i < 6; i++) { // and what drops from it while it is wiped
            float a = t - (WIPE + 2 + 2 * i);
            if (a < 0 || a > 12) continue;
            blob(poses, buffers, light, shape.at((2 + 2 * i) / 13f).add(0, -0.05f - 0.009f * a * a, 0.02f), 0.010f, 0.012f + 0.004f * a, 0);
        }
    }

    /** No arm is as long as TaCZ's guns are: nearer to the eye, and still before the same spot. */
    private static Vector3f reach(Vector3f at) {
        return at.z < -1.15f ? at.mul(1.15f / -at.z) : at;
    }

    private static float rand(int i, int salt) {
        float f = Mth.sin(i * 127.1f + salt * 311.7f) * 43758.547f;
        return f - Mth.floor(f);
    }

    /** A drop or a string of it, turned towards the eye. */
    private static void blob(PoseStack poses, MultiBufferSource buffers, int light, Vector3f at, float wide, float tall, float turn) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(DROP));
        float c = Mth.cos(turn), s = Mth.sin(turn);
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? -1 : 1, v = i < 2 ? -1 : 1, x = u * wide, y = v * tall;
            out.addVertex(poses.last(), at.x + x * c - y * s, at.y + x * s + y * c, at.z).setColor(-1).setUv(u / 2 + 0.5f, 0.5f - v / 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
        }
    }

    /** Draws whatever it is given again, a little larger, as slime, and notes where it was. Vertices come one part at a time, and the normal is the last of them. */
    private static final class Slime implements VertexConsumer {
        private final VertexConsumer out;
        /** Null if it is to be drawn as itself, only as large as the slime. */
        private final Shape was;
        private final boolean gun;
        private final float front;
        private final int side;
        private final Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix());
        /** The corners of one side: where they are, and the normal. */
        private final float[][] corners = new float[4][8];
        private final int[] lights = new int[4];
        /** Corners of a side: the finer things are made of triangles. */
        private final int each;
        private int n, colour = -1, over = OverlayTexture.NO_OVERLAY;

        Slime(RenderType type, VertexConsumer out, Shape was, boolean gun, float front, int side) {
            this.each = type.mode() == VertexFormat.Mode.TRIANGLES ? 3 : 4;
            this.out = out;
            this.was = was;
            this.gun = gun;
            this.front = front;
            this.side = side;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { corners[n][0] = x; corners[n][1] = y; corners[n][2] = z; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { colour = a << 24 | r << 16 | g << 8 | b; return this; }
        @Override public VertexConsumer setUv(float u, float v) { corners[n][6] = u; corners[n][7] = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { over = u & 0xFFFF | v << 16; return this; }
        @Override public VertexConsumer setUv2(int u, int v) { lights[n] = u & 0xFFFF | v << 16; return this; }

        @Override
        public VertexConsumer setNormal(float nx, float ny, float nz) {
            float[] c = corners[n];
            c[3] = nx; c[4] = ny; c[5] = nz;
            if (++n < each) return this;
            n = 0;
            if (each == 3) {
                System.arraycopy(corners[2], 0, corners[3], 0, 8);
                lights[3] = lights[2];
            }
            Vector3f a = new Vector3f(corners[0][0], corners[0][1], corners[0][2]).sub(corners[1][0], corners[1][1], corners[1][2]), b = new Vector3f(corners[1][0], corners[1][1], corners[1][2]).sub(corners[2][0], corners[2][1], corners[2][2]);
            if (Math.min(a.length(), b.length()) < 1e-4f) return this; // what TaCZ has folded away
            if (gun && Math.min(a.length(), b.length()) > 0.30f) return this; // the flash of a shot and what a scope looks through are far larger than any side of a gun
            // long sides go from behind the eye to the end of the barrel: in pieces, so that the slime ends where the hand is
            if (each == 3) {
                corner(0, 0);
                corner(1, 0);
                corner(1, 1);
                if (was != null) corner(1, 1); // the slime itself is drawn in fours
                return this;
            }
            int na = out == null ? 1 : Mth.clamp(Mth.ceil(a.length() / 0.10f), 1, 24), nb = out == null ? 1 : Mth.clamp(Mth.ceil(b.length() / 0.10f), 1, 24);
            for (int i = 0; i < na; i++) for (int j = 0; j < nb; j++) {
                corner((float) i / na, (float) j / nb);
                corner((i + 1f) / na, (float) j / nb);
                corner((i + 1f) / na, (j + 1f) / nb);
                corner((float) i / na, (j + 1f) / nb);
            }
            return this;
        }

        /** p goes from the first corner to the second, q from there to the third. */
        private void corner(float p, float q) {
            float[] c = new float[8];
            for (int i = 0; i < 8; i++) c[i] = Mth.lerp(q, Mth.lerp(p, corners[0][i], corners[1][i]), Mth.lerp(p, corners[3][i], corners[2][i]));
            int light = lights[0];
            Vector3f at = eye.transformPosition(new Vector3f(c[0], c[1], c[2]));
            float along = gun ? (float) Math.log(Math.max(-at.z, 0.05f)) : -at.x * side, u, v, nx = c[3], ny = c[4], nz = c[5];
            if (!gun || at.z < -0.5f) next.add(along, at.x * side, at.y, at.z);
            if (out == null) return;
            float thick = 0.0035f, x = c[0] + nx * thick, y = c[1] + ny * thick, z = c[2] + nz * thick;
            if (was == null) {
                out.addVertex(x, y, z).setColor(colour).setUv(c[6], c[7]).setOverlay(over).setLight(light).setNormal(nx, ny, nz);
                return;
            }
            float alpha = 255 * Mth.clamp((was.share(along) - front) / 0.10f + 0.5f, 0, 1);
            float ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
            u = (ax > ay && ax > az ? c[2] : c[0]) * 3.2f;
            v = (ay >= ax && ay > az ? c[2] : c[1]) * 3.2f;
            out.addVertex(x, y, z).setColor(255, 255, 255, (int) alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
        }
    }
}
