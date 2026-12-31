package com.halcyon.client;

import com.halcyon.network.RadioPayload;
import com.halcyon.registry.ModAttachments;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The key to talk on the radio. Nothing is written on the screen: the radio has a screen of its own. */
public final class RadioKey {
    private static volatile boolean talking; // the voice chat asks on its own thread
    private static boolean told;

    private RadioKey() {}

    /** The key is held and there is a radio to talk into. */
    public static boolean talking() {
        return talking;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            talking = told = false;
            return;
        }
        boolean held = HalcyonClient.RADIO.isDown() && mc.player.isAlive();
        if (held != told) PacketDistributor.sendToServer(new RadioPayload(told = held));
        talking = held && mc.player.getData(ModAttachments.ON_AIR);
    }
}
