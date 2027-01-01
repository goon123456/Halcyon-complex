package com.halcyon.mixin;

import com.halcyon.client.LightShaders;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Veil builds each of the game's shaders a second time, from the files: without ProgramMixin, so the moving lights have to get in here too. */
@Pseudo
@Mixin(targets = "foundry.veil.impl.client.render.shader.processor.VanillaShaderProcessor", remap = false)
public abstract class VeilShaderMixin {
    @ModifyVariable(method = "modify", require = 0, argsOnly = true, ordinal = 1, at = @At("HEAD"))
    private static String halcyon$lights(String source, @Local(argsOnly = true) ResourceLocation file) {
        return LightShaders.again(file, source);
    }
}
