package com.halcyon;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings that belong to the world and not to the screen. In multiplayer the server's copy counts. */
public final class Config {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue REACTION_TIME;
    public static final ModConfigSpec.DoubleValue VOICE_REACH;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        REACTION_TIME = b.comment("How long you get for each timed prompt. 1 is normal, 2 is twice as long.").defineInRange("reactionTime", 1.0, 0.5, 3);
        VOICE_REACH = b.comment("How far creatures hear you talk in Simple Voice Chat. 1 is normal, 2 is twice as far (60 blocks at most), 0 turns it off.").defineInRange("voiceReach", 1.0, 0, 2);
        SPEC = b.build();
    }

    private Config() {}
}
