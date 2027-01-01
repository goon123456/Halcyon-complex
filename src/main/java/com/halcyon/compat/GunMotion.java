package com.halcyon.compat;

import com.halcyon.Halcyon;
import net.minecraft.Util;
import net.neoforged.fml.ModList;

import java.util.function.Supplier;

/**
 * TaCZ Additions moves guns too: up at walls and creatures, and with the turning of the head, and it turns the bullets with them. Both at once would
 * turn them twice, so what it does, ours (client/GunWeight.java) leaves to it. Whatever is switched off in its settings, ours does.
 */
public final class GunMotion {
    private static final String CONFIG = "com.raiiiden.taczadditions.config.TacZAdditionsConfig";
    private static boolean works = ModList.get().isLoaded("taczadditions"), lifts, turns;
    private static long asked;

    private GunMotion() {}

    /** Whether it lifts guns at walls and creatures. */
    public static boolean lifts() {
        ask();
        return lifts;
    }

    /** Whether it swings them as their owner turns. */
    public static boolean turns() {
        ask();
        return turns;
    }

    private static void ask() {
        long now = Util.getMillis();
        if (!works || asked != 0 && now - asked < 1000) return; // its settings can change while the game runs
        asked = now;
        try {
            lifts = on("COMMON", "enableGunTuck");
            turns = on("CLIENT", "enableGunMovement") || on("COMMON", "enableFreeAim") && on("CLIENT", "freeAimEnabled");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            works = lifts = turns = false;
            Halcyon.LOGGER.warn("Could not ask TaCZ Additions how it moves guns", e);
        }
    }

    private static boolean on(String part, String name) throws ReflectiveOperationException {
        Object settings = Class.forName(CONFIG).getField(part).get(null);
        return ((Supplier<?>) settings.getClass().getField(name).get(settings)).get() == Boolean.TRUE;
    }
}
