package com.halcyon.entity;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Harm that does not come at someone from any side: being digested, crushed, dissolved, or taken apart by hand. Things that stand
 * between a person and a blow ask where it came from. Fracture Point's best plate would otherwise stop all of what a stomach does,
 * and whoever was in there would neither die nor get out.
 */
final class InnerHarm extends DamageSource {
    private InnerHarm(Holder<DamageType> type, Entity by) {
        super(type, by);
    }

    static DamageSource of(ResourceKey<DamageType> type, Entity by) {
        return new InnerHarm(by.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), by);
    }

    @Override
    public Vec3 getSourcePosition() {
        return null;
    }
}
