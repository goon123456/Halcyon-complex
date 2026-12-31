package com.halcyon.mixin;

import com.halcyon.client.Goop;
import com.halcyon.client.Sickness;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tacz.guns.client.model.functional.LeftHandRender;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TaCZ draws a second hand on the gun. Whoever is coughing, or wiping slime off it, needs that one, and not everybody has it. */
@Mixin(value = LeftHandRender.class, remap = false)
public abstract class LeftHandRenderMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/item/ItemDisplayContext;IILnet/minecraft/client/renderer/MultiBufferSource;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void halcyon$letGo(PoseStack poses, VertexConsumer out, ItemDisplayContext how, int light, int overlay, MultiBufferSource buffers, CallbackInfo info) {
        if (how.firstPerson()) Goop.onLeftHand(poses.last().pose());
        if (Sickness.letGo() || Goop.letGo() || com.halcyon.client.Donors.letGo() || com.halcyon.client.Puzzles.letGo() || com.halcyon.limb.Arms.lost(net.minecraft.client.Minecraft.getInstance().player)) info.cancel();
    }
}
