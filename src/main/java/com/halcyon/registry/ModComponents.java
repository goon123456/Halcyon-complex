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

    /** On a flashlight that is switched on. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIT = COMPONENTS.registerComponentType("lit",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    private ModComponents() {}
}
