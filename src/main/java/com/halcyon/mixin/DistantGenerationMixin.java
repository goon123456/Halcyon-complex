package com.halcyon.mixin;

import com.halcyon.compat.FarTerrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Distant Horizons neither generates land around a floor of the Annex nor asks the server for it. */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.core.level.AbstractDhServerLevel", "com.seibel.distanthorizons.core.level.DhClientLevel"}, remap = false)
public abstract class DistantGenerationMixin {
    @Inject(method = "shouldDoWorldGen", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$none(CallbackInfoReturnable<Boolean> cir) {
        if (FarTerrain.annexLevel(this)) cir.setReturnValue(false);
    }
}
