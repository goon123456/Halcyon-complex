package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModComponents {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, Halcyon.MODID);

    /** On a Cure that has been used. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SPENT = COMPONENTS.registerComponentType("spent",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** What kind of blood is in a bag, see com.halcyon.donor.BloodType. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BLOOD = COMPONENTS.registerComponentType("blood",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** On a flashlight or a radio that is switched on. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIT = COMPONENTS.registerComponentType("lit",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** Which channel a radio is on, from 1. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CHANNEL = COMPONENTS.registerComponentType("channel",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** On a flare that has been struck: the game time at which it goes out. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> BURNS_UNTIL = COMPONENTS.registerComponentType("burns_until",
            b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    /** How many ticks of air an air tank still has. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> AIR = COMPONENTS.registerComponentType("air",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Whether a bang stick has a round in its chamber. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LOADED = COMPONENTS.registerComponentType("loaded",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** On an arm that is a right one. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> RIGHT = COMPONENTS.registerComponentType("right",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** Which of the notes in com.halcyon.lore.Notes a piece of paper is. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> NOTE = COMPONENTS.registerComponentType("note",
            b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** On an injector of morphine that is going into somebody else. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> INTO_OTHER = COMPONENTS.registerComponentType("into_other",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    private ModComponents() {}
}
