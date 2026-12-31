package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.StorageEntity;
import com.halcyon.entity.Hideout;
import com.halcyon.entity.Hideout.State;
import com.halcyon.network.HidePayload;
import com.halcyon.network.HidePayload.What;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.api.item.IGun;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Hiding in a locker, for whoever does it: the click that does it, the way in, what is to be seen through the slits, and the breath they hold. What
 * everybody else sees of it is a shut door. The rules are in entity/Hideout.java.
 */
public final class HideView {
    private static final ResourceLocation LOCKER = Halcyon.id("textures/block/locker.png");
    /** Seen from within, from the hinge side: how far the edge of the door is from the hinge, where that is, and how far the door goes. */
    private static final float HINGE = -0.445f, WIDE = 0.89f, PLANE = 0.41f, OPENS = 105;
    /** Where the eyes are in there: at the slits, and close to them. */
    private static final Vec3 INSIDE = new Vec3(0, 1.722, 0.15);
    /** After firing nobody means to climb into a locker for so many ticks. */
    private static final int FOUGHT = 30;

    private static Vec3 eye = Vec3.ZERO;
    private static float yaw, pitch, held, heldBefore;
    private static boolean sneaks, holds;
    @Nullable private static CameraType before;
    private static int beat, breath, shot = -1000;

    private HideView() {}

