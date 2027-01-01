package com.halcyon.mixin;

import com.halcyon.compat.FarTerrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons has a list of dimensions to leave alone, but only each player's own. The Annex is always on it: nothing of it is stored or drawn,
 * and the game's own fog, which they otherwise take away, comes back.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.config.eventHandlers.IgnoredDimensionCsvHandler", remap = false)
public abstract class DistantHorizonsMixin {
    @Inject(method = "dimensionNameShouldBeIgnored", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$annex(String dimension, CallbackInfoReturnable<Boolean> cir) {
        if (FarTerrain.annex(dimension)) cir.setReturnValue(true);
    }
}
