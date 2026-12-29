package com.halcyon.client;

import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Inkhound.State;
import com.halcyon.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** What the player feels: fear, infection, blood in the eyes, and being held down. */
public final class Senses {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float infection, infectionShown, infectionOld;
    private static float threat, gore, goreOld;
    private static int pin = -1;
    private static int beat, whisper = 300;

    private Senses() {}

    public static void infection(float level) {
        infection = level;
    }

    public static void gore(float amount) {
        gore = Math.min(0.62f, gore + amount);
    }

    public static void pinned(int hound) {
        LocalPlayer player = Minecraft.getInstance().player;
        pin = hound;
        if (player != null) player.setForcedPose(hound < 0 ? null : Pose.SWIMMING);
    }

    public static float infectionShown(float partial) {
        return Mth.lerp(partial, infectionOld, infectionShown);
    }

    public static float goreShown(float partial) {
        return Mth.lerp(partial, goreOld, gore);
    }

    /** 0 to 1: how close a hunting hound is. */
    public static float threat() {
        return threat;
    }

    private static Inkhound holder() {
        Minecraft mc = Minecraft.getInstance();
        return pin >= 0 && mc.level != null && mc.level.getEntity(pin) instanceof Inkhound h && h.isAlive() ? h : null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            infection = infectionShown = infectionOld = threat = gore = goreOld = 0;
            pin = -1;
            Gloom.reset();
            return;
        }
        if (mc.isPaused()) return;
        Gloom.tick(player, mc.level);
        infectionOld = infectionShown;
        infectionShown += (infection - infectionShown) * 0.03f;
        goreOld = gore;
        if (player.isAlive()) gore = Math.max(0, gore - 0.008f);

        float near = 0;
        for (Inkhound h : mc.level.getEntitiesOfClass(Inkhound.class, player.getBoundingBox().inflate(40))) {
            State s = h.state();
            if (!h.isAlive() || s == State.ROAM) continue;
            near = Math.max(near, (float) (1 - h.distanceTo(player) / 40) * (s.ordinal() >= State.SCREAM.ordinal() ? 1f : 0.55f));
        }
        threat += (near - threat) * 0.05f;

        Inkhound h = holder();
        if (pin >= 0 && (h == null || !player.isAlive())) {
            pinned(-1);
            h = null;
        }
        if (h != null) { // you can only look at it
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(1.0)).add(0, 0.8, 0).subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.45f);
            player.setXRot(Mth.lerp(0.45f, player.getXRot(), Mth.clamp(pitch, -70, 40)));
        }

        float level = Math.max(infection, threat * 0.8f);
        if (level > 0.35f && --beat <= 0) {
            beat = (int) Mth.lerp(level, 34, 15);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.HEARTBEAT.get(), 0.9f + level * 0.2f, 0.25f + level * 0.5f));
        }
        if (infection > 0.25f && --whisper <= 0) {
            whisper = (int) Mth.lerp(infection, 700, 200) + RANDOM.nextInt(300);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.WHISPER.get(), 0.9f + RANDOM.nextFloat() * 0.15f, 0.25f + infection * 0.5f));
        }
    }

    static void onInput(MovementInputUpdateEvent event) {
        if (holder() == null) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!ClientConfig.SHAKE.get()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        float t = player.tickCount + (float) event.getPartialTick(), partial = (float) event.getPartialTick();
        float sway = infectionShown(partial) * 2.2f, shake = goreShown(partial) * 2.4f + (holder() != null ? 2.2f : 0);
        event.setRoll(event.getRoll() + Mth.sin(t * 0.045f) * sway * 1.6f + Mth.sin(t * 2.1f) * shake + (holder() != null ? 11 : 0));
        event.setPitch(event.getPitch() + Mth.sin(t * 0.06f) * sway * 0.4f + Mth.sin(t * 2.7f + 1) * shake * 0.5f);
        event.setYaw(event.getYaw() + Mth.sin(t * 2.3f + 2) * shake * 0.5f);
    }
}
