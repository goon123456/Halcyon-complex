package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.Viper;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Halcyon.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<Inkhound>> INKHOUND = ENTITIES.register("inkhound",
            () -> EntityType.Builder.of(Inkhound::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.45f).eyeHeight(1.3f).clientTrackingRange(8).updateInterval(1).build("inkhound"));

    public static final DeferredHolder<EntityType<?>, EntityType<Seeper>> SEEPER = ENTITIES.register("seeper",
            () -> EntityType.Builder.of(Seeper::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.6f).eyeHeight(1.45f).clientTrackingRange(8).updateInterval(1).build("seeper"));

    public static final DeferredHolder<EntityType<?>, EntityType<Moth>> MOTH = ENTITIES.register("moth",
            () -> EntityType.Builder.of(Moth::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f).eyeHeight(1.75f).clientTrackingRange(8).updateInterval(1).build("moth"));

    public static final DeferredHolder<EntityType<?>, EntityType<Echo>> ECHO = ENTITIES.register("echo",
            () -> EntityType.Builder.of(Echo::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.35f).eyeHeight(1.0f).clientTrackingRange(8).updateInterval(1).build("echo"));

    /** Low enough to follow someone through a gap one block high. */
    public static final DeferredHolder<EntityType<?>, EntityType<Viper>> VIPER = ENTITIES.register("viper",
            () -> EntityType.Builder.of(Viper::new, MobCategory.MONSTER)
                    .sized(0.8f, 0.8f).eyeHeight(0.7f).clientTrackingRange(8).updateInterval(1).build("viper"));

    public static final DeferredHolder<EntityType<?>, EntityType<Rosemaw>> ROSEMAW = ENTITIES.register("rosemaw",
            () -> EntityType.Builder.of(Rosemaw::new, MobCategory.MONSTER)
                    .sized(0.65f, 1.95f).eyeHeight(1.75f).clientTrackingRange(8).updateInterval(1).build("rosemaw"));

    private ModEntities() {}
}
