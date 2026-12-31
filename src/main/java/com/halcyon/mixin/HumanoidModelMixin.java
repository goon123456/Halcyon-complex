package com.halcyon.mixin;

import com.halcyon.client.CureRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What others see of someone using a Cure, and of someone who should have. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void halcyon$cure(LivingEntity who, float swing, float swingAmount, float age, float yaw, float pitch, CallbackInfo ci) {
        com.halcyon.client.Sickness.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.Sitting.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.HideView.pose((HumanoidModel<?>) (Object) this, who);
        com.halcyon.client.Holding.pose((HumanoidModel<?>) (Object) this, who);
        com.halcyon.client.PartingView.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.ShowingView.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.TurningView.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.ArmRenderer.pose((HumanoidModel<?>) (Object) this, who);
        com.halcyon.client.BoneDoorRenderer.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        com.halcyon.client.Donors.pose((HumanoidModel<?>) (Object) this, who);
        com.halcyon.client.Puzzles.pose((HumanoidModel<?>) (Object) this, who);
        com.halcyon.client.TrialView.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
        CureRenderer.pose((HumanoidModel<?>) (Object) this, who, age - who.tickCount);
    }
}
