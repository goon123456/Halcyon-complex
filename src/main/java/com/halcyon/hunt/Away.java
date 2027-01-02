package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Whoever is teleported is gone. What has hold of people here does not let them climb down, but when it kept them through a /tp as well, the server went on
 * believing that they were where it was, in whatever world they then stood, and saved them like that. So nothing of ours gets to refuse then.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Away {
    private static boolean leaving;

    private Away() {}

    /** Off whatever they are on, whoever minds. */
    public static void off(ServerPlayer player, Runnable stopRiding) {
        Entity by = player.getVehicle();
        boolean before = leaving;
        leaving = true;
        try {
            stopRiding.run();
        } finally {
            leaving = before;
        }
        if (by != null && player.getVehicle() != by && ours(by)) Prompts.cancel(by, player); // what it wanted of them is over as well
    }

    /** Where somebody it held gets down: where they are, unless that is in the floor or a wall, as in a mouth that lies on the ground. */
    public static Vec3 down(Entity by, LivingEntity who) {
        Vec3 at = who.position();
        for (double up = 0; up <= 1; up += 0.125) {
            Vec3 here = at.add(0, up, 0);
            if (fits(who, here, Pose.STANDING)) return here;
        }
        return by.position();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void onMount(EntityMountEvent event) {
        if (leaving && event.isDismounting() && event.isCanceled() && ours(event.getEntityBeingMounted())) event.setCanceled(false);
    }

    private static boolean ours(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(Halcyon.MODID);
    }

    /**
     * Whoever leaves the game in the grip of a creature is put down where it stands, after those that have something of their own to do then. Otherwise it was
     * taken out of the world and saved with them, a boss as well, and both came back together with nobody knowing any more what it was doing to them.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        free(event);
    }

    /** From before that, or from a server that fell over in the middle of it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        free(event);
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isPassenger() || player.isSpectator() || fits(player, player.position(), Pose.SWIMMING)) return; // whoever crawls in a vent may
        Vec3 at = player.position(); // they sat, lay or hung in something when it fell over, which is a little lower than where anybody stands
        for (double up = 0; up <= 1; up += 0.125) if (fits(player, at.add(0, up, 0), Pose.STANDING)) {
            player.teleportTo(at.x, at.y + up, at.z);
            return;
        }
    }

    private static boolean fits(Entity who, Vec3 at, Pose pose) {
        return who.level().noCollision(who, who.getDimensions(pose).makeBoundingBox(at).deflate(0.01));
    }

    /** A server that is stopped saves everybody without any of them leaving, so what a table holds of theirs would be gone. */
    @SubscribeEvent
    static void onStopping(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            var leaves = new PlayerEvent.PlayerLoggedOutEvent(player);
            Bound.onLogout(leaves);
            free(leaves);
        }
    }

    private static void free(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.getVehicle() instanceof Mob by) || !ours(by)) return;
        off(player, player::stopRiding);
        player.resetFallDistance();
        if (event instanceof PlayerEvent.PlayerLoggedInEvent) player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        Halcyon.LOGGER.info("{} is off {}, which stays at {}", player.getScoreboardName(), by.getType().toShortString(), by.blockPosition().toShortString());
    }
}
