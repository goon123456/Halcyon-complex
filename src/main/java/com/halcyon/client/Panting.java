package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.dive.Diving;
import com.halcyon.hunt.Stamina;
import com.halcyon.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * How much running is left, as something to hear: the player's own breath, one at a time, heavier and closer together the less there is.
 * Nothing on the screen says it. While they are out of breath and cannot run it sounds different from anything before it.
 */
public final class Panting {
    /** Below this much effort nobody hears themselves breathe. */
    private static final float QUIET = 0.18f, HARD = 0.45f, HEAVY = 0.72f;
    private static final boolean CHECKING = System.getProperty("halcyon.shots") != null;
    private static final RandomSource RANDOM = RandomSource.create();

    private static float left = 1;
    private static boolean winded;
    private static int next;

    private Panting() {}

    public static void set(float amount, boolean out) {
        if (out && !winded) next = Math.min(next, 6); // the first gasp comes as the legs give out
        left = amount;
        winded = out;
    }

    /** Too out of breath to run. */
    public static boolean winded() {
        return winded;
    }

    static float left() {
        return left;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            left = 1;
            winded = false;
            next = 0;
            return;
        }
        if (mc.isPaused() || --next > 0) return;
        next = 0;
        float effort = 1 - left;
        if (effort < QUIET && !winded || !player.isAlive() || player.isSpectator() || LastMoments.dying() || Torn.dying()) return;
        float t = Mth.clamp((effort - QUIET) / (1 - QUIET), 0, 1);
        if (Diving.under(player) && !Diving.breathing(player) || com.halcyon.entity.Hideout.holds(player)) { // holding it, there is only the heart
            play(mc, ModSounds.HEARTBEAT.get(), 0.95f + 0.2f * t, 0.3f + 0.6f * t);
            next = (int) Mth.lerp(t, 26, 9);
            return;
        }
        // each wait is longer than the breath before it, at any pitch it is played at
        if (winded) {
            play(mc, ModSounds.RUN_SPENT.get(), 1, 1);
            next = Stamina.GASP_EVERY;
        } else if (effort >= HEAVY) {
            play(mc, ModSounds.RUN_HEAVY.get(), 1 + 0.06f * (effort - HEAVY) / (1 - HEAVY), Mth.lerp((effort - HEAVY) / (1 - HEAVY), 0.7f, 1));
            next = 17;
        } else if (effort >= HARD) {
            play(mc, ModSounds.RUN_HARD.get(), 1, Mth.lerp((effort - HARD) / (HEAVY - HARD), 0.6f, 1));
            next = (int) Mth.lerp((effort - HARD) / (HEAVY - HARD), 26, 20);
        } else {
            play(mc, ModSounds.RUN_LIGHT.get(), 1, Mth.lerp((effort - QUIET) / (HARD - QUIET), 0.4f, 1));
            next = (int) Mth.lerp((effort - QUIET) / (HARD - QUIET), 38, 30);
        }
    }

    private static void play(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        if (CHECKING) Halcyon.LOGGER.info("CHECK breath {} left {} volume {}", sound.getLocation().getPath(), String.format("%.2f", left), String.format("%.2f", volume));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch * (0.97f + RANDOM.nextFloat() * 0.06f), volume));
    }
}
