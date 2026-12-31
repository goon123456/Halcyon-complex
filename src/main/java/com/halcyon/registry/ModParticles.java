package com.halcyon.registry;

import com.halcyon.Halcyon;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Halcyon.MODID);

    /** One scale off a wing, turning as it falls. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MOTE = PARTICLES.register("mote", () -> new SimpleParticleType(false));
    /** A soft bank of dust. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HAZE = PARTICLES.register("haze", () -> new SimpleParticleType(false));

    /** Something that came off a Rosemaw. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PETAL = PARTICLES.register("petal", () -> new SimpleParticleType(false));

    /** Ice in the air, off a Frost. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FLAKE = PARTICLES.register("flake", () -> new SimpleParticleType(false));
    /** Somebody's breath, where it is cold enough to see it. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BREATH = PARTICLES.register("breath", () -> new SimpleParticleType(false));

    /** What a flare throws off, and the smoke it lights from below. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FLARE_SPARK = PARTICLES.register("flare_spark", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FLARE_SMOKE = PARTICLES.register("flare_smoke", () -> new SimpleParticleType(false));
    /** A drop of metal, still hot. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> EMBER = PARTICLES.register("ember", () -> new SimpleParticleType(false));
    /** Water that touched it. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STEAM = PARTICLES.register("steam", () -> new SimpleParticleType(false));

    /** What an airdrop is found by. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SIGNAL = PARTICLES.register("signal", () -> new SimpleParticleType(true));

    private ModParticles() {}
}
