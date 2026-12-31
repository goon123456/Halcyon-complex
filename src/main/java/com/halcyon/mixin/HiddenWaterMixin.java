package com.halcyon.mixin;

import com.halcyon.client.Filters;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** For whoever has the filter for water on, it is there and not drawn. */
@Mixin(LiquidBlockRenderer.class)
public abstract class HiddenWaterMixin {
    @Inject(method = "tesselate", at = @At("HEAD"), cancellable = true)
    private void halcyon$hide(CallbackInfo ci, @Local(argsOnly = true) FluidState fluid) {
        if (Filters.hides(fluid)) ci.cancel();
    }
}
