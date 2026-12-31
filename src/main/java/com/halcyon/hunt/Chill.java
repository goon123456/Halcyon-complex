package com.halcyon.hunt;

import com.halcyon.deco.Rime;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * How cold each player is, 0 to 1, from what the Frost does. It shows as the game's own freezing, and slows them like it, but stops short of
 * where that begins to hurt. Anything of leather keeps it out, as it does in powder snow. Beside a fire or a lamp it goes sooner.
 */
public final class Chill {
    /** Ticks to get warm again from the worst of it. */
    private static final float WARMS = 170;
    private static final Map<Player, Float> COLD = new WeakHashMap<>();

    private Chill() {}

    public static float get(Player player) {
        return COLD.getOrDefault(player, 0f);
    }

    public static void add(Player player, float amount) {
        if (player.isCreative() || player.isSpectator() || !player.canFreeze()) return;
        COLD.put(player, Mth.clamp(get(player) + amount, 0, 1));
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 == 0 && Rime.under(player)) add(player, 0.035f);
        float cold = get(player);
        if (cold <= 0) return;
        if (!player.isAlive()) {
            COLD.remove(player);
            return;
        }
        int limit = player.getTicksRequiredToFreeze() - 2; // at the whole of it the game starts to take their health
        player.setTicksFrozen(Math.max(player.getTicksFrozen(), Math.min(limit, (int) (cold * limit))));
        if (cold > 0.8f && player.tickCount % 10 == 0) player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, 0, false, false));
        boolean warm = player.isOnFire() || player.level().getBrightness(LightLayer.BLOCK, player.blockPosition()) >= 13;
        cold -= (warm ? 3 : 1) / WARMS;
        if (cold <= 0) COLD.remove(player);
        else COLD.put(player, cold);
    }

    /** The respawned player counts as the same key. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        COLD.remove(event.getEntity());
    }
}
