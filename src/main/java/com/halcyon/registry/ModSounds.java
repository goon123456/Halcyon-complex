package com.halcyon.registry;

import com.halcyon.Halcyon;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** All sounds are made by tools/gen_sounds.py. */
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

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Halcyon.id(name)));
    }

    private ModSounds() {}
}
