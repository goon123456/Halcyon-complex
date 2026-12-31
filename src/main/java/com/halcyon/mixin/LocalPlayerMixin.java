package com.halcyon.mixin;

import com.halcyon.client.SprintBar;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Being out of breath stops a run, and keeps the next one from starting, the way an empty stomach does. */
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Inject(method = "hasEnoughFoodToStartSprinting", at = @At("HEAD"), cancellable = true)
    private void halcyon$winded(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (com.halcyon.hunt.Down.held(self) != null) cir.setReturnValue(false);
        else if (SprintBar.winded() && !self.isPassenger() && !self.getAbilities().flying) cir.setReturnValue(false);
    }
}
