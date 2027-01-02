package com.halcyon.hunt;

import com.halcyon.Halcyon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;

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
        boolean before = leaving;
        leaving = true;
        try {
            stopRiding.run();
        } finally {
            leaving = before;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void onMount(EntityMountEvent event) {
        if (leaving && event.isDismounting() && event.isCanceled() && BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntityBeingMounted().getType()).getNamespace().equals(Halcyon.MODID)) event.setCanceled(false);
    }
}
