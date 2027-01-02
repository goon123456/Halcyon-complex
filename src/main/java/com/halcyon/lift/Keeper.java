package com.halcyon.lift;

import com.halcyon.Halcyon;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Whoever keeps the floor in {@link Practice}, while they are on it and not in creative: they take as much as a boss does. The game allows nobody more than
 * 1024 health, and would draw every heart of it, so their hearts stay as they are and each is worth a great deal more. When it is over they do not die the
 * way players do, which would leave their things or a grave there: a keycard is all there is, and they are back where they came from.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Keeper {
    private static final float HEALTH = 5000;
    /** Kept with them, so that they are well again once it is over, whichever way they left. */
    private static final String KEPT = "HalcyonKeeper";
    /** Killed in this tick. They are moved in the next one, and not out of the middle of a blow. */
    private static final Set<UUID> DEAD = ConcurrentHashMap.newKeySet();

    private Keeper() {}

    /** First of all who hear of a death. True if it was theirs, and is not one. */
    public static boolean dies(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer who) || !Practice.mob(who)) return false;
        event.setCanceled(true);
        who.setHealth(who.getMaxHealth());
        if (DEAD.add(who.getUUID())) who.server.getPlayerList().broadcastSystemMessage(who.getCombatTracker().getDeathMessage(), false);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncoming(LivingIncomingDamageEvent event) {
        if (DEAD.contains(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer who && Practice.mob(who)) event.setNewDamage(event.getNewDamage() * who.getMaxHealth() / HEALTH);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer who && Practice.mob(who)) event.setAmount(event.getAmount() * who.getMaxHealth() / HEALTH);
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer who) || !who.isAlive()) return;
        boolean was = who.getPersistentData().contains(KEPT), now = Practice.mob(who);
        if (was == now) return;
        if (now) who.getPersistentData().putBoolean(KEPT, true);
        else who.getPersistentData().remove(KEPT);
        who.setHealth(who.getMaxHealth());
    }

    /** From Practice, as it goes over everything once a tick. */
    static boolean dead(ServerPlayer who) { return DEAD.remove(who.getUUID()); }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer who)) return;
        DEAD.remove(who.getUUID());
        Practice.left(who);
    }
}
