package com.halcyon.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Nothing in the game may have more than 1024 health. The Paunch does. */
@Mixin(RangedAttribute.class)
public interface RangedAttributeMixin {
    @Mutable
    @Accessor("maxValue")
    void halcyon$setMaxValue(double most);
}
