package com.halcyon.mixin;

import com.halcyon.alive.Scar;
import com.halcyon.deco.Rime;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Two small things that the game asks the blocks about, and that are not blocks. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    /** Frost is too thin to stand on, so the game would ask the floor under it how slippery it is. */
    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F"))
    private float halcyon$slip(float friction) {
        return friction < Rime.SLIP && Rime.under((LivingEntity) (Object) this) ? Rime.SLIP : friction;
    }

    /** Nobody sees through a hallway that has healed shut. */
    @ModifyReturnValue(method = "hasLineOfSight", at = @At("RETURN"))
    private boolean halcyon$behindFlesh(boolean sees, Entity other) {
        return sees && !Scar.between((LivingEntity) (Object) this, other);
    }
}
