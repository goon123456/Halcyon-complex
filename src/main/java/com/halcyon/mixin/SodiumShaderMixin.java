package com.halcyon.mixin;

import com.halcyon.client.LightShaders;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium draws the blocks with its own shaders. If they are not where they used to be, blocks only miss the moving lights. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public abstract class SodiumShaderMixin {
    @Inject(method = "getShaderSource", require = 0, cancellable = true, at = @At("RETURN"))
    private static void halcyon$lights(ResourceLocation name, CallbackInfoReturnable<String> cir) {
        if (name.getNamespace().equals("sodium")) cir.setReturnValue(LightShaders.sodium(name.getPath(), cir.getReturnValue()));
    }
}
