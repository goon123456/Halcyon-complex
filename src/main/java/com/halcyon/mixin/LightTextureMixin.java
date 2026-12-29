package com.halcyon.mixin;

import com.halcyon.client.Gloom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Real darkness: unlit places go black, whatever the brightness slider says. */
@Mixin(LightTexture.class)
public class LightTextureMixin {
    @WrapOperation(method = "updateLightTexture",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V"))
    private void halcyon$darken(NativeImage image, int block, int sky, int abgr, Operation<Void> original) {
        original.call(image, block, sky, Gloom.darken(abgr));
    }
}
