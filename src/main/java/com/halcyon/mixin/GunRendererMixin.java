package com.halcyon.mixin;

import com.halcyon.client.GunWeight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.TimelessAPI;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The gun in your hands goes up at walls and swings as you turn. See client/GunWeight.java. */
@Mixin(targets = "com.tacz.guns.client.renderer.item.GunItemRendererWrapper", remap = false)
public abstract class GunRendererMixin {
    private static final String DRAW = "renderFirstPerson(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V";

    @Inject(method = DRAW, at = @At("HEAD"), require = 0)
    private void halcyon$hold(LocalPlayer player, ItemStack gun, ItemDisplayContext how, PoseStack poses, MultiBufferSource buffers, int light, float partial, CallbackInfo info) {
        poses.pushPose();
        TimelessAPI.getGunDisplay(gun).ifPresent(display -> {
            if (display.getGunModel() != null) GunWeight.apply(player, display.getGunModel(), poses, partial);
        });
    }

    @Inject(method = DRAW, at = @At("RETURN"), require = 0)
    private void halcyon$held(LocalPlayer player, ItemStack gun, ItemDisplayContext how, PoseStack poses, MultiBufferSource buffers, int light, float partial, CallbackInfo info) {
        poses.popPose();
    }
}
