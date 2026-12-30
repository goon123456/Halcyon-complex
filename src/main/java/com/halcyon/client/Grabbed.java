package com.halcyon.client;

import com.halcyon.Halcyon;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * What a creature holds is, to the game, its rider, and the game tells every rider which key gets them off. That is not how one gets
 * out of a creature's hands, and the text lies over the prompt that is. Taken away before the first frame it could be seen in.
 */
@EventBusSubscriber(modid = Halcyon.MODID, value = Dist.CLIENT)
public final class Grabbed {
    private static Entity seat;

    private Grabbed() {}

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Entity now = mc.player == null ? null : mc.player.getVehicle();
        if (now == seat) return;
        seat = now;
        if (now != null && BuiltInRegistries.ENTITY_TYPE.getKey(now.getType()).getNamespace().equals(Halcyon.MODID)) mc.gui.setOverlayMessage(Component.empty(), false);
    }
}
