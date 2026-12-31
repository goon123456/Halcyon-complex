package com.halcyon.mixin;

import com.halcyon.deco.Rime;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Frost is too thin to stand on, so the game would ask the floor under it how slippery it is. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F"))
    private float halcyon$slip(float friction) {
        return friction < Rime.SLIP && Rime.under((LivingEntity) (Object) this) ? Rime.SLIP : friction;
    }
}
