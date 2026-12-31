package com.halcyon.mixin;

import com.halcyon.client.Filters;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same where Sodium draws it. If that is not where it used to be, the water shows. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.neoforge.render.FluidRendererImpl", remap = false)
public abstract class HiddenWaterSodiumMixin {
    @Inject(method = "render", require = 0, at = @At("HEAD"), cancellable = true)
    private void halcyon$hide(CallbackInfo ci, @Local(argsOnly = true) FluidState fluid) {
        if (Filters.hides(fluid)) ci.cancel();
    }
}
