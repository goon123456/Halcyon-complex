package com.halcyon.mixin;

import com.halcyon.compat.FarTerrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** LOD Server Support generates and sends 512 chunks around everyone in each dimension that its settings do not name. In the Annex: none. */
@Pseudo
@Mixin(targets = "dev.vox.lss.common.config.ServerConfigBase", remap = false)
public abstract class LodServerMixin {
    @Inject(method = "lodDistanceForWorld", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$none(String[] names, CallbackInfoReturnable<Integer> cir) {
        if (names != null && names.length > 0 && FarTerrain.annex(names[names.length - 1])) cir.setReturnValue(0);
    }
}
