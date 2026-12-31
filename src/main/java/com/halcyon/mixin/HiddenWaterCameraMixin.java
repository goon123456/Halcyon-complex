package com.halcyon.mixin;

import com.halcyon.client.Filters;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No blue fog and no narrower view with the filter for water on: to the eye there is only air. */
@Mixin(Camera.class)
public abstract class HiddenWaterCameraMixin {
    @ModifyReturnValue(method = "getFluidInCamera", at = @At("RETURN"))
    private FogType halcyon$air(FogType type) {
        return type == FogType.WATER && Filters.hidesWater() ? FogType.NONE : type;
    }
}
