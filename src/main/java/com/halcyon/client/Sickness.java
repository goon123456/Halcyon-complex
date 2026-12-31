package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.BloodSim;
import com.halcyon.infection.Fits;
import com.halcyon.infection.Fits.Fit;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** What infection/Fits.java looks like: behind the eyes of whoever is having it, and to everybody else. */
public final class Sickness {
    static final ResourceLocation BLOODY = Halcyon.id("textures/entity/bloody_hand.png");
    private static final Random RANDOM = new Random();

    private Sickness() {}

    private static float ramp(float t, float a, float b) {
        return Fits.ramp(t, a, b);
    }

    private static Fit of(Entity who) {
        Fit fit = who instanceof Player p && p.isAlive() ? Fits.fit(p) : Fit.NONE;
        return fit != Fit.NONE && Filters.vomit() ? Fit.COUGH : fit; // with that filter on, this is all anybody ever has
    }

    // ------------------------------------------------------------------ what they can still do

    static void onInput(MovementInputUpdateEvent event) {
        Fit fit = of(event.getEntity());
        if (fit == Fit.NONE) return;
        float k = Fits.down(fit, Fits.time(event.getEntity(), 1)), slow = 1 - k * switch (fit) {
            case COUGH -> 0.35f;
            case COUGH_BLOOD -> 0.6f;
            default -> 0.97f;
        };
        var in = event.getInput();
        in.forwardImpulse *= slow;
        in.leftImpulse *= slow;
        if (fit.heavy() && k > 0.2f) {
            in.jumping = false;
            event.getEntity().setSprinting(false);
        }
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        Fit fit = of(player);
        if (!fit.heavy() || Fits.time(player, 1) > fit.length - 16) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** Their other hand is not on the gun then: it is at their mouth. See mixin/LeftHandRenderMixin.java. */
    public static boolean letGo() {
        LocalPlayer player = Minecraft.getInstance().player;
        return of(player) != Fit.NONE && !player.isPassenger();
    }

    // ------------------------------------------------------------------ the view

    /** Bends over with them. Called when the camera has been put where the player is, looking out of their eyes. */
    public static void camera(Entity entity, float partial, Camera now, Torn.Turn turn) {
        Fit fit = entity == Minecraft.getInstance().player ? of(entity) : Fit.NONE;
        if (fit == Fit.NONE || entity.isPassenger()) return;
        float t = Fits.time((Player) entity, partial);
        Vec3 from = now.getPosition(), to = from.add(Fits.leans(fit, t, now.getYRot()));
        HitResult wall = entity.level().clip(new ClipContext(from, to.add(to.subtract(from).scale(0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        if (wall.getType() != HitResult.Type.MISS) to = from.lerp(to, Math.max(0, Math.min(1, (wall.getLocation().distanceTo(from) - 0.2) / Math.max(0.01, to.distanceTo(from)))));
        turn.to(to, now.getYRot(), Math.min(88, Fits.pitch(fit, t, now.getXRot())), 0);
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        Fit fit = of(player);
        if (fit == Fit.NONE || !ClientConfig.SHAKE.get() || LastMoments.dying()) return;
        float t = Fits.time(player, (float) event.getPartialTick()), h = Fits.heave(fit, t), k = Fits.down(fit, t), hard = fit.heavy() ? 1 : 0.6f;
        event.setRoll(event.getRoll() + hard * (h * 1.9f * Mth.sin(t * 1.9f) + (fit.heavy() ? k * 3.5f * Mth.sin(t * 0.09f) : 0)));
        event.setYaw(event.getYaw() + hard * h * 0.9f * Mth.sin(t * 2.3f + 1));
        event.setPitch(event.getPitch() + hard * h * 0.8f * Mth.sin(t * 2.7f));
    }

    // ------------------------------------------------------------------ their own hands

    private static Vector3f v(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    /** The view's right is +X and away is -Z. Worked out with the left hand, and mirrored for someone left-handed. */
    static void onHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        Fit fit = of(player);
        if (fit == Fit.NONE || player.isPassenger()) return;
        float partial = event.getPartialTick(), t = Fits.time(player, partial);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT, main = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND;
        PoseStack poses = event.getPoseStack();
        if (!fit.heavy()) {
            if (main || player.isUsingItem()) return; // whatever they were holding stays where it is
            event.setCanceled(true);
            poses.pushPose();
            if (!right) poses.scale(-1, 1, 1);
            cough(new CureRenderer.Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), right), fit, t);
            poses.popPose();
            return;
        }
        event.setCanceled(true);
        if (!main) return;
        // both hands: on the knees, or flat on the floor
        float k = ramp(t, 4, 17) * (1 - ramp(t, fit.length - 24, fit.length - 6)), h = Fits.heave(fit, t);
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Quaternionf back = new Quaternionf(camera.rotation()).conjugate();
        Vec3 feet = player.getPosition(partial), eye = camera.getPosition();
        for (int s = -1; s <= 1; s += 2) {
            boolean floor = fit == Fit.VOMIT_BLOOD;
            float yaw = camera.getYRot();
            Vec3 ahead = Vec3.directionFromRotation(0, yaw), side = Vec3.directionFromRotation(0, yaw + 90).scale(s);
            Vec3 at = floor ? feet.add(ahead.scale(1.02)).add(side.scale(0.34)).add(0, 0.05, 0) : feet.add(ahead.scale(0.52)).add(side.scale(0.30)).add(0, 0.52, 0);
            Vec3 shoulder = floor ? feet.add(ahead.scale(0.35)).add(side.scale(0.52)).add(0, 0.72, 0) : feet.add(ahead.scale(0.28)).add(side.scale(0.50)).add(0, 1.02, 0);
            Vector3f hand = at.subtract(eye).toVector3f().rotate(back), elbow = shoulder.subtract(eye).toVector3f().rotate(back), up = v(0, floor ? 0 : 1, 0).add(ahead.toVector3f().mul(floor ? -1 : 0.4f)).rotate(back);
            Vector3f away = v(s * 0.25, -0.7, 0.35).mul(1 - k);
            hand.add(away).add(0, 0.012f * h * Mth.sin(t * 2.1f + s), 0);
            elbow.add(away);
            poses.pushPose();
            boolean mirrored = s > 0; // Hands draws a left one
            if (mirrored) {
                poses.scale(-1, 1, 1);
                hand.x = -hand.x;
                elbow.x = -elbow.x;
                up.x = -up.x;
            }
            new CureRenderer.Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), !mirrored).sick(hand, elbow, up, floor ? ramp(t, 26, 33) : 0);
            poses.popPose();
        }
    }

    private static final java.util.Map<ResourceLocation, boolean[]> GLOVES = new java.util.HashMap<>();

    /** Whether the outer layer of a skin covers the hand, so that blood has to go on top of that. */
    static boolean gloved(ResourceLocation skin, boolean right) {
        return GLOVES.computeIfAbsent(skin, s -> {
            boolean[] has = new boolean[2];
            Minecraft.getInstance().getTextureManager().getTexture(s).bind();
            if (org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH) != 64 || org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT) != 64) return new boolean[] {true, true};
            try (com.mojang.blaze3d.platform.NativeImage image = new com.mojang.blaze3d.platform.NativeImage(64, 64, false)) {
                image.downloadTexture(0, false);
                for (int i = 0; i < 2; i++) for (int x = 0; x < 14; x++) for (int y = 0; y < 3; y++) has[i] |= (image.getPixelRGBA((i == 0 ? 48 : 40) + x, (i == 0 ? 61 : 45) + y) >>> 24) > 20;
            }
            return has;
        })[right ? 1 : 0];
    }

    private static void cough(CureRenderer.Hands hands, Fit fit, float t) {
        boolean blood = fit == Fit.COUGH_BLOOD;
        float in = ramp(t, 0, 6), out = blood ? ramp(t, Fits.LOWER, fit.length - 2) : ramp(t, 25, 34), h = Fits.heave(fit, t), see = blood ? ramp(t, Fits.AWAY, Fits.AWAY + 9) : 0;
        // at the mouth, with the back of the hand to be seen, and then held out with the palm up
        Vector3f end = v(0.075, -0.105, -0.350).lerp(v(-0.035, 0.045, -0.640), see), elbow = v(-0.50, -0.66, -0.42).lerp(v(-0.34, -0.80, -0.36), see), up = v(0.15, -0.2, 1).lerp(v(0.12, 0.35, 1), see);
        if (see > 0 && see < 1) up.lerp(v(-1, 0.1, 0.2), Mth.sin(see * Mth.PI) * 0.8f); // it turns over on the way
        float shake = see * (1 - out);
        end.add(0.006f * shake * Mth.sin(t * 1.7f), -0.03f * h + 0.005f * shake * Mth.sin(t * 2.3f), 0.05f * h);
        elbow.add(0, -0.03f * h, 0.02f * h);
        Vector3f away = v(-0.30, -0.75, 0.10).mul(1 - in + out);
        hands.sick(end.add(away), elbow.add(away), up, blood ? ramp(t, 14, 19) : 0);
    }

    // ------------------------------------------------------------------ what others see

    /** Legs, back, arms and head for anyone in the middle of it. The model's units: 16 to a block, down is +Y and ahead is -Z. */
    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        if (!(who instanceof Player player)) return;
        model.body.z = 0;
        model.head.z = 0;
        Fit fit = of(player);
        if (fit == Fit.NONE || !fit.heavy() && player.isUsingItem() || player.isPassenger() || player.isVisuallySwimming() || player.isSleeping()) return;
        float t = Fits.time(player, partial), k = Fits.down(fit, t), h = Fits.heave(fit, t);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        ModelPart free = right ? model.leftArm : model.rightArm;
        float s = right ? 1 : -1;
        if (!fit.heavy()) {
            bend(model, k * (0.16f + 0.05f * Mth.sin(t * 0.2f)) + 0.16f * h, 0, k);
            float see = fit == Fit.COUGH_BLOOD ? ramp(t, Fits.AWAY, Fits.AWAY + 9) : 0;
            free.xRot = Mth.lerp(k, free.xRot, Mth.lerp(see, -2.05f, -1.42f) + 0.12f * h);
            free.yRot = Mth.lerp(k, free.yRot, s * Mth.lerp(see, 0.62f, 0.30f));
            free.zRot = Mth.lerp(k, free.zRot, 0);
            model.head.xRot = Mth.lerp(k, model.head.xRot, Mth.lerp(see, 0.42f, 0.62f)) + 0.22f * h;
            model.head.yRot = Mth.lerp(k, model.head.yRot, see * s * 0.14f);
        } else {
            boolean knees = fit == Fit.VOMIT_BLOOD;
            float fold = knees ? 1.18f : 1.06f, sink = knees ? 7.4f * k : 1.1f * k;
            bend(model, fold * k + 0.13f * h, sink, k);
            for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
                leg.xRot = Mth.lerp(k, leg.xRot, knees ? 1.18f : 0.10f);
                leg.zRot = Mth.lerp(k, leg.zRot, leg == model.rightLeg ? 0.07f : -0.07f);
                leg.y = 12 + sink;
            }
            for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
                float m = arm == model.rightArm ? 1 : -1;
                arm.xRot = Mth.lerp(k, arm.xRot, knees ? -0.16f : 0.34f) - 0.05f * h;
                arm.yRot = Mth.lerp(k, arm.yRot, 0);
                arm.zRot = Mth.lerp(k, arm.zRot, knees ? 0.16f * m : -0.06f * m);
            }
            model.head.xRot = Mth.lerp(k, model.head.xRot, knees ? 0.95f : 1.0f) + 0.16f * h * Mth.sin(t * 1.4f);
            model.head.yRot = Mth.lerp(k, model.head.yRot, 0);
        }
        model.hat.copyFrom(model.head);
    }

    /** Everything above the waist goes forward around it, and all of it goes down. */
    private static void bend(HumanoidModel<?> model, float a, float sink, float k) {
        float c = Mth.cos(a), s = Mth.sin(a);
        model.body.xRot = a;
        model.body.yRot *= 1 - k;
        model.body.y = 12 - 12 * c + sink;
        model.body.z = -12 * s;
        model.head.y = 12 - 12 * c + sink;
        model.head.z = -12 * s;
        for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
            arm.y = 12 - 10 * c + sink;
            arm.z = -10 * s;
        }
    }

    // ------------------------------------------------------------------ what comes out

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            Fit fit = of(p);
            if (fit == Fit.NONE || fit == Fit.COUGH || p.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 48 * 48) continue;
            int t = (int) Fits.time(p, 0);
            boolean own = p == mc.player && mc.options.getCameraType().isFirstPerson();
            float yaw = own ? p.getYRot() : p.yBodyRot, pitch = Fits.pitch(fit, t, p.getXRot());
            Vec3 look = Vec3.directionFromRotation(Math.min(80, pitch) - (own ? 24 : 0), yaw), mouth = p.getEyePosition().add(Fits.leans(fit, t, yaw));
            mouth = own ? mouth.add(Vec3.directionFromRotation(pitch, yaw).scale(0.24)).add(Vec3.directionFromRotation(pitch + 90, yaw).scale(0.17)) : mouth.add(look.scale(0.26)).add(0, -0.16, 0); // their own comes from just under what they can see
            if (fit == Fit.COUGH_BLOOD) {
                int[] at = Fits.coughs(fit);
                if (t == at[2] || t == at[3]) BloodSim.spew(mouth, look.scale(0.10), 0.03, 5, 0.011f, true); // what gets past the fingers
                if (t > Fits.AWAY + 6 && t < Fits.LOWER && t % 7 == 0) BloodSim.spew(p.getEyePosition().add(look.scale(0.55)).add(0, -0.12, 0), Vec3.ZERO, 0.004, 1, 0.014f, true);
                continue;
            }
            pour(mouth, look, t, Fits.surges(fit), fit.bloody());
            for (int at : Fits.pieces(fit)) if (t == at) Gobbets.spit(mouth, look.scale(0.20), at);
        }
    }

    /** What is brought up, from this mouth, this way, at this tick. */
    static void pour(Vec3 mouth, Vec3 look, int t, int[][] surges, boolean blood) {
        if (Filters.vomit()) return;
        for (int[] s : surges) {
            if (t < s[0] || t > s[1]) continue;
            float in = (t - s[0]) / (float) (s[1] - s[0]), much = (0.45f + 0.55f * Mth.sin(in * Mth.PI)) * (0.7f + 0.3f * Mth.sin(t * 1.7f));
            BloodSim.spew(mouth, look.scale(0.13 + 0.15 * much), 0.018 + 0.018 * much, 3 + Math.round(11 * much), 0.022f + 0.014f * much, blood);
        }
        int end = surges[surges.length - 1][1];
        if (t > end && t < end + 40 && RANDOM.nextInt(5) == 0) BloodSim.spew(mouth, Vec3.ZERO, 0.004, 1, 0.016f, blood); // and it goes on dripping
    }
}
