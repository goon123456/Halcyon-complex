package com.halcyon;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings that belong to the world and not to the screen. In multiplayer the server's copy counts. */
public final class Config {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue REACTION_TIME, FLESH_MOVEMENT, LOCKDOWN_MINUTES, SPRINT_SECONDS, VOICE_REACH, CREATURE_SPEED, RADIO_RANGE, HUNT_PRESSURE, AIRDROP_DAYS, INFECTION_DOSE, INFECTION_MINUTES;
    public static final ModConfigSpec.BooleanValue LIKENESS_TALKS, REVIVING, SHARED_ANNEX;
    public static final ModConfigSpec.IntValue FLARE_SECONDS, BLEED_SECONDS;
    public static final ModConfigSpec.BooleanValue VENT_RATS, LODGERS, HOLLOWS, SURGEON, LIVING_WALLS;
    public static final ModConfigSpec.DoubleValue HEAL_MINUTES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        REACTION_TIME = b.comment("How long you get for each timed prompt. 1 is normal, 2 is twice as long.").defineInRange("reactionTime", 1.0, 0.5, 3);
        // not "sprintSeconds", which older settings files have at 10
        SPRINT_SECONDS = b.comment("How many seconds you can sprint before you are out of breath. 0 is no limit.").defineInRange("runSeconds", 13.0, 0, 120);
        VOICE_REACH = b.comment("How far creatures hear you talk in Simple Voice Chat. 1 is normal, 2 is twice as far (60 blocks at most), 0 turns it off.").defineInRange("voiceReach", 1.0, 0, 2);
        RADIO_RANGE = b.comment("How far radios reach, in blocks. From halfway there the voice breaks up more and more.").defineInRange("radioRange", 2000.0, 50, 100000);
        CREATURE_SPEED = b.comment("How fast creatures come after you. 1 is normal: walking never gets you away from one. At 0.7 most of them are slower than a walk.").defineInRange("creatureSpeed", 1.0, 0.5, 1.5);
        HUNT_PRESSURE = b.comment("How hard the facility steers its creatures towards the people in it. They are only ever given a wide area to look in. 1 is normal, 2 is twice as often, 0 leaves them to find people by themselves.").defineInRange("huntPressure", 1.0, 0, 3);
        LIKENESS_TALKS = b.comment("Whether a Likeness repeats, to whoever it is following, things that the player it looks like has said in the chat.").define("likenessTalks", true);
        INFECTION_DOSE = b.comment("How much of the infection each bite, breath or other source leaves behind. 1 is normal, 2 is twice as much, 0 is none.").defineInRange("infectionDose", 1.0, 0, 4);
        INFECTION_MINUTES = b.comment("How many minutes the infection would take to climb from 0 to 100% by itself. Below 12% it does not climb, it goes away.").defineInRange("infectionMinutes", 30.0, 1, 600);
        VENT_RATS = b.comment("Whether rats turn up by themselves in vent ducts of eight blocks or more.").define("ventRats", true);
        LODGERS = b.comment("Whether Lodgers move into the lockers of the facility by themselves.").define("lodgers", true);
        HOLLOWS = b.comment("Whether empty skins lie about on the deeper floors of the facility.").define("hollows", true);
        LOCKDOWN_MINUTES = b.comment("About how many minutes pass, on floors of the facility that have power, between one blackout or lockdown and the next. 0 turns them off.").defineInRange("lockdownMinutes", 10.0, 0, 120);
        FLARE_SECONDS = b.comment("How many seconds a flare burns.").defineInRange("flareSeconds", 120, 5, 3600);
        SURGEON = b.comment("Whether the Surgeon lives in its operating theatre. It takes an arm, which has to be found and sewn on again.").define("surgeon", true);
        REVIVING = b.comment("Whether people go down instead of dying while a friend near them is still up, and can be carried off and patched up.").define("reviving", true);
        BLEED_SECONDS = b.comment("How many seconds somebody who is down has before they bleed out.").defineInRange("bleedSeconds", 180, 20, 1800);
        AIRDROP_DAYS = b.comment("About how many days in the game pass between one airdrop and the next, counted while somebody is above ground. 0 turns them off.").defineInRange("airdropDays", 2.0, 0, 100);
        LIVING_WALLS = b.comment("Whether the walls of the facility turn to living flesh, more of them the deeper the floor.").define("livingWalls", true);
        FLESH_MOVEMENT = b.comment("How much the living walls move: 1 is all of it, 0 keeps them still. Only what this game shows, so everybody can set their own.").defineInRange("fleshMovement", 1.0, 0, 1);
        HEAL_MINUTES = b.comment("About how many minutes pass, on the deeper floors, before a hallway heals shut behind somebody. It always opens again. 0 turns it off.").defineInRange("healMinutes", 3.0, 0, 120);
        SHARED_ANNEX = b.comment("Protects the facility when strangers share it. Keycards, fuses and keys go back to their floor when whoever has them leaves the facility, dies or logs off, the reactor only overloads once most of the people below have agreed, and nobody can call the elevator away from people who are in it.").define("sharedAnnex", true);
        SPEC = b.build();
    }

    private Config() {}
}
