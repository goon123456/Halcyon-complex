package com.halcyon.infection;

import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import com.tacz.guns.api.event.common.GunShootEvent;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What the infection does to somebody on the way to the end: they cough, then there is blood in it, then they throw up, and then
 * what they throw up is themselves. Everyone near is told which one it is and when it began, and works the rest out from that:
 * client/Sickness.java has the pictures, for whoever it happens to and for whoever is watching.
 */
public final class Fits {
    public enum Fit {
        NONE(0, 0),
        /** Into the hand, three times. */
        COUGH(34, 0.12f),
        /** The same, for longer, and then they look at the hand. */
        COUGH_BLOOD(80, 0.32f),
        /** Bent double. */
        VOMIT(92, 0.52f),
        /** On their knees. */
        VOMIT_BLOOD(130, 0.72f);

        public final int length;
        /** How ill they have to be. */
        /** How ill somebody has to be. The first is Infection.HOLD. */
        public final float from;

        Fit(int length, float from) {
            this.length = length;
            this.from = from;
        }

        public boolean heavy() {
            return this == VOMIT || this == VOMIT_BLOOD;
        }

        public boolean bloody() {
            return this == COUGH_BLOOD || this == VOMIT_BLOOD;
        }
    }

    /** When each cough comes. */
    private static final int[] COUGHS = {7, 14, 22}, WET_COUGHS = {8, 15, 21, 30};
    /** COUGH_BLOOD: the hand comes away from the mouth, and goes down again. */
    public static final int AWAY = 37, LOWER = 68;
    /** When it comes up, first and last tick, twice each. */
    private static final int[][] SURGES = {{24, 42}, {54, 66}}, BLOOD_SURGES = {{22, 46}, {58, 84}};
    /** VOMIT_BLOOD: when something solid comes with it. */
    private static final int[] PIECES = {26, 31, 37, 43, 60, 64, 69, 74, 80};

    /** When the next one is due, by the player's own clock, and the worst they have had. */
    private static final class Course {
        int next = 100;
        Fit worst = Fit.NONE;
    }

    private static final Map<Player, Course> COURSES = new WeakHashMap<>();

    private Fits() {}

    public static int[] coughs(Fit fit) {
        return fit == Fit.COUGH ? COUGHS : fit == Fit.COUGH_BLOOD ? WET_COUGHS : new int[0];
    }

    public static int[][] surges(Fit fit) {
        return fit == Fit.VOMIT ? SURGES : fit == Fit.VOMIT_BLOOD ? BLOOD_SURGES : new int[0][];
    }

    public static int[] pieces(Fit fit) {
        return fit == Fit.VOMIT_BLOOD ? PIECES : new int[0];
    }

    // ------------------------------------------------------------------ which, and how far

    public static Fit fit(Player player) {
        long v = player.getData(ModAttachments.FIT);
        int kind = (int) (v & 7);
        long age = player.level().getGameTime() - (v >> 3);
        return kind == 0 || kind >= Fit.values().length || age < -40 || age > Fit.values()[kind].length ? Fit.NONE : Fit.values()[kind];
    }

    /** Ticks since it began. */
    public static float time(Player player, float partial) {
        return Math.max(0, player.level().getGameTime() - (player.getData(ModAttachments.FIT) >> 3) + partial);
    }

    public static void begin(ServerPlayer player, Fit fit) {
        player.setData(ModAttachments.FIT, player.level().getGameTime() << 3 | fit.ordinal());
        if (fit.heavy()) {
            player.setSprinting(false);
            player.stopUsingItem();
        }
    }

    public static void stop(ServerPlayer player) {
        COURSES.remove(player);
        if (player.getData(ModAttachments.FIT) != 0) player.setData(ModAttachments.FIT, 0L);
    }

    /** The worst that somebody this ill gets. */
    public static Fit stage(float level) {
        Fit worst = Fit.NONE;
        for (Fit f : Fit.values()) if (f != Fit.NONE && level >= f.from) worst = f;
        return worst;
    }

