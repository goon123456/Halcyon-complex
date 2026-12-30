package com.halcyon.mixin;

import com.halcyon.client.Film;
import com.halcyon.client.Lights;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs the film look after the world and the player's hands are drawn, before the HUD. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
    private void halcyon$film(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        Lights.off();
        Film.process(delta);
    }
}
