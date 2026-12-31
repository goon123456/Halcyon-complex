package com.halcyon.client;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Inkhound.State;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Viper;
import com.halcyon.hunt.Scent;
import com.halcyon.hunt.Venom;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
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
    private static float inside, insideOld, wrapped, wrappedOld;
    private static int muffled;
    private static int beat, whisper = 300;
    private static float pulse, ringing, ringingOld;
    private static int pulseAge = 100;
    private static float venom, venomOld, scent, scentOld;

    private Senses() {}

    public static void infection(float level) {
        infection = level;
    }

    /** What the server last said, for things that only work on the ill. */
    public static boolean infected() {
        return infection > 0;
    }

    /** From the server while an Echo is about: your own heart, which it can hear, and a screech that has just hit you. */
    public static void hearing(float rate, float ring) {
        pulse = rate;
        pulseAge = 0;
        if (ring <= 0) return;
        ringing = Math.max(ringing, ring);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.ECHO_RINGING.get(), 1f, 1f));
    }

    /** 0 to 1: how much of the world is drowned out. */
    public static float ringing(float partial) {
        return Mth.lerp(partial, ringingOld, ringing);
    }

    /** 0 to 1: how much of the Viper's venom is at work. */
    public static float venom(float partial) {
        return Mth.lerp(partial, venomOld, venom) * (LastMoments.outside() ? 0 : LastMoments.dying() ? 0.35f : 1);
    }

    /** 0 to 1: how much of what the Rosemaw breathes out the player has breathed in. */
    public static float scent(float partial) {
        return Mth.lerp(partial, scentOld, scent);
    }

    private static void ear(Minecraft mc) {
        ringingOld = ringing;
        if (ringing <= 0) return;
        ringing = Math.max(0, ringing - 0.0085f);
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, mc.options.getSoundSourceVolume(SoundSource.MASTER) * (1 - 0.6f * Math.min(1, ringing * 2)));
    }

    public static void gore(float amount) {
        gore = Math.min(0.62f, gore + amount);
    }

    public static void pinned(int hound) {
        LocalPlayer player = Minecraft.getInstance().player;
        pin = hound;
        if (player != null) player.setForcedPose(holder() instanceof Inkhound ? Pose.SWIMMING : null);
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

    /** 0 to 1: how far the player is inside a Seeper. */
    public static float inside(float partial) {
        return Mth.lerp(partial, insideOld, inside);
    }

    /** 0 to 1: how far a Moth's wings have closed around the player. */
    public static float wrapped(float partial) {
        return Mth.lerp(partial, wrappedOld, wrapped);
    }

    static boolean heldBy(LivingEntity creature) {
        return pin >= 0 && creature.getId() == pin;
    }

    /** Something has them down, or in its arms. */
    static boolean held() {
        return holder() != null;
    }

    private static LivingEntity holder() {
        Minecraft mc = Minecraft.getInstance();
        return pin >= 0 && mc.level != null && mc.level.getEntity(pin) instanceof LivingEntity h && h.isAlive() && (h instanceof Inkhound || h instanceof Seeper || h instanceof Moth || h instanceof Viper || h instanceof Rosemaw) ? h : null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            infection = infectionShown = infectionOld = threat = gore = goreOld = inside = insideOld = wrapped = wrappedOld = venom = venomOld = scent = scentOld = 0;
            if (ringing > 0) { // put the volume back
                ringing = 0.001f;
                ear(mc);
            }
            ringing = ringingOld = 0;
            pulseAge = 100;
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
        else if (LastMoments.outside()) gore = goreOld = 0;
        else if (Torn.dying() || LastMoments.dying()) gore = Math.max(0.16f, gore - 0.03f); // enough of it runs off to see what happened

        venomOld = venom;
        venom += (Venom.doses(player) / (float) Venom.FULL - venom) * 0.025f;
        scentOld = scent;
        scent += (Scent.depth(player) / (float) Scent.FULL - scent) * 0.03f;

        float near = 0;
        for (Inkhound h : mc.level.getEntitiesOfClass(Inkhound.class, player.getBoundingBox().inflate(40))) {
            State s = h.state();
            if (!h.isAlive() || s == State.ROAM) continue;
            near = Math.max(near, (float) (1 - h.distanceTo(player) / 40) * (s.ordinal() >= State.SCREAM.ordinal() ? 1f : 0.55f));
        }
        for (Seeper s : mc.level.getEntitiesOfClass(Seeper.class, player.getBoundingBox().inflate(24)))
            if (s.isAlive() && s.state().ordinal() >= Seeper.State.PURSUE.ordinal()) near = Math.max(near, 1 - s.distanceTo(player) / 24);
        for (Moth m : mc.level.getEntitiesOfClass(Moth.class, player.getBoundingBox().inflate(16))) // you hardly notice it until it is close
            if (m.isAlive() && m.state().ordinal() >= Moth.State.STALK.ordinal()) near = Math.max(near, 0.6f * (1 - m.distanceTo(player) / 16));
        for (Echo e : mc.level.getEntitiesOfClass(Echo.class, player.getBoundingBox().inflate(28)))
            if (e.isAlive() && e.state().ordinal() >= Echo.State.CHASE.ordinal()) near = Math.max(near, 1 - e.distanceTo(player) / 30);
        for (Viper v : mc.level.getEntitiesOfClass(Viper.class, player.getBoundingBox().inflate(20))) // coiled or waiting, it gives nothing away
            if (v.isAlive() && v.state().ordinal() >= Viper.State.REAR.ordinal()) near = Math.max(near, 1 - v.distanceTo(player) / 24);
        for (Rosemaw r : mc.level.getEntitiesOfClass(Rosemaw.class, player.getBoundingBox().inflate(14))) // hidden, only its voice gives it away
            if (r.isAlive() && r.isOpen()) near = Math.max(near, 0.8f * (1 - r.distanceTo(player) / 16));
        for (Butcher b : mc.level.getEntitiesOfClass(Butcher.class, player.getBoundingBox().inflate(32))) // being watched is felt too, a little
            if (b.isAlive() && b.state().ordinal() >= Butcher.State.WATCH.ordinal() && !b.hidden()) // nothing warns of one that is only a cow
                near = Math.max(near, (b.state().ordinal() >= Butcher.State.CHASE.ordinal() ? 1 : 0.45f) * (1 - b.distanceTo(player) / 34));
        for (Swallower s : mc.level.getEntitiesOfClass(Swallower.class, player.getBoundingBox().inflate(32)))
            if (s.isAlive() && s.state().ordinal() >= Swallower.State.HUNT.ordinal()) near = Math.max(near, 1 - s.distanceTo(player) / 34);
        threat += (near - threat) * 0.05f;

        LivingEntity h = holder();
        if (pin >= 0 && (h == null || !player.isAlive())) {
            pinned(-1);
            h = null;
        }
        insideOld = inside;
        inside += ((h instanceof Seeper || LastMoments.inGel() ? 1 : 0) - inside) * 0.3f;
        if (LastMoments.outside()) inside = insideOld = 0;
        if (h instanceof Seeper) {
            if (--muffled <= 0) {
                muffled = 68;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.SEEPER_INSIDE.get(), 1f, 1f));
            }
        } else if (h instanceof Moth) {
            if (--muffled <= 0) {
                muffled = 72;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.MOTH_INSIDE.get(), 1f, 1f));
            }
            Vec3 eye = player.getEyePosition();
            for (int i = 0; i < 3; i++) mc.level.addParticle(ModParticles.MOTE.get(), eye.x + (RANDOM.nextFloat() - 0.5) * 1.2, eye.y + RANDOM.nextFloat() * 0.8 - 0.1, eye.z + (RANDOM.nextFloat() - 0.5) * 1.2, 0, -0.004, 0);
        } else if (h instanceof Rosemaw) {
            if (--muffled <= 0) {
                muffled = 72;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.ROSEMAW_INSIDE.get(), 1f, 1f));
            }
        } else muffled = 0;
        wrappedOld = wrapped;
        wrapped += ((h instanceof Moth ? 1 : 0) - wrapped) * 0.18f;
        if (h instanceof Moth) { // it lifts your face to its own
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(0.25)).add(0, 1.72, 0).subtract(player.getEyePosition());
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * 0.2f);
            player.setXRot(Mth.lerp(0.2f, player.getXRot(), -4f));
        }
        if (h instanceof Seeper) { // it turns you towards the one who was here first, but you can fight it
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(0.5)).add(0, 1.4, 0).subtract(player.getEyePosition());
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * 0.14f);
            player.setXRot(Mth.lerp(0.14f, player.getXRot(), 14f));
        }
        if (h instanceof Rosemaw) { // straight into it
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(0.30)).add(0, 1.60, 0).subtract(player.getEyePosition());
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * 0.25f);
            player.setXRot(Mth.lerp(0.25f, player.getXRot(), 2f));
        }
        if (h instanceof Viper v) { // face to face
            boolean end = v.state() == Viper.State.SQUEEZE;
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(end ? 0 : 0.5)).add(0, end ? 1.72 : 1.5, 0).subtract(player.getEyePosition());
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * 0.3f);
            player.setXRot(Mth.lerp(0.3f, player.getXRot(), (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG)));
        }
        if (player.getVehicle() instanceof Butcher b && b.state() == Butcher.State.HOLD) { // it holds you up to look at you
            Vec3 to = b.headAt().subtract(player.getEyePosition());
            player.setYRot(player.getYRot() + Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f - player.getYRot()) * 0.25f);
            player.setXRot(Mth.lerp(0.25f, player.getXRot(), Mth.clamp((float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG), -15, 15)));
        }
        if (h instanceof Inkhound) { // you can only look at it
            Vec3 to = h.position().add(Vec3.directionFromRotation(0, h.yBodyRot).scale(1.0)).add(0, 0.8, 0).subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.45f);
            player.setXRot(Mth.lerp(0.45f, player.getXRot(), Mth.clamp(pitch, -70, 40)));
        }

        float level = Math.max(infection, threat * 0.8f);
        ear(mc);
        if (++pulseAge < 25) { // it is listening for this, so you had better hear it too
            if (--beat <= 0) {
                beat = (int) Mth.lerp(pulse, 27, 8);
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.HEARTBEAT.get(), 0.92f + pulse * 0.2f, 0.30f + pulse * 0.6f));
            }
        } else if (level > 0.35f && --beat <= 0) {
            beat = (int) Mth.lerp(level, 34, 15);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.HEARTBEAT.get(), 0.9f + level * 0.2f, 0.25f + level * 0.5f));
        }
        if (infection > 0.25f && --whisper <= 0) {
            whisper = (int) Mth.lerp(infection, 700, 200) + RANDOM.nextInt(300);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.WHISPER.get(), 0.9f + RANDOM.nextFloat() * 0.15f, 0.25f + infection * 0.5f));
        }
    }

    static void onInput(MovementInputUpdateEvent event) {
        LivingEntity holder = holder();
        var in = event.getInput();
        if (holder == null) return;
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!ClientConfig.SHAKE.get() || LastMoments.outside()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        float t = player.tickCount + (float) event.getPartialTick(), partial = (float) event.getPartialTick();
        float sway = infectionShown(partial) * 2.2f + venom(partial) * 3.4f, shake = goreShown(partial) * 2.4f + ringing(partial) * ringing(partial) * 2.6f + (player.getVehicle() instanceof Echo || player.getVehicle() instanceof Butcher || player.getVehicle() instanceof Swallower ? 0.8f : 0) + (holder() instanceof Viper ? 0.7f : 0) + (holder() instanceof Inkhound ? 2.2f : 0);
        event.setRoll(event.getRoll() + Mth.sin(t * 0.045f) * sway * 1.6f + Mth.sin(t * 0.11f) * inside(partial) * 7 + Mth.sin(t * 2.1f) * shake + (holder() instanceof Inkhound ? 11 : 0));
        event.setPitch(event.getPitch() + Mth.sin(t * 0.06f) * sway * 0.4f + Mth.sin(t * 2.7f + 1) * shake * 0.5f);
        event.setYaw(event.getYaw() + Mth.sin(t * 2.3f + 2) * shake * 0.5f);
    }
}