    // ------------------------------------------------------------------ on the server

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Fit now = fit(player);
        if (!player.isAlive()) return;
        if (com.halcyon.lift.Escape.watching(player)) {
            if (!com.halcyon.lift.Escape.coughs(player)) stop(player);
            else if (now != Fit.NONE) act(player, now, (int) time(player, 0));
            return;
        }
        if (now != Fit.NONE) {
            if (now.heavy() && player.isPassenger()) player.setData(ModAttachments.FIT, 0L); // something has them now
            else act(player, now, (int) time(player, 0));
            return;
        }
        float level = Infection.get(player);
        if (level <= 0 || Infection.immune(player) || com.halcyon.hunt.Down.is(player)) {
            COURSES.remove(player);
            return;
        }
        Course course = COURSES.computeIfAbsent(player, p -> {
            Course c = new Course();
            c.next = p.tickCount + 100;
            return c;
        });
        Fit worst = stage(level);
        if (worst.ordinal() > course.worst.ordinal()) course.next = Math.min(course.next, player.tickCount + 60); // the first of a new kind does not wait
        if (worst.ordinal() < course.worst.ordinal()) course.worst = worst;
        if (worst == Fit.NONE || player.tickCount < course.next) return;
        RandomSource random = player.getRandom();
        Fit pick = worst.ordinal() > course.worst.ordinal() ? worst : random.nextFloat() < 0.55f ? worst : Fit.values()[Math.max(1, worst.ordinal() - 1 - random.nextInt(2))];
        if (!free(player, pick)) {
            course.next = player.tickCount + 50;
            return;
        }
        course.worst = worst;
        begin(player, pick);
        course.next = player.tickCount + pick.length + Mth.lerpInt(level, 620, 380) + random.nextInt(400);
    }

    /** Nobody is made to stop in the middle of being hunted: it waits until there is a moment. Coughing it does not wait for. */
    private static boolean free(ServerPlayer player, Fit fit) {
        if (player.isSleeping() || player.isUsingItem() || player.isUnderWater() || player.isFallFlying() || player.isPassenger() || player.isSwimming() || player.isVisuallyCrawling() || !Prompts.free(player)) return false;
        if (!fit.heavy()) return true;
        return player.onGround() && !(player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < 160);
    }

    private static void act(ServerPlayer player, Fit fit, int t) {
        for (int c : coughs(fit)) if (t == c) {
            sound(player, fit == Fit.COUGH ? ModSounds.FIT_COUGH.get() : ModSounds.FIT_COUGH_WET.get(), 0.9f);
            Noise.emit(player.serverLevel(), player.position(), 12, player);
        }
        if (fit == Fit.COUGH_BLOOD && t == WET_COUGHS[3]) PacketDistributor.sendToPlayer(player, new GorePayload(0.10f));
        if (fit.heavy() && t == 10) sound(player, ModSounds.FIT_RETCH.get(), 1);
        int[][] surges = surges(fit);
        for (int i = 0; i < surges.length; i++) if (t == surges[i][0] - 2) {
            sound(player, fit == Fit.VOMIT ? ModSounds.FIT_VOMIT.get() : ModSounds.FIT_VOMIT_BLOOD.get(), 1.2f);
            Noise.emit(player.serverLevel(), player.position(), 18, player);
            if (fit == Fit.VOMIT_BLOOD) PacketDistributor.sendToPlayer(player, new GorePayload(0.16f));
        }
        if (fit == Fit.VOMIT_BLOOD && t == 94) sound(player, ModSounds.FIT_RETCH.get(), 0.8f);
        if (fit.heavy() && t == surges[0][0]) player.causeFoodExhaustion(4); // it was their dinner
        if (fit.heavy() && t < fit.length - 20 && player.onGround()) player.setSprinting(false);
    }

    private static void sound(Player player, SoundEvent sound, float volume) {
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, 0.95f + player.getRandom().nextFloat() * 0.1f);
    }

    /** Nobody can shoot while that is going on. */
    public static void onShoot(GunShootEvent event) {
        if (event.getShooter() instanceof Player p && fit(p).heavy() && time(p, 0) < fit(p).length - 16) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ where their face is, for the camera, the pictures and what comes out

    /** 0 to 1: how far down they are. */
    public static float down(Fit fit, float t) {
        return switch (fit) {
            case NONE -> 0;
            case COUGH -> ramp(t, 1, 8) * (1 - ramp(t, 24, 34));
            case COUGH_BLOOD -> ramp(t, 1, 10) * (1 - ramp(t, 66, 80));
            case VOMIT -> ramp(t, 3, 16) * (1 - ramp(t, 72, 92));
            case VOMIT_BLOOD -> ramp(t, 3, 18) * (1 - ramp(t, 104, 130));
        };
    }

    /** 0 to 1: how hard it is coming, or being coughed, at this moment. */
    public static float heave(Fit fit, float t) {
        float k = 0;
        for (int c : coughs(fit)) k = Math.max(k, ramp(t, c - 2, c) * (1 - ramp(t, c + 1, c + 6)));
        for (int[] s : surges(fit)) k = Math.max(k, ramp(t, s[0] - 6, s[0]) * (1 - ramp(t, s[1], s[1] + 6)));
        if (fit.heavy()) k = Math.max(k, 0.7f * ramp(t, 9, 13) * (1 - ramp(t, 14, 19)));
        if (fit == Fit.VOMIT_BLOOD) k = Math.max(k, 0.6f * ramp(t, 92, 96) * (1 - ramp(t, 98, 104)));
        return k;
    }

    /** From where their eyes would be to where they are: ahead, and up. */
    public static Vec3 leans(Fit fit, float t, float yaw) {
        float k = down(fit, t), ahead = fit == Fit.VOMIT ? 0.46f : fit == Fit.VOMIT_BLOOD ? 0.56f : 0.05f, low = fit == Fit.VOMIT ? 0.52f : fit == Fit.VOMIT_BLOOD ? 0.86f : 0.04f, h = heave(fit, t);
        return Vec3.directionFromRotation(0, yaw).scale(ahead * k + 0.05 * h * (fit.heavy() ? 1 : 0.3)).add(0, -low * k - 0.05 * h * (fit.heavy() ? 1 : 0.4), 0);
    }

    /** Which way they face then, in degrees down. */
    public static float pitch(Fit fit, float t, float own) {
        float to = switch (fit) {
            case NONE -> own;
            case COUGH -> Math.max(own, 22);
            case COUGH_BLOOD -> Mth.lerp(ramp(t, AWAY - 2, AWAY + 8), 34, 42);
            case VOMIT -> 58;
            case VOMIT_BLOOD -> 62;
        };
        return Mth.lerp(down(fit, t), own, to) + heave(fit, t) * (fit.heavy() ? 7 : 5);
    }

    public static float ramp(float t, float a, float b) {
        t = Mth.clamp((t - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
