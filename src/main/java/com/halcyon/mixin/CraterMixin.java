package com.halcyon.mixin;

import com.halcyon.facility.Annex;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Explosion Overhaul digs a crater of its own for every explosion, straight out of the chunk. What belongs to the facility stops it. */
@Pseudo
@Mixin(targets = "com.vinlanx.explosionoverhaul.AsyncCraterManager$Job", remap = false)
public class CraterMixin {
    @Shadow @Final private ServerLevel levelRef;

    @ModifyExpressionValue(method = "applyBatch", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float halcyon$holds(float hard, @Local(ordinal = 0) BlockPos pos, @Local(ordinal = 0) BlockState state) {
        return state.getBlock().defaultDestroyTime() >= 0 && Annex.holds(levelRef, pos, state) ? Float.MAX_VALUE : hard; // and the blast ends at it
    }
}
