package com.halcyon.hunt;

import com.halcyon.Config;
import com.halcyon.network.StaminaPayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** How much running each player has left in them, 0 to 1. Someone who runs it out has to get their breath back before they can run again. */
public final class Stamina {
    /** Out of breath, nobody can run until they are back up to this. */
    public static final float RECOVERED = 0.3f;
    /** Ticks after a run before any of it comes back, and after running it all out. */
    private static final int PAUSE = 20, WINDED_PAUSE = 35;
    /** Ticks to get all of it back, keeping still and walking. */
    private static final float STILL = 120, WALKING = 200;

    /** Someone gasping for breath can be heard this far off, once for each gasp. The gasps the player hears are as far apart. */
    private static final double GASP = 10;
    public static final int GASP_EVERY = 38;

    private static final class Lungs {
        float left = 1;
        boolean winded;
        int pause, gasp;
        float sent = -1;
        boolean sentWinded;
    }

    private static final Map<Player, Lungs> LUNGS = new WeakHashMap<>();

    private Stamina() {}

    public static float get(Player player) {
        Lungs l = LUNGS.get(player);
        return l == null ? 1 : l.left;
    }

    public static boolean winded(Player player) {
        Lungs l = LUNGS.get(player);
        return l != null && l.winded;
    }

    /** Something takes it from them. */
    public static void steal(Player player, float amount) {
        if (Config.SPRINT_SECONDS.get() <= 0) return;
        Lungs l = LUNGS.computeIfAbsent(player, p -> new Lungs());
        l.left = Math.max(0, l.left - amount);
        l.pause = Math.max(l.pause, PAUSE);
        if (l.left == 0) l.winded = true;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        Lungs l = LUNGS.computeIfAbsent(player, p -> new Lungs());
        double seconds = Config.SPRINT_SECONDS.get();
        if (seconds <= 0 || player.isCreative() || player.isSpectator()) {
            l.left = 1;
            l.winded = false;
        } else if (running(player) && !l.winded) {
            l.left -= (float) (1 / (seconds * 20));
            l.pause = PAUSE;
            if (l.left <= 0) {
                l.left = 0;
                l.winded = true;
                l.pause = WINDED_PAUSE;
            }
        } else if (l.pause > 0) l.pause--;
        else {
            l.left = Math.min(1, l.left + 1 / (Pulse.moving(player) ? WALKING : STILL));
            if (l.left >= RECOVERED) l.winded = false;
        }
        if (!l.winded) l.gasp = 0;
        else if (--l.gasp <= 0) {
            l.gasp = GASP_EVERY;
            if (!player.isUnderWater() && !com.halcyon.entity.Hideout.holds(player)) Noise.emit(player.serverLevel(), player.position(), GASP, player);
        }
        if (l.winded && player.isSprinting()) player.setSprinting(false); // whatever their own game thinks
        boolean end = l.left != l.sent && (l.left == 0 || l.left == 1);
        if (end || l.winded != l.sentWinded || Mth.abs(l.left - l.sent) >= 0.02f) {
            l.sent = l.left;
            l.sentWinded = l.winded;
            PacketDistributor.sendToPlayer(player, new StaminaPayload(l.left, l.winded));
        }
    }

    /** A new life starts rested. The respawned player counts as the same key, so this has to be done by hand. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered()) LUNGS.remove(event.getEntity());
    }

    /** On their own legs or swimming. Being carried, gliding, and pushing against a wall cost nothing. */
    private static boolean running(ServerPlayer player) {
        return player.isSprinting() && Pulse.moving(player) && !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying;
    }
}
