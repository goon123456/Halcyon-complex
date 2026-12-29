package com.halcyon.hunt;

import com.halcyon.entity.Echo;
import com.halcyon.network.HearingPayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** How hard each player's heart is beating, 0 to 1. Running and pain drive it up, keeping still lets it settle. An Echo can hear it. */
public final class Pulse {
    private static final class Heart {
        float rate = 0.2f;
        int moved = 100;
        Vec3 at = Vec3.ZERO, velocity = Vec3.ZERO;
    }

    private static final Map<Player, Heart> HEARTS = new WeakHashMap<>();

    private Pulse() {}

    public static float get(Player player) {
        Heart h = HEARTS.get(player);
        return h == null ? 0.2f : h.rate;
    }

    /** From how far away an Echo hears it, in blocks. */
    public static double reach(Player player) {
        return 1.8 + 9 * get(player);
    }

    /** Whether they have moved within the last few ticks. */
    public static boolean moving(Player player) {
        Heart h = HEARTS.get(player);
        return h != null && h.moved < 5;
    }

    /** How far someone gets in a tick, smoothed. The game itself does not know this about players on the server. */
    public static Vec3 velocity(LivingEntity who) {
        if (!(who instanceof Player)) return who.getDeltaMovement();
        Heart h = HEARTS.get(who);
        return h == null ? Vec3.ZERO : h.velocity;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Heart h = HEARTS.computeIfAbsent(player, p -> new Heart());
        double step = player.position().distanceTo(h.at);
        h.velocity = step > 2 ? Vec3.ZERO : h.velocity.lerp(player.position().subtract(h.at), 0.4); // more than that is not walking
        h.at = player.position();
        h.moved = step > 0.02 ? 0 : h.moved + 1;
        boolean moving = h.moved < 5;
        float want = moving && player.isSprinting() ? 0.85f : player.isCrouching() || player.isShiftKeyDown() ? moving ? 0.16f : 0.06f : moving ? 0.38f : 0.16f;
        want = Math.max(want, 0.5f * (1 - player.getHealth() / player.getMaxHealth())); // a badly hurt person cannot be quite calm
        if (player.hurtTime > 0) h.rate += 0.03f;
        h.rate = Mth.clamp(h.rate + (want - h.rate) * (want > h.rate ? 0.022f : 0.010f), 0, 1);
        if (player.tickCount % 10 == 0 && player.isAlive() && !player.isSpectator()
                && !player.serverLevel().getEntitiesOfClass(Echo.class, player.getBoundingBox().inflate(28), Echo::isAlive).isEmpty())
            PacketDistributor.sendToPlayer(player, new HearingPayload(h.rate, 0));
    }
}
