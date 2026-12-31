package com.halcyon.mixin;

import com.halcyon.client.Paper;
import com.halcyon.lore.NoteItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A note is held like a map, but is not one. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderMap", at = @At("HEAD"), cancellable = true)
    private void halcyon$note(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack, CallbackInfo info) {
        if (!(stack.getItem() instanceof NoteItem)) return;
        Paper.inHand(pose, buffers, light, stack);
        info.cancel();
    }
}
