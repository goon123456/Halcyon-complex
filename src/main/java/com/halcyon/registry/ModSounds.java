package com.halcyon.registry;

import com.halcyon.Halcyon;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sounds are made by tools/gen_sounds.py, tools/gen_seeper_sounds.py, tools/gen_moth_sounds.py, tools/gen_echo_sounds.py, tools/gen_viper_sounds.py, tools/gen_rosemaw_sounds.py and tools/gen_prompt_sounds.py. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Halcyon.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> GROWL = register("inkhound.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPEAK = register("inkhound.speak");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCREAM = register("inkhound.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> BITE = register("inkhound.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = register("inkhound.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH = register("inkhound.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP = register("inkhound.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEVER = register("inkhound.sever");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = register("infection.heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHISPER = register("infection.whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> TURN = register("infection.turn");

    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_MOVE = register("seeper.move");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_GURGLE = register("seeper.gurgle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_RISE = register("seeper.rise");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_ENGULF = register("seeper.engulf");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_SLAM = register("seeper.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_HURT = register("seeper.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_DEATH = register("seeper.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_SEEP = register("seeper.seep");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEEPER_INSIDE = register("seeper.inside");

    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_FLUTTER = register("moth.flutter");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_CHIRR = register("moth.chirr");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_HUG = register("moth.hug");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_VEIL = register("moth.veil");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_HURT = register("moth.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_DEATH = register("moth.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTH_INSIDE = register("moth.inside");

    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_STEP = register("echo.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_CHITTER = register("echo.chitter");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_CLICK = register("echo.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_SCREECH = register("echo.screech");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_WING = register("echo.wing");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_RAKE = register("echo.rake");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_HURT = register("echo.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_DEATH = register("echo.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> ECHO_RINGING = register("echo.ringing");

    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_BREATH = register("viper.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_HISS = register("viper.hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_HOOD = register("viper.hood");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_DRAW = register("viper.draw");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_STRIKE = register("viper.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_BITE = register("viper.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_SLIDE = register("viper.slide");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_WRAP = register("viper.wrap");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_CRUSH = register("viper.crush");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_HURT = register("viper.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIPER_DEATH = register("viper.death");

    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_WHISPER = register("rosemaw.whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_BREATH = register("rosemaw.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_BLOOM = register("rosemaw.bloom");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_PUFF = register("rosemaw.puff");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_REACH = register("rosemaw.reach");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_INSIDE = register("rosemaw.inside");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_WILT = register("rosemaw.wilt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_HURT = register("rosemaw.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROSEMAW_DEATH = register("rosemaw.death");

    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT = register("prompt.ask");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_GOOD = register("prompt.good");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_BAD = register("prompt.bad");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_KICK = register("prompt.kick");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Halcyon.id(name)));
    }

    private ModSounds() {}
}
