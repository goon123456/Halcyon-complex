package com.halcyon.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Mods > Halcyon Annex > Config. */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue DARKNESS, FOG, FILM, PROMPT_SIZE;
    public static final ModConfigSpec.BooleanValue SHAKE, HOLD_TO_STRUGGLE, DEATH_VIEW, SPRINT_BAR, LIGHTS, LIGHT_SHADOWS, MUSIC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        DARKNESS = b.comment("How black unlit places get. 0 is the normal game.").defineInRange("darkness", 1.0, 0, 1);
        FOG = b.comment("How close the fog comes in the dark. 0 is the normal game.").defineInRange("fog", 1.0, 0, 1);
        FILM = b.comment("Strength of the film look: grain, dark edges, colour. 0 turns it off.").defineInRange("film", 1.0, 0, 1);
        SHAKE = b.comment("Camera shake.").define("shake", true);
        PROMPT_SIZE = b.comment("How large the timed prompts are.").defineInRange("promptSize", 1.0, 0.5, 2);
        HOLD_TO_STRUGGLE = b.comment("Hold the key down to struggle, and do not press it again and again.").define("holdToStruggle", false);
        DEATH_VIEW = b.comment("See what the creatures do to you when they kill you. Off, the death screen comes at once.").define("deathView", true);
        SPRINT_BAR = b.comment("Show how much running you have left. Off, you still run out of breath.").define("sprintBar", true);
        LIGHTS = b.comment("Torches in a hand, gunfire, fire and alarms light up what is around them.").define("movingLights", true);
        LIGHT_SHADOWS = b.comment("Walls stop those lights. Off is faster.").define("movingLightShadows", true);
        MUSIC = b.comment("Make the game's own background music creepy. Off, it is the normal music. Takes effect with the next tune.").define("creepyMusic", true);
        SPEC = b.build();
    }

    private ClientConfig() {}
}
