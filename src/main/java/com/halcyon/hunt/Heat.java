package com.halcyon.hunt;

import com.halcyon.deco.Slag;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * How hot each player is, 0 to 1, from standing near the Cast or on what it has poured out. Nothing on the screen says so: they run out of
 * breath sooner, and at the worst of it they catch fire. Getting away from it helps, and water helps at once.
 */
public final class Heat {
    /** Ticks to cool down from the worst of it. */
    private static final float COOLS = 260;
    /** From here on it takes their breath, and from here on they burn. */
    private static final float BREATH = 0.45f, BURNS = 0.97f;
    private static final Map<Player, Float> HOT = new WeakHashMap<>();

    private Heat() {}

    public static float get(Player player) {
        return HOT.getOrDefault(player, 0f);
    }

    public static void add(Player player, float amount) {
        if (player.isCreative() || player.isSpectator() || player.fireImmune() || player.hasEffect(MobEffects.FIRE_RESISTANCE)) return;
        HOT.put(player, Mth.clamp(get(player) + amount, 0, 1));
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 == 0 && Slag.under(player)) {
            add(player, 0.07f);
            if (get(player) > 0 && player.tickCount % 10 == 0) player.hurt(player.damageSources().hotFloor(), 1.5f);
        }
        float hot = get(player);
        if (hot <= 0) return;
        if (!player.isAlive()) {
            HOT.remove(player);
            return;
        }
        if (hot > BREATH) Stamina.steal(player, 0.005f * (hot - BREATH) / (1 - BREATH));
        if (hot > BURNS && !player.isInWaterRainOrBubble()) {
            player.igniteForSeconds(3);
            hot = 0.6f; // it takes a while to get there again
        }
        hot -= (player.isInWaterRainOrBubble() ? 12 : 1) / COOLS;
        if (hot <= 0) HOT.remove(player);
        else HOT.put(player, hot);
    }

    /** The respawned player counts as the same key. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        HOT.remove(event.getEntity());
    }
}
