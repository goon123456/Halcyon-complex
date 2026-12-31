package com.halcyon.registry;

import com.halcyon.Halcyon;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sounds are made by tools/gen_sounds.py, tools/gen_seeper_sounds.py, tools/gen_moth_sounds.py, tools/gen_echo_sounds.py, tools/gen_viper_sounds.py, tools/gen_rosemaw_sounds.py, tools/gen_gore_sounds.py, tools/gen_guise_sounds.py, tools/gen_likeness_sounds.py, tools/gen_rat_sounds.py, tools/gen_lodger_sounds.py, tools/gen_deco_sounds.py, tools/gen_everyday_sounds.py and tools/gen_prompt_sounds.py. */
/** Sounds are made by tools/gen_sounds.py, tools/gen_seeper_sounds.py, tools/gen_moth_sounds.py, tools/gen_echo_sounds.py, tools/gen_viper_sounds.py, tools/gen_rosemaw_sounds.py, tools/gen_gore_sounds.py, tools/gen_guise_sounds.py, tools/gen_likeness_sounds.py, tools/gen_rat_sounds.py, tools/gen_lodger_sounds.py, tools/gen_quartermaster_sounds.py, tools/gen_deco_sounds.py and tools/gen_prompt_sounds.py. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Halcyon.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_SAW = register("bone_door.saw");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_SCREAM = register("bone_door.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_SNAP = register("bone_door.snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_TEAR = register("bone_door.tear");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_GROW = register("bone_door.grow");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_DOOR_MOAN = register("bone_door.moan");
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

    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_SQUEAK = register("rat.squeak");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_PATTER = register("rat.patter");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_BITE = register("rat.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_GNAW = register("rat.gnaw");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_ENTER = register("rat.enter");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_BURST = register("rat.burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_HURT = register("rat.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAT_DEATH = register("rat.death");

    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_CREEP = register("hollow.creep");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_BREATH = register("hollow.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_GRAB = register("hollow.grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_CUT = register("hollow.cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_HURT = register("hollow.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLLOW_DEATH = register("hollow.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_BREATH = register("lodger.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_KNOCK = register("lodger.knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_DOOR = register("lodger.door");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_SHRIEK = register("lodger.shriek");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_GROAN = register("lodger.groan");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_HURT = register("lodger.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_DEATH = register("lodger.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_CREAK = register("lodger.creak");
    public static final DeferredHolder<SoundEvent, SoundEvent> LODGER_ANSWER = register("lodger.answer");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOCKER_HOLLOW = register("locker.hollow");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOCKER_FULL = register("locker.full");
    /** Somebody who hides in one, and what stops before it. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LOCKER_BREATH = register("locker.breath"), LOCKER_GASP = register("locker.gasp"), LOCKER_SNIFF = register("locker.sniff");

    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_BREATH = register("surgeon.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_HUM = register("surgeon.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_STRIKE = register("surgeon.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_STEP = register("surgeon.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_HURT = register("surgeon.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_DEATH = register("surgeon.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_STRAP = register("surgeon.strap");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGEON_SAW = register("surgeon.saw");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARM_KNOCK = register("arm.knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARM_SEW = register("arm.sew");

    public static final DeferredHolder<SoundEvent, SoundEvent> GOOP_WIPE = register("goop.wipe");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOOP_FLICK = register("goop.flick");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_BREATH = register("quartermaster.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_GREET = register("quartermaster.greet");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_GIVE = register("quartermaster.give");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_EAT = register("quartermaster.eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_NO = register("quartermaster.no");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARTERMASTER_HURT = register("quartermaster.hurt");

    public static final DeferredHolder<SoundEvent, SoundEvent> CURE_UNCAP = register("cure.uncap");
    public static final DeferredHolder<SoundEvent, SoundEvent> CURE_STAB = register("cure.stab");
    public static final DeferredHolder<SoundEvent, SoundEvent> CURE_FLOW = register("cure.flow");
    public static final DeferredHolder<SoundEvent, SoundEvent> CURE_PULL = register("cure.pull");
    public static final DeferredHolder<SoundEvent, SoundEvent> CURE_RELIEF = register("cure.relief");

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

    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_WATCH = register("nocturnal.watch");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_HOWL = register("nocturnal.howl");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_GROWL = register("nocturnal.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_STEP = register("nocturnal.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_STRIKE = register("nocturnal.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_HURT = register("nocturnal.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOCTURNAL_DEATH = register("nocturnal.death");

    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_SNIFF = register("reef.sniff");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_GROWL = register("reef.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_STEP = register("reef.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_BITE = register("reef.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_SLAM = register("reef.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_HURT = register("reef.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> REEF_DEATH = register("reef.death");

    public static final DeferredHolder<SoundEvent, SoundEvent> GORE_GRAB = register("gore.grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> GORE_STRETCH = register("gore.stretch");
    public static final DeferredHolder<SoundEvent, SoundEvent> GORE_CRUNCH = register("gore.crunch");
    public static final DeferredHolder<SoundEvent, SoundEvent> GORE_TEAR = register("gore.tear");
    public static final DeferredHolder<SoundEvent, SoundEvent> GORE_DROP = register("gore.drop");

    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_MELT = register("ending.melt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SLOUGH = register("ending.slough");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_GASP = register("ending.gasp");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SNAP = register("ending.snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SLICE = register("ending.slice");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_THUD = register("ending.thud");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_BONES = register("ending.bones");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SCREAM = register("ending.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_DROWN = register("ending.drown");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SQUEEZED = register("ending.squeezed");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_CHOKE = register("ending.choke");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_BREATH = register("ending.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_SQUELCH = register("ending.squelch");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_UNDER = register("ending.under");

    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT = register("prompt.ask");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_GOOD = register("prompt.good");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_BAD = register("prompt.bad");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMPT_KICK = register("prompt.kick");

    /** One breath each, of someone running, from hardly any effort to none left. */
    public static final DeferredHolder<SoundEvent, SoundEvent> RUN_LIGHT = register("run.light"), RUN_HARD = register("run.hard"), RUN_HEAVY = register("run.heavy"), RUN_SPENT = register("run.spent");

    // everyday sounds, cut from public domain recordings: tools/everyday_sounds.md
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP_HARD = register("step.hard");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP_METAL = register("step.metal");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP_GRATE = register("step.grate");
    /** The building itself. They are other creatures' recordings, played low. */
    public static final DeferredHolder<SoundEvent, SoundEvent> ALIVE_BREATH = register("alive.breath"), ALIVE_WOUND = register("alive.wound"), ALIVE_CLOSE = register("alive.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP_FLESH = register("step.flesh");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP_WOOD = register("step.wood");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOCKER_OPEN = register("locker.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOCKER_CLOSE = register("locker.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRATE_OPEN = register("crate.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRATE_CLOSE = register("crate.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> CASE_OPEN = register("case.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> CASE_CLOSE = register("case.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAWER_OPEN = register("drawer.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAWER_CLOSE = register("drawer.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_DOOR_OPEN = register("door.annex_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_DOOR_CLOSE = register("door.annex_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> VALVE = register("valve");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWITCH = register("switch");

    public static final DeferredHolder<SoundEvent, SoundEvent> LAB_DOOR = register("door.lab");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLAST_DOOR = register("door.blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLAST_DOOR_STOP = register("door.blast_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> KLAXON = register("annex.klaxon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_RUMBLE = register("annex.rumble");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_QUAKE = register("annex.quake");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLACKOUT = register("blackout"), LOCKDOWN_HORN = register("lockdown.horn"),
            SHUTTER_MOVE = register("shutter.move"), SHUTTER_SLAM = register("shutter.slam"), SHUTTER_CRANK = register("shutter.crank");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_BLAST = register("annex.blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_OUTSIDE = register("annex.outside");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANNEX_TURNING = register("annex.turning");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_HUM = register("lift.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_START = register("lift.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_STOP = register("lift.stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_DING = register("lift.ding");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_THUD = register("lift.thud");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_SCRAPE = register("lift.scrape");
    public static final DeferredHolder<SoundEvent, SoundEvent> CELL_DOOR = register("door.cell");
    public static final DeferredHolder<SoundEvent, SoundEvent> CELL_DOOR_STOP = register("door.cell_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERMINAL_YES = register("terminal.yes");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERMINAL_NO = register("terminal.no");
    public static final DeferredHolder<SoundEvent, SoundEvent> LAMP_HUM = register("lamp.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> LAMP_TICK = register("lamp.tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEAM = register("pipe.steam");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAN = register("vent.fan");
    public static final DeferredHolder<SoundEvent, SoundEvent> VENT_SCUTTLE = register("vent.scuttle");
    public static final DeferredHolder<SoundEvent, SoundEvent> VENT_CRAWL = register("vent.crawl");
    public static final DeferredHolder<SoundEvent, SoundEvent> VENT_COVER = register("vent.cover");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLASHLIGHT = register("flashlight");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_ON = register("radio.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_OFF = register("radio.off");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_CHANNEL = register("radio.channel");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_OPEN = register("radio.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_CLOSE = register("radio.close");

    public static final DeferredHolder<SoundEvent, SoundEvent> ANACONDA_HISS = register("anaconda.hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANACONDA_SLIDE = register("anaconda.slide");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANACONDA_STRIKE = register("anaconda.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANACONDA_HURT = register("anaconda.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ANACONDA_DEATH = register("anaconda.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> GULLET_RUMBLE = register("gullet.rumble");
    public static final DeferredHolder<SoundEvent, SoundEvent> GULLET_ERUPT = register("gullet.erupt");
    public static final DeferredHolder<SoundEvent, SoundEvent> GULLET_ROAR = register("gullet.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> GULLET_HURT = register("gullet.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> GULLET_DEATH = register("gullet.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLUTTON_CROAK = register("glutton.croak");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLUTTON_STEP = register("glutton.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLUTTON_TONGUE = register("glutton.tongue");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLUTTON_HURT = register("glutton.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLUTTON_DEATH = register("glutton.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_GULP = register("stomach.gulp");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_GURGLE = register("stomach.gurgle");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_INSIDE = register("stomach.inside");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_SCREAM = register("stomach.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_VOMIT = register("stomach.vomit");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMACH_BELCH = register("stomach.belch");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_DIGEST = register("ending.digest");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_REVEAL = register("guise.reveal");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_GROWL = register("guise.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_CALL = register("guise.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_STRIKE = register("guise.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_HURT = register("guise.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_DEATH = register("guise.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_STEP = register("guise.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUISE_DRESS = register("guise.dress");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_UNZIP = register("ending.unzip");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENDING_PEEL = register("ending.peel");

    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_REVEAL = register("likeness.reveal");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_GROWL = register("likeness.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_BREATH = register("likeness.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_CALL = register("likeness.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_STRIKE = register("likeness.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_HURT = register("likeness.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_DEATH = register("likeness.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_STEP = register("likeness.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIKENESS_DRESS = register("likeness.dress");

    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_COUGH = register("fit.cough");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_COUGH_WET = register("fit.cough_wet");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_RETCH = register("fit.retch");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_VOMIT = register("fit.vomit");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_VOMIT_BLOOD = register("fit.vomit_blood");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIT_SCREAM = register("fit.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_BURST = register("outgrowth.burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_GROWL = register("outgrowth.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_HURT = register("outgrowth.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_DEATH = register("outgrowth.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_STRIKE = register("outgrowth.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> OUTGROWTH_STEP = register("outgrowth.step");

    // ---- the bosses of every fifth floor, by tools/gen_titan_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_SLIDE = register("longman.slide");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_KNOCK = register("longman.knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_WAKE = register("longman.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_BREATHE = register("longman.breathe");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_ARM = register("longman.arm");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_VALVE = register("longman.valve");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_FLOOD = register("longman.flood");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_FREEZE = register("longman.freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_SHATTER = register("longman.shatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_HURT = register("longman.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_LUNGE = register("longman.lunge");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_DEATH = register("longman.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> LONGMAN_CRACK = register("longman.crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_BREATHE = register("ward.breathe");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_WAKE = register("ward.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_CALL = register("ward.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_STEP = register("ward.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_SWING = register("ward.swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_SLAM = register("ward.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_CRASH = register("ward.crash");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_STITCH = register("ward.stitch");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_RIP = register("ward.rip");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_HURT = register("ward.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARD_DEATH = register("ward.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> PATIENT_CALL = register("patient.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> PATIENT_HURT = register("patient.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> PATIENT_DRAG = register("patient.drag");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_BREATHE = register("molt.breathe");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_STEP = register("molt.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_CLAW = register("molt.claw");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_SLAM = register("molt.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_SPLIT = register("molt.split");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_CLIMB = register("molt.climb");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_ROAR = register("molt.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_HURT = register("molt.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_PEEL = register("molt.peel");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_HUSK = register("molt.husk");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLT_DEATH = register("molt.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_BREATHE = register("litter.breathe");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_GROWL = register("litter.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_BARK = register("litter.bark");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_BITE = register("litter.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_LEAP = register("litter.leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_LAND = register("litter.land");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_SHAKE = register("litter.shake");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_WHISTLE = register("litter.whistle");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_RIP = register("litter.rip");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_STEP = register("litter.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_HURT = register("litter.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_MAN = register("litter.man");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_SILENT = register("litter.silent");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_RAGE = register("litter.rage");
    public static final DeferredHolder<SoundEvent, SoundEvent> LITTER_DEATH = register("litter.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOG_BARK = register("dog.bark");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOG_GROWL = register("dog.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOG_HURT = register("dog.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOG_BITE = register("dog.bite");
    // titans

    // ---- the Paunch and what it brings up, by tools/gen_paunch_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_WAKE = register("paunch.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_BREATHE = register("paunch.breathe");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_GROWL = register("paunch.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_HEAVE = register("paunch.heave");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_SPEW = register("paunch.spew");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_LOB = register("paunch.lob");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_BURST = register("paunch.burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_HURT = register("paunch.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_DEATH = register("paunch.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAUNCH_GRAB = register("paunch.grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPIT_LAND = register("spit.land");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPIT_HISS = register("spit.hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_HATCH = register("cud.hatch");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_CALL = register("cud.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_SPIT = register("cud.spit");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_BITE = register("cud.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_HURT = register("cud.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_DEATH = register("cud.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUD_STEP = register("cud.step");

    // ---- the Cast, by tools/gen_cast_sounds.py
    /** The hunter of the maze: what it does to a shut door is heard from inside as "slam", and as "pound" once the car is on its way. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_GROWL = register("callus.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_STEP = register("callus.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_STRIKE = register("callus.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_THUD = register("callus.thud");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_ROAR = register("callus.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_SLAM = register("callus.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALLUS_POUND = register("callus.pound");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT_RELIEF = register("lift.relief");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_WAKE = register("cast.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_GROWL = register("cast.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_SLEEP = register("cast.sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_STRIKE = register("cast.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_HURT = register("cast.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_CHIP = register("cast.chip");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_BREAK = register("cast.break");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_DEATH = register("cast.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_STEP = register("cast.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_SLAM = register("cast.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_POUR = register("cast.pour");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_CHARGE = register("cast.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_CRASH = register("cast.crash");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_QUENCH = register("cast.quench");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_FILL = register("cast.fill");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_SET = register("cast.set");

    // ---- the Brood Mother and hers, by tools/gen_brood_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_WAKE = register("brood.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_GROWL = register("brood.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_SLEEP = register("brood.sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_STRIKE = register("brood.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_HURT = register("brood.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_CALL = register("brood.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_LAY = register("brood.lay");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_BURST = register("brood.burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_DEATH = register("brood.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> BROOD_STEP = register("brood.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_CHITTER = register("crawler.chitter");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_STEP = register("crawler.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_LEAP = register("crawler.leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_BITE = register("crawler.bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_HURT = register("crawler.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_DEATH = register("crawler.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_HATCH = register("crawler.hatch");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_BURROW = register("crawler.burrow");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOST_MOAN = register("host.moan");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOST_SCREAM = register("host.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOST_HURT = register("host.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOST_SWELL = register("host.swell");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOST_BURST = register("host.burst");

    // ---- the Frost, by tools/gen_frost_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_WAKE = register("frost.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_GROWL = register("frost.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_SLEEP = register("frost.sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_STRIKE = register("frost.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_HURT = register("frost.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_CHIP = register("frost.chip");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_BREAK = register("frost.break");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_DEATH = register("frost.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_STEP = register("frost.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_SWEEP = register("frost.sweep");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_SLAM = register("frost.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_INHALE = register("frost.inhale");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_FREEZE = register("frost.freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_SHATTER = register("frost.shatter");

    // ---- the flare, by tools/gen_flare_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_STRIKE = register("flare.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_BURN = register("flare.burn");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_THROW = register("flare.throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_LAND = register("flare.land");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_OUT = register("flare.out");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVE_BREATH = register("dive.breath"), DIVE_LOW = register("dive.low"), DIVE_EMPTY = register("dive.empty"), DIVE_FILL = register("dive.fill"),
            DIVE_LOCKER = register("dive.locker"), DIVE_GUN = register("dive.gun"), DIVE_BANG = register("dive.bang"), DIVE_LOAD = register("dive.load");
    public static final DeferredHolder<SoundEvent, SoundEvent> FATHOM_CALL = register("fathom.call"), FATHOM_LURE = register("fathom.lure"), FATHOM_STRIKE = register("fathom.strike"), FATHOM_HURT = register("fathom.hurt"),
            FATHOM_DEATH = register("fathom.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CLINGER_CHITTER = register("clinger.chitter"), CLINGER_BITE = register("clinger.bite"), CLINGER_SUCK = register("clinger.suck"), CLINGER_HURT = register("clinger.hurt"),
            CLINGER_DEATH = register("clinger.death");
    // ---- the Weaver, what it leaves in people and how that comes out again, by tools/gen_weaver_sounds.py
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_GROWL = register("weaver.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_STEP = register("weaver.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_STRIKE = register("weaver.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_HURT = register("weaver.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_DEATH = register("weaver.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_SPIT = register("weaver.spit");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_WRAP = register("weaver.wrap");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_LAY = register("weaver.lay");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVER_DROP = register("weaver.drop");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVERLING_CHITTER = register("weaverling.chitter");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVERLING_HURT = register("weaverling.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAVERLING_DEATH = register("weaverling.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> EGGS_SQUIRM = register("eggs.squirm");
    public static final DeferredHolder<SoundEvent, SoundEvent> EGGS_HATCH = register("eggs.hatch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_CUT = register("surgery.cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_PULL = register("surgery.pull");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_SLIP = register("surgery.slip");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_STAPLE = register("surgery.staple");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_BEEP = register("surgery.beep");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGERY_FLAT = register("surgery.flat");
    public static final DeferredHolder<SoundEvent, SoundEvent> SILK_TEAR = register("silk.tear");

    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_PLANE = register("airdrop.plane");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_CHUTE = register("airdrop.chute");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_FLUTTER = register("airdrop.flutter");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_LAND = register("airdrop.land");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_PRY = register("airdrop.pry");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_LID = register("airdrop.lid");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_KNOCK = register("airdrop.knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIRDROP_TAKE = register("airdrop.take");

    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_BREATH = register("proctor.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_STEP = register("proctor.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_STRIKE = register("proctor.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_SEES = register("proctor.sees");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_HURT = register("proctor.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROCTOR_DEATH = register("proctor.death");
    // the puzzles as big as a room
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_SPARK = register("puzzle.spark");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_REEL = register("puzzle.reel");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_PLUG = register("puzzle.plug");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_POWER = register("puzzle.power");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_SHORT = register("puzzle.short");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_BELT = register("puzzle.belt");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_CRANK = register("puzzle.crank");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_PRESS = register("puzzle.press");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_FIT = register("puzzle.fit");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_SCAN = register("puzzle.scan");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_GRIND = register("puzzle.grind");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_WAKE = register("puzzle.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_VOICE = register("puzzle.voice");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_MOAN = register("puzzle.moan");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_SCREAM = register("puzzle.scream");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUZZLE_AMEN = register("puzzle.amen");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_GAS = register("trial.gas");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_NEEDLE = register("trial.needle");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_DRAG = register("trial.drag");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_LOCK = register("trial.lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_UNLOCK = register("trial.unlock");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_TICK = register("trial.tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_SNAP = register("trial.snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_DIG = register("trial.dig");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_GRIND = register("trial.grind");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_SPIKE = register("trial.spike");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Halcyon.id(name)));
    }

    private ModSounds() {}
}
