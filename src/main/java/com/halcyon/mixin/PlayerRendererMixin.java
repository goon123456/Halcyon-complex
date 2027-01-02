package com.halcyon.mixin;

import com.halcyon.client.ArmRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The arm that somebody sees in front of them is not always their own. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void halcyon$sewnOn(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo info) {
        var model = ((PlayerRenderer) (Object) this).getModel();
        if (ArmRenderer.hand(model, player, arm == model.rightArm, stack, buffers, light)) info.cancel();
    }
}
