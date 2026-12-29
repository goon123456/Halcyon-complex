package com.halcyon.client.blood;

import net.neoforged.neoforge.common.ModConfigSpec;

/** config/halcyon-blood.toml, also under Mods > Halcyon Annex > Config. */
public final class BloodConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue AMOUNT;
    public static final ModConfigSpec.IntValue MINUTES, LIMIT;
    public static final ModConfigSpec.BooleanValue REFLECTIONS, WOUNDS, PRINTS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        AMOUNT = b.comment("How much blood there is. 0 turns it off.").defineInRange("amount", 1.0, 0, 2);
        MINUTES = b.comment("How many minutes blood stays before it is gone.").defineInRange("minutes", 12, 1, 120);
        LIMIT = b.comment("The most marks kept at once. Lower this if the game slows down after a long fight.").defineInRange("limit", 1400, 100, 6000);
        REFLECTIONS = b.comment("Wet blood reflects what is around it.").define("reflections", true);
        WOUNDS = b.comment("Wounds and blood on bodies.").define("wounds", true);
        PRINTS = b.comment("Bloody footprints.").define("footprints", true);
        SPEC = b.build();
    }

    private BloodConfig() {}

    static float amount() {
        return SPEC.isLoaded() ? AMOUNT.get().floatValue() : 1f;
    }
}
