package com.halcyon.hunt;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What people say out loud. The voice chat hands over 50 frames a second on its own thread, and twice a second
 * the loudest of them becomes one noise in the world. Nothing here needs the voice chat mod to be installed.
 */
public final class Voices {
    /** Anything softer than this is the room and not the person, in decibels below full scale. */
    private static final double SILENCE = -50;
    /** How far a real shout carries. */
    private static final double FARTHEST = 48;
    /** Whatever the setting says. An Echo is deafened from 64. */
    private static final double LIMIT = 60;
    private static final int EVERY = 10;
    /** Fewer frames than this in one go is a click or a bump. */
    private static final int ENOUGH = 3;
    private static final boolean CHECKING = System.getProperty("halcyon.shots") != null;

    private record Said(double reach, int frames) {
        Said and(Said more) {
            return new Said(Math.max(reach, more.reach), frames + more.frames);
        }
    }

    private static final Map<UUID, Said> SAID = new ConcurrentHashMap<>();

    private Voices() {}

    /** From how far away a voice this loud is heard, in blocks. Talking softly helps, and the whisper key helps a lot. */
    static double reach(double decibels, boolean whispering) {
        if (decibels < SILENCE) return 0;
        double reach = Mth.clampedMap(decibels, -45, -15, 6, FARTHEST);
        return whispering ? reach / 4 : reach;
    }

    /** One frame of someone's voice. Safe to call from any thread. */
    public static void spoke(UUID player, double decibels, boolean whispering) {
        double reach = reach(decibels, whispering);
        if (reach > 0) SAID.merge(player, new Said(reach, 1), Said::and);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % EVERY != 0) return;
        Said said = SAID.remove(player.getUUID());
        if (said == null || said.frames < ENOUGH || !player.isAlive() || player.isSpectator()) return;
        double reach = Math.min(LIMIT, said.reach * Config.VOICE_REACH.get());
        if (CHECKING) Halcyon.LOGGER.info("CHECK voice reach {}", String.format("%.1f", reach));
        if (reach > 0) Noise.emit(player.serverLevel(), player.position(), reach, player);
    }
}
