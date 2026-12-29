package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.entity.Inkhound;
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

    private ModEntities() {}
}
