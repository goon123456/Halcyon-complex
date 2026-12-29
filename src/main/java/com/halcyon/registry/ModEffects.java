package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Venom;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Halcyon.MODID);

    public static final DeferredHolder<MobEffect, Venom> VENOM = EFFECTS.register("venom", Venom::new);

    private ModEffects() {}
}
