package com.halcyon.mixin;

import com.halcyon.client.Goop;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.model.BedrockGunModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The gun in your hands, once more in slime, while it still stands as it was just drawn. See client/Goop.java. */
@Mixin(value = BedrockGunModel.class, remap = false)
public abstract class GunModelMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/renderer/RenderType;IILnet/minecraft/client/renderer/MultiBufferSource;)V", at = @At("RETURN"), require = 0)
    private void halcyon$slime(PoseStack poses, ItemStack gun, ItemDisplayContext how, RenderType type, int light, int overlay, MultiBufferSource buffers, CallbackInfo info) {
        if (!how.firstPerson()) return;
        BedrockGunModel self = (BedrockGunModel) (Object) this;
        Goop.onGun(to -> {
            boolean hands = self.getRenderHand();
            self.setRenderHand(false);
            self.render(poses, gun, how, type, light, overlay, to);
            self.setRenderHand(hands);
        }, buffers, light);
    }
}