    @Nullable
    private static Hideout mine() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && me.isAlive() ? Hideout.of(me) : null;
    }

    private static boolean first() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson() && !LastMoments.dying();
    }

    // ------------------------------------------------------------------ the buttons

    /** The locker that a click would take them into, or null: near enough, and with a gun at arm's length, with the door towards them, and nothing in the hand that says otherwise. */
    @Nullable
    private static BlockPos meant(Minecraft mc) {
        LocalPlayer me = mc.player;
        if (me == null || me.isSpectator() || me.isPassenger() || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        if (hit.getLocation().distanceTo(me.getEyePosition()) > (me.getMainHandItem().getItem() instanceof IGun ? 2.8 : 4) || !Hideout.before(me, hit.getBlockPos())) return null;
        if (me.getMainHandItem().is(ItemTags.PICKAXES)) return null; // that is how one is taken down
        if (me.getMainHandItem().getItem() instanceof IGun && (IClientPlayerGunOperator.fromLocalPlayer(me).isAim() || me.tickCount - shot < FOUGHT && me.tickCount >= shot)) return null; // aimed, it is shot at
        return hit.getBlockPos();
    }

    static void onMouse(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null || event.getAction() != GLFW.GLFW_PRESS) return;
        boolean attack = mc.options.keyAttack.matchesMouse(event.getButton()), use = mc.options.keyUse.matchesMouse(event.getButton());
        if ((attack || use) && press(mc, attack)) event.setCanceled(true); // guns hear nothing of it either
    }

    static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS) return;
        boolean attack = mc.options.keyAttack.matches(event.getKey(), event.getScanCode()), use = mc.options.keyUse.matches(event.getKey(), event.getScanCode());
        if (attack || use) press(mc, attack);
    }

    /** Whether it had to do with a locker. */
    private static boolean press(Minecraft mc, boolean attack) {
        Hideout h = mine();
        if (h != null) {
            if (h.state() == State.SHUT) say(attack ? What.KNOCK : What.OUT);
            return true;
        }
        BlockPos at = attack ? meant(mc) : null;
        if (at == null) return false;
        PacketDistributor.sendToServer(new HidePayload(What.IN, at));
        return true;
    }

    private static void say(What what) {
        PacketDistributor.sendToServer(new HidePayload(what, BlockPos.ZERO));
    }

    static void onShoot(GunShootEvent event) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (event.getLogicalSide().isClient() && event.getShooter() == me && me != null) shot = me.tickCount;
    }

    /** To crouch is to climb out, and jumping is not to breathe. */
    static void onInput(MovementInputUpdateEvent event) {
        Hideout h = Hideout.of(event.getEntity());
        var in = event.getInput();
        boolean sneak = in.shiftKeyDown, hold = h != null && in.jumping;
        if (h != null) {
            if (sneak && !sneaks && h.state() == State.SHUT) say(What.OUT);
            in.shiftKeyDown = in.jumping = false;
        }
        sneaks = sneak;
        if (h == null) holds = false;
        else if (hold != holds) say((holds = hold) ? What.HOLD : What.BREATHE);
    }

    // ------------------------------------------------------------------ what it is like

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || mc.isPaused()) return;
        Hideout h = mine();
        heldBefore = held;
        if (h != null && !mc.options.getCameraType().isFirstPerson()) { // from behind them there is only metal
            if (before == null) before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (h == null && before != null) {
            mc.options.setCameraType(before);
            before = null;
        }
        if (h == null) {
            held = heldBefore = 0;
            breath = 12;
            eye = me.getEyePosition();
            yaw = me.getYRot();
            pitch = me.getXRot();
            return;
        }
        if (h.state() == State.IN) { // the way in turns them round
            me.setYRot(me.getYRot() + Mth.wrapDegrees(h.getYRot() - me.getYRot()));
            me.setXRot(0);
            me.yRotO = me.getYRot();
            me.xRotO = 0;
        }
        boolean now = h.holding();
        held += ((now ? 1 : 0) - held) * (now ? 0.28f : 0.4f);
        if (h.state() != State.SHUT) return;
        if (now) { // their heart, faster and louder the longer it takes
            float out = 1 - h.lungs();
            breath = 6;
            if (--beat <= 0) {
                beat = (int) Mth.lerp(out, 19, 7);
                sound(ModSounds.HEARTBEAT.get(), 0.95f + 0.25f * out, 0.35f + 0.65f * out);
            }
        } else {
            beat = 0;
            if (--breath <= 0) {
                breath = h.visited() ? 34 : 56;
                if (Panting.left() > 0.8f) sound(ModSounds.LOCKER_BREATH.get(), h.visited() ? 1.08f : 0.94f, h.visited() ? 0.6f : 0.35f); // Panting has the heavier ones
            }
        }
    }

    private static void sound(net.minecraft.sounds.SoundEvent sound, float pitch, float loud) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, loud));
    }

    /** There is no turning round in there. */
    static void onFrame(RenderFrameEvent.Pre event) {
        LocalPlayer me = Minecraft.getInstance().player;
        Hideout h = mine();
        if (h == null || h.state() == State.IN) return;
        float off = Mth.wrapDegrees(me.getYRot() - h.getYRot()), less = Mth.clamp(off, -58, 58) - off;
        me.setYRot(me.getYRot() + less);
        me.yRotO += less;
        me.setXRot(Mth.clamp(me.getXRot(), -28, 40));
        me.xRotO = Mth.clamp(me.xRotO, -28, 40);
    }

    private static float ramp(float t, float a, float b) {
        return Hideout.ramp(t, a, b);
    }

    public static void camera(Entity who, float partial, Camera camera, Torn.Turn view) {
        Hideout h = mine();
        if (h == null || who != Minecraft.getInstance().player || !first()) return;
        float t = h.age(partial), own = who.getViewYRot(partial), down = who.getViewXRot(partial);
        Vec3 inside = h.place(INSIDE.x, INSIDE.y, INSIDE.z);
        switch (h.state()) {
            case IN -> {
                float to = ramp(t, 0, 8), in = ramp(t, 8, 19), turn = ramp(t, 9, 22), sway = Mth.sin(Mth.PI * in);
                float ahead = Mth.wrapDegrees(h.getYRot() + 180 - yaw);
                Vec3 at = eye.lerp(h.place(0.06, 1.60, 1.10), to).lerp(inside, in).add(0, -0.11 * sway, 0);
                view.to(at, yaw + ahead * to + 180 * turn, Mth.lerp(turn, Mth.lerp(to, pitch, 9), 0) + 7 * sway, 5 * sway);
            }
            case SHUT -> {
                float side = Mth.sin((own - h.getYRot()) * Mth.DEG_TO_RAD), k = Mth.lerp(partial, heldBefore, held), out = k * (1 - h.lungs()), slow = h.tickCount + partial;
                // leaning over to look along the wall brings the eyes to the other side
                Vec3 at = h.place(0.13 * side, INSIDE.y + 0.006 * Mth.sin(slow * 0.105f) * (1 - k), INSIDE.z + 0.015);
                view.to(at, own + 0.5f * out * Mth.sin(slow * 1.9f), down + 0.5f * out * Mth.sin(slow * 2.3f + 1), 0.8f * out * Mth.sin(slow * 0.7f));
            }
            case OUT -> view.to(inside.lerp(h.place(0, 1.63, 0.95), ramp(t, 4, Hideout.OUT)).add(0, -0.08 * Mth.sin(Mth.PI * ramp(t, 4, Hideout.OUT)), 0), own, down, 3 * Mth.sin(Mth.PI * ramp(t, 4, Hideout.OUT)));
            case TORN -> {
                float k = ramp(t, 1, Hideout.TORN);
                view.to(inside.lerp(h.place(0.3, 1.25, 0.95), k), own + 14 * Mth.sin(t * 1.1f) * (1 - k), down + 24 * Mth.sin(Mth.PI * k), 26 * Mth.sin(Mth.PI * 0.8f * k));
            }
        }
    }

    // ------------------------------------------------------------------ the door from within

    /** Whether they look at the inside of this one's door, which is not made for that. */
    static boolean within(StorageEntity box) {
        Hideout h = box.hider();
        if (h == null || h != mine() || !first()) return false;
        return h.state() == State.IN ? h.age(0) > 11 : h.state() != State.OUT || h.age(0) < 10;
    }

    /** Where the slits are, in the model of the locker. They are wider than from outside, and go further down: what sniffs at the door is low. */
    private static final float LOW = 1.465f, GAP = 0.028f, SLAT = 0.021f, LEFT = 0.27f, RIGHT = 0.73f;
    private static final int GAPS = 8;

    /** The same door, with slits that one can look through. The stack is that of the locker's model, turned as far as the door is open. */
    static void door(PoseStack stack, MultiBufferSource buffers, int light) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(LOCKER));
        PoseStack.Pose at = stack.last();
        int dim = LightTexture.pack(Math.max(1, LightTexture.block(light) * 2 / 5), LightTexture.sky(light) * 2 / 5);
        float high = LOW + GAPS * GAP + (GAPS - 1) * SLAT;
        box(out, at, 0.055f, 0.085f, 0.04f, 0.945f, LOW, 0.09f, dim);
        box(out, at, 0.045f, high, 0.04f, 0.955f, 1.965f, 0.09f, dim); // a little more than there is, so that no light comes in round it
        box(out, at, 0.045f, LOW, 0.04f, LEFT, high, 0.09f, dim);
        box(out, at, RIGHT, LOW, 0.04f, 0.955f, high, 0.09f, dim);
        for (int i = 0; i < GAPS - 1; i++) {
            float y = LOW + GAP + i * (GAP + SLAT);
            box(out, at, LEFT, y, 0.052f, RIGHT, y + SLAT, 0.070f, dim);
        }
        box(out, at, 0.13f, 0.98f, 0.09f, 0.20f, 1.14f, 0.115f, dim); // the back of the handle
    }

    private static void box(VertexConsumer out, PoseStack.Pose at, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        quad(out, at, light, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(out, at, light, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(out, at, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, at, light, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(out, at, light, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(out, at, light, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    /** The inside of the door has its own place in the locker's texture. */
    private static void quad(VertexConsumer out, PoseStack.Pose at, int light, float nx, float ny, float nz, float... p) {
        for (int i = 0; i < 12; i += 3) {
            float u = (173 + (p[i] - 0.055f + (p[i + 2] - 0.09f) * Math.abs(nx)) / 0.89f * 83) / 512, v = (191 + (1.915f - p[i + 1] - (p[i + 2] - 0.09f) * Math.abs(ny)) / 1.83f * 173) / 512;
            out.addVertex(at, p[i], p[i + 1], p[i + 2]).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, nx, ny, nz);
        }
    }

    // ------------------------------------------------------------------ their hands

    /** Draws nothing but the arms of whoever is in there, for themselves. */
    static final class Arms extends EntityRenderer<Hideout> {
        Arms(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public boolean shouldRender(Hideout h, Frustum frustum, double x, double y, double z) {
            return h == mine();
        }

        @Override
        public ResourceLocation getTextureLocation(Hideout h) {
            return LOCKER;
        }

        @Override
        public void render(Hideout h, float entityYaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            LocalPlayer me = Minecraft.getInstance().player;
            StorageEntity box = h.box();
            if (h != mine() || !first() || box == null) return;
            BlockPos front = box.getBlockPos().relative(box.getBlockState().getValue(com.halcyon.deco.Prop.FACING)).above();
            int outside = LevelRenderer.getLightColor(h.level(), front), dim = LightTexture.pack(Math.max(2, LightTexture.block(outside) / 2), LightTexture.sky(outside) / 2);
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-h.getYRot())); // +Z is out of the door now, and +X to the left of whoever looks out
            stack.translate(0, -Hideout.FLOOR, 0);
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 off = camera.getPosition().subtract(h.position()).yRot(h.getYRot() * Mth.DEG_TO_RAD);
            Vector3f eye = new Vector3f((float) off.x, (float) (off.y + Hideout.FLOOR), (float) off.z);
            float t = h.age(partial), turn = box.open(partial) * OPENS * Mth.DEG_TO_RAD;
            switch (h.state()) {
                case IN -> {
                    if (t < 12) { // pulls it open by its edge
                        float to = ramp(t, 0, 3) * (1 - ramp(t, 7, 11));
                        hand(me, stack, buffers, outside, eye, door(turn, 0.80f, 0.035f, 1.26f), new Vector3f(0.42f, 0.95f, 0.75f), to, 1);
                    } else { // and shut again behind them
                        float to = ramp(t, 14, 17) * (1 - ramp(t, 24, 26));
                        hand(me, stack, buffers, dim, eye, door(turn, 0.62f, -0.07f, 1.52f), new Vector3f(-0.25f, 1.1f, 0.1f), to, -1);
                    }
                }
                case OUT -> hand(me, stack, buffers, dim, eye, door(turn, 0.60f, -0.07f, 1.52f), new Vector3f(-0.25f, 1.1f, 0.1f), ramp(t, 0, 2) * (1 - ramp(t, 6, 10)), -1);
                case SHUT -> {
                    float k = Mth.lerp(partial, heldBefore, held);
                    if (k > 0.03f) mouth(me, stack, buffers, dim, eye, camera, h.getYRot(), k, h.tickCount + partial, 1 - h.lungs());
                }
                default -> {}
            }
            stack.popPose();
        }

        /** A place on the door, that far from its hinge, that far before it, and that high. */
        private static Vector3f door(float turn, float along, float before, float y) {
            float c = Mth.cos(turn), s = Mth.sin(turn);
            return new Vector3f(HINGE + along * WIDE * c - before * s, y, PLANE + along * WIDE * s + before * c);
        }

        private static boolean right(LocalPlayer me) {
            return !(com.halcyon.limb.Arms.lost(me) && com.halcyon.limb.Arms.side(me) == HumanoidArm.RIGHT);
        }

        /** An arm from beside the eye to there. rightwards: which way along X is to their right. */
        private static void hand(LocalPlayer me, PoseStack stack, MultiBufferSource buffers, int light, Vector3f eye, Vector3f there, Vector3f away, float to, float rightwards) {
            if (to <= 0.01f) return;
            boolean right = right(me);
            Vector3f shoulder = new Vector3f(eye).add((right ? 0.26f : -0.26f) * rightwards, -0.38f, 0), hand = new Vector3f(away).lerp(there, to);
            float far = hand.distance(shoulder);
            if (far > 0.95f) hand.sub(shoulder).mul(0.95f / far).add(shoulder); // no arm is longer than that
            new CureRenderer.Hands(me, stack, buffers, light, !right).wiping(hand, shoulder, new Vector3f(0, -0.3f, rightwards), 0.85f, Math.max(0.9f, hand.distance(shoulder) / 0.60f), null, 0);
        }

        /** Flat over their mouth, which is just out of sight. */
        private static void mouth(LocalPlayer me, PoseStack stack, MultiBufferSource buffers, int light, Vector3f eye, Camera camera, float facing, float k, float t, float out) {
            boolean right = right(me);
            float turn = facing * Mth.DEG_TO_RAD, s = right ? -1 : 1;
            Vector3f ahead = new Vector3f(camera.getLookVector()).rotateY(turn), up = new Vector3f(camera.getUpVector()).rotateY(turn), left = new Vector3f(camera.getLeftVector()).rotateY(turn);
            float shake = 0.0035f * out * Mth.sin(t * 2.1f);
            Vector3f hand = new Vector3f(eye).add(new Vector3f(ahead).mul(0.155f)).add(new Vector3f(up).mul(-0.118f - 0.16f * (1 - k) + shake)).add(new Vector3f(left).mul(-0.10f * s));
            Vector3f elbow = new Vector3f(eye).add(new Vector3f(ahead).mul(0.17f)).add(new Vector3f(up).mul(-0.25f)).add(new Vector3f(left).mul(0.42f * s));
            new CureRenderer.Hands(me, stack, buffers, light, !right).wiping(hand, elbow, new Vector3f(ahead).negate(), 0.52f, 1.2f, null, 0);
        }
    }

    // ------------------------------------------------------------------ what the others see

    /** Bent, with the head under the shelf. */
    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        if (Hideout.of(who) == null) return;
        float k = Hideout.of(who).state() == State.SHUT ? 1 : 0.5f;
        model.body.xRot = 0.42f * k;
        model.body.y += 3.0f * k;
        model.head.y += 4.0f * k;
        model.hat.copyFrom(model.head);
        model.rightLeg.z += 3.6f * k;
        model.leftLeg.z += 3.6f * k;
        for (int i = 0; i < 2; i++) {
            var arm = i == 0 ? model.rightArm : model.leftArm;
            float side = i == 0 ? 1 : -1;
            arm.y += 3.0f * k;
            arm.x += 1.4f * side * k;
            arm.xRot = Mth.lerp(k, arm.xRot, -0.75f);
            arm.yRot = -0.55f * side * k;
            arm.zRot = 0;
        }
    }

    private static boolean unseen(@Nullable Entity who) {
        return Hideout.hides(who) && (who != Minecraft.getInstance().player || first());
    }

    static void onPlayer(RenderPlayerEvent.Pre event) {
        if (unseen(event.getEntity())) event.setCanceled(true);
    }

    static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player p && Hideout.hides(p)) event.setCanRender(TriState.FALSE);
    }

    static void onHand(RenderHandEvent event) {
        if (mine() != null) event.setCanceled(true);
    }

    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (mine() == null || event.getName().getNamespace().equals(Halcyon.MODID)) return;
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) || event.getName().equals(VanillaGuiLayers.HOTBAR) || event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME) || event.getName().getNamespace().equals("tacz")) event.setCanceled(true);
    }

    /** Dark at the edges, and with no air left dark almost everywhere, a little more at each beat. */
    static void onGui(RenderGuiEvent.Pre event) {
        Hideout h = mine();
        if (h == null || !first()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), t = h.age(partial);
        float in = switch (h.state()) {
            case IN -> ramp(t, 17, 25);
            case SHUT -> 1;
            case OUT -> 1 - ramp(t, 0, 6);
            case TORN -> 1 - ramp(t, 0, 3);
        };
        float gone = h.state() == State.SHUT ? 1 - h.lungs() : 0, pulse = Mth.lerp(partial, heldBefore, held) * Math.max(0, beat - partial) / 19f, deep = 0.10f + 0.42f * gone * gone + 0.05f * pulse;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), high = g.guiHeight(), bands = 28;
        float strong = in * (0.45f + 0.55f * gone);
        for (int i = 0; i < bands; i++) {
            int a = (int) (strong * 34 * (1 - i / (float) bands)) << 24, y = Math.round(high * deep * (i + 1) / bands), x = Math.round(w * deep * (i + 1) / bands);
            g.fill(0, 0, w, y, a);
            g.fill(0, high - y, w, high, a);
            g.fill(0, y, x, high - y, a);
            g.fill(w - x, y, w, high - y, a);
        }
        if (gone > 0.55f) g.fill(0, 0, w, high, (int) (140 * (gone - 0.55f) / 0.45f) << 24);
    }
}
