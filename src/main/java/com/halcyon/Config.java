package com.halcyon;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings that belong to the world and not to the screen. In multiplayer the server's copy counts. */
public final class Config {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue REACTION_TIME;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        REACTION_TIME = b.comment("How long you get for each timed prompt. 1 is normal, 2 is twice as long.").defineInRange("reactionTime", 1.0, 0.5, 3);
        SPEC = b.build();
    }

    private Config() {}
}
