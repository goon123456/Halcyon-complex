package com.halcyon.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** config/halcyon-phobia.toml: Mods > Halcyon Annex > Config > Phobia filters. Each player sets their own, and they work at once. */
public final class PhobiaConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue NO_WATER, NO_SPIDERS, NO_VOMIT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        NO_WATER = b.comment("Fear of water: water in the Annex is not shown or heard. It is still there: you swim in it and need air, like everybody else.").define("noWater", false);
        NO_SPIDERS = b.comment("Fear of spiders: the Weaver and its young look like something else, and there are no webs.").define("noSpiders", false);
        NO_VOMIT = b.comment("Fear of vomiting: people who are ill only cough.").define("noVomit", false);
        SPEC = b.build();
    }

    private PhobiaConfig() {}
}
