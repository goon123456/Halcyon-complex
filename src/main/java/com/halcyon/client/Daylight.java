package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Escape;
import com.halcyon.lift.Lift;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/**
 * The end of an Annex as those in it see it: how long is left, the shocks, the blast, and then the two last scenes under
 * the open sky. They begin the same, and not a word is said in either. lift/Meltdown.java and lift/Escape.java decide what is shown and when.
 */
public final class Daylight {
    // ticks into the scene of someone who has carried it out
    private static final int DOUBT = 62, RAISE = 72, CREEP = 92, FULL = 188, FAIL = 204, KNEES = 220, TIP = 246, GROUND = 262, BLACK = 336, WAKE = 366;
    private static final int FRAMES = 12;
    private static final ResourceLocation[] SKIN = new ResourceLocation[FRAMES];
    static {
        Arrays.setAll(SKIN, i -> Halcyon.id("textures/entity/turning_" + i + ".png"));
    }
    /** Ticks left, or below nothing. */
    private static int left = -1, begun, heard;

    /** Whether the reactor has been set off and the power is gone. */
    static boolean racing() {
        return left >= 0;
    }
    private static float shock, shockOld;
    /** Ticks since the blast, and when it gets to them: 0 for those in the car. */
    private static int blast = -1, reaches;
    @Nullable private static Step scene;
    private static int age;
    private static float yaw, pitch, open;
    @Nullable private static Loop rumble, outside;

    private Daylight() {}

    public static void on(AnnexEndPayload p) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        switch (p.step()) {
            case PRESS -> {
                left = -1;
                Pressed.begin();
            }
            case COUNT -> {
                if (left < 0) begun = 0;
                left = p.value();
                heard = 0;
            }
            case QUAKE -> shock = Math.max(shock, p.value() / 100f);
            case BLAST -> {
                left = -1;
                blast = 0;
                reaches = p.value();
                shock = 1.2f;
            }
            case OVER -> {
                left = -1;
                Pressed.end();
            }
            case FREE, CARRIER -> {
                scene = p.step();
                age = 0;
                left = blast = -1;
                yaw = player.getYRot();
                pitch = player.getXRot();
                open = view(player);
                if (mc.screen instanceof AbstractContainerScreen<?>) player.closeContainer();
            }
        }
    }

    /** The way to look: as far as can be seen, towards the morning sun if that is as good, without turning round more than is needed. */
    private static float view(LocalPlayer player) {
        float best = 0, most = -1e9f;
        Vec3 eye = player.getEyePosition();
        for (int i = -8; i < 8; i++) {
            float turn = i * 22.5f;
            Vec3 ahead = Vec3.directionFromRotation(-3, player.getYRot() + turn);
            float far = (float) player.level().clip(new ClipContext(eye, eye.add(ahead.scale(72)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getLocation().distanceTo(eye);
            float score = far + 12 * (float) ahead.x - Math.abs(turn) * 0.09f;
            if (score > most) {
                most = score;
                best = turn;
            }
        }
        return player.getYRot() + best;
    }

    static boolean playing() {
        return scene != null;
    }

    private static int length() {
        return scene == Step.CARRIER ? Escape.CARRIER : Escape.FREE;
    }

    private static float ramp(float t, float a, float b) {
        return CureRenderer.ramp(t, a, b);
    }

    private static void play(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            left = blast = -1;
            scene = null;
            shock = 0;
            rumble = outside = null; // the game has stopped them
            return;
        }
        if (mc.isPaused()) return;
        shockOld = shock;
        shock *= 0.93f;
        begun++;
        boolean below = Lift.below(mc.level);
        if (left >= 0) {
            left = Math.max(0, left - 1);
            if (++heard > 60 || !below || !mc.player.isAlive()) left = -1;
        }
        if (blast >= 0 && ++blast > 400) blast = -1;
        if (blast >= 0 && reaches > 0 && !below && blast > reaches) blast = -1; // they are awake somewhere else
        if (left >= 0) {
            rumble = keep(rumble, ModSounds.ANNEX_RUMBLE.get(), () -> left >= 0 ? 0.35f + 0.65f * (1 - ramp(left, 0, 1600)) : blast >= 0 && blast < 90 ? 1 : 0);
        }
        if (scene == null) return;
        if (++age >= length() || !mc.player.isAlive()) {
            mc.player.setYRot(openYaw(age));
            mc.player.setXRot(0);
            scene = null;
            return;
        }
        outside = keep(outside, ModSounds.ANNEX_OUTSIDE.get(), () -> scene == null ? 0 : scene == Step.FREE ? 0.8f * (1 - ramp(age, Escape.FREE - 30, Escape.FREE)) : 0.8f * (1 - 0.7f * ramp(age, DOUBT, CREEP)) * (1 - ramp(age, FAIL, BLACK)));
        if (scene != Step.CARRIER) return;
        for (int at : BEATS) if (age == at) play(ModSounds.HEARTBEAT.get(), at < FAIL ? 0.5f + 0.5f * ramp(age, DOUBT, FULL) : 1 - 0.7f * ramp(age, GROUND, BLACK), at < GROUND ? 1 : 0.9f);
        if (age == CREEP - 4 || age == CREEP + 58) play(ModSounds.ANNEX_TURNING.get(), age < FULL - 60 ? 0.8f : 1, age < FULL - 60 ? 1 : 0.86f);
        if (age == FAIL - 4) play(ModSounds.ENDING_GASP.get(), 0.7f, 1);
        if (age == KNEES || age == GROUND) {
            play(ModSounds.ENDING_THUD.get(), age == KNEES ? 0.6f : 1, age == KNEES ? 1.1f : 0.9f);
            shock = age == KNEES ? 0.35f : 0.7f;
        }
        if (age == GROUND + 16) play(ModSounds.ENDING_BREATH.get(), 0.7f, 0.9f);
    }

    /** The heart: faster and faster, and once they lie there slower, until the last of it. */
    private static final int[] BEATS = {DOUBT, 80, 97, 113, 128, 142, 155, 167, 178, 188, 197, 206, 215, 224, 233, 242, 252, 264, 279, 297, 320};

    private static float openYaw(float t) {
        return Mth.rotLerp(ramp(t, 4, 78), yaw, open);
    }

    private static Loop keep(@Nullable Loop now, SoundEvent sound, java.util.function.Supplier<Float> volume) {
        Minecraft mc = Minecraft.getInstance();
        if (now != null && (mc.getSoundManager().isActive(now) || mc.player.tickCount % 5 != 0)) return now; // the game stops them all when the world changes
        if (volume.get() <= 0) return now;
        Loop next = new Loop(sound, volume);
        mc.getSoundManager().play(next);
        return next;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final java.util.function.Supplier<Float> want;

        Loop(SoundEvent sound, java.util.function.Supplier<Float> want) {
            super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.want = want;
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.02f;
        }

        @Override
        public void tick() {
            float to = want.get();
            volume += (to - volume) * 0.12f;
            if (to <= 0 && volume < 0.01f) stop();
        }
    }

    // ------------------------------------------------------------------ what they can do meanwhile: nothing

    static void onInput(MovementInputUpdateEvent event) {
        if (!playing()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!playing()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onScreen(ScreenEvent.Opening event) {
        if (playing() && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ the view

    public static void camera(Entity entity, float partial, Camera now, Torn.Turn turn) {
        if (!playing() || entity != Minecraft.getInstance().player) return;
        float t = age + partial, breath = Mth.sin(t * 0.09f);
        float up = Mth.lerp(ramp(t, 4, 60), pitch, 16) - 22 * ramp(t, 48, 96); // the ground first, and then the sky
        if (scene == Step.CARRIER) {
            up += 11 * ramp(t, DOUBT, RAISE + 14);
            float fear = ramp(t, CREEP, FULL);
            breath = breath * (1 + fear) + fear * 0.5f * Mth.sin(t * 0.55f);
        }
        float roll = 0, low = 0;
        if (scene == Step.CARRIER) { // the legs go, they stay up on their knees for a moment, and then they go over to the side
            float fall = ramp(t, FAIL, KNEES), tip = ramp(t, TIP, GROUND), up2 = ramp(t, WAKE - 6, WAKE - 5);
            fall *= fall;
            tip *= tip;
            float eye = entity.getEyeHeight();
            low = (Mth.lerp(tip, 0.78f * fall, eye - 0.24f) + 0.05f * fall * (1 - tip) * Mth.sin((t - KNEES) * 0.2f)) * (1 - up2);
            up = Mth.lerp(up2, Mth.lerp(tip, up + 22 * fall, -4), 14 * (1 - ramp(t, WAKE, Escape.CARRIER)));
            roll = (5 * fall * Mth.sin((t - FAIL) * 0.11f) * (1 - tip) + 76 * tip) * (1 - up2);
            if (leftHanded()) roll = -roll;
            breath *= 1 - ramp(t, GROUND + 40, BLACK);
        }
        turn.to(now.getPosition().add(0, 0.012 * breath - low, 0), openYaw(t), up + 0.5f * breath, roll);
    }

    private static boolean leftHanded() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getMainArm() != HumanoidArm.RIGHT;
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!ClientConfig.SHAKE.get() || Minecraft.getInstance().player == null) return;
        float partial = (float) event.getPartialTick(), t = Minecraft.getInstance().player.tickCount + partial, k = Mth.lerp(partial, shockOld, shock);
        if (left >= 0) k += 0.05f + 0.10f * (1 - ramp(left, 0, 1200)); // it never quite stops
        if (blast >= 0 && reaches > 0) k += 1.3f * ramp(blast + partial, 0, reaches);
        if (k < 0.01f) return;
        event.setPitch(event.getPitch() + k * (Mth.sin(t * 2.3f) * 1.3f + Mth.sin(t * 3.7f + 1) * 0.8f));
        event.setRoll(event.getRoll() + k * (Mth.sin(t * 1.7f + 2) * 1.6f + Mth.sin(t * 4.1f) * 0.5f));
        event.setYaw(event.getYaw() + k * Mth.sin(t * 2.9f + 3) * 0.8f);
    }

    // ------------------------------------------------------------------ the hand

    private static Vector3f v(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    private static Vector3f wrist(float t) {
        if (t >= TIP) return v(0.27, -0.03, -0.62).add(0, -0.8f * (1 - ramp(t, TIP + 4, GROUND)) + 0.006f * (float) Math.exp(-(t - GROUND) * 0.03f) * Mth.sin(t * 1.9f), 0); // it lies there in front of them
        float in = ramp(t, RAISE, RAISE + 22) * (1 - ramp(t, FAIL - 2, FAIL + 12)), fear = ramp(t, CREEP + 10, FULL);
        return v(-0.01, -0.055, -0.66).add(v(-0.28, -0.85, 0.16).mul(1 - in)).add(0.005f * fear * Mth.sin(t * 2.7f), 0.005f * fear * Mth.sin(t * 3.3f + 1) + 0.006f * Mth.sin(t * 0.13f), 0);
    }

    private static Vector3f elbow(float t) {
        if (t >= TIP) return v(0.38, -0.85 - 0.8f * (1 - ramp(t, TIP + 4, GROUND)), -0.42);
        return v(-0.28, -0.84, -0.38).add(v(-0.20, -0.55, 0.10).mul(1 - ramp(t, RAISE, RAISE + 22) * (1 - ramp(t, FAIL - 2, FAIL + 12))));
    }

    /** It is turned to see both sides of it: first the palm, then the back. */
    private static Vector3f side(float t) {
        if (t >= TIP) return v(-0.55, 0.1, 1);
        return v(-0.35, 0.30, 1).lerp(v(0.42, 0.26, 1), ramp(t, CREEP + 20, FULL - 24));
    }

    static void onHand(RenderHandEvent event) {
        if (!playing()) return;
        event.setCanceled(true);
        LocalPlayer player = Minecraft.getInstance().player;
        float t = age + event.getPartialTick();
        if (scene != Step.CARRIER || t < RAISE || t > BLACK + 2 || t > FAIL + 14 && t < TIP || event.getHand() != InteractionHand.MAIN_HAND || player == null) return;
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        if (!right) poses.scale(-1, 1, 1);
        CureRenderer.Hands hands = new CureRenderer.Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), right);
        Vector3f wrist = wrist(t), elbow = elbow(t), side = side(t);
        float grown = 1.5f + ramp(t, CREEP, FULL) * (FRAMES - 2.5f);
        int frame = Mth.clamp(Mth.floor(grown), -1, FRAMES - 1);
        hands.turning(wrist, elbow, side, frame < 0 ? null : SKIN[frame], frame + 1 < FRAMES && grown > -1 ? SKIN[frame + 1] : null, grown - frame);
        poses.popPose();
    }

    // ------------------------------------------------------------------ over the picture

    private static float partial(DeltaTracker delta) {
        return delta.getGameTimeDeltaPartialTick(false);
    }

    private static int see(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
    }

    /** While it runs: how long is left, and nothing else. The klaxons lead the way: facility/Klaxons.java. */
    static void race(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || playing()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = partial(delta);
        if (blast >= 0) {
            float t = blast + partial;
            if (reaches > 0) g.fill(0, 0, w, h, see(0xFFF1DC, 0.35f * (float) Math.exp(-t * 0.2f) + ramp(t, reaches * 0.35f, reaches * 0.95f)));
            else g.fill(0, 0, w, h, see(0xFFC890, 0.55f * (float) Math.exp(-t * 0.12f)));
        }
        if (left < 0 || mc.options.hideGui) return;
        float t = begun + partial, in = ramp(t, 0, 8), last = 1 - ramp(left, 500, 640), beat = 0.5f + 0.5f * Mth.cos(left * Mth.TWO_PI / 20);
        int seconds = Mth.ceil(left / 20f), rgb = PromptHud.mixed(PromptHud.BONE, PromptHud.RED, last * (0.55f + 0.45f * beat));
        PromptHud.write(g, String.format("%d:%02d", seconds / 60, seconds % 60), w / 2f, 20, 2.3f + 0.25f * last * beat, rgb, in);
    }

    static void onGui(RenderGuiEvent.Pre event) {
        if (!playing() || LastMoments.dying()) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        float t = age + partial(event.getPartialTick()), end = length();
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.095f * ramp(t, 0, 14) * (1 - ramp(t, end - 16, end)));
        float glare = ramp(t, 0, 9) * (1 - ramp(t, 12, 74)); // after all that dark
        if (glare > 0.01f) g.fill(0, 0, w, h, see(0xFFF8E8, glare * 0.96f));
        if (scene == Step.CARRIER) { // it closes in, the eyes fall shut and open again, and then they do not
            float dark = t < GROUND ? 0.30f * ramp(t, FULL, KNEES) + 0.6f * ramp(t, GROUND - 5, GROUND) : t < BLACK ? 0.30f + 0.6f * (1 - ramp(t, GROUND, GROUND + 14)) + 0.55f * ramp(t, 290, 298) * (1 - ramp(t, 298, 310)) + 0.7f * ramp(t, 314, BLACK) : 1 - ramp(t, WAKE, end);
            g.fill(0, 0, w, h, see(0x000000, dark));
        }
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        g.flush();
    }
}
