package com.halcyon.mixin;

import com.halcyon.client.Filters;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A block that changes near somebody with a phobia filter on, on its way into what their own game knows. */
@Mixin(Level.class)
public abstract class ClientBlocksMixin {
    @ModifyVariable(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), argsOnly = true)
    private BlockState halcyon$filter(BlockState state, @Local(argsOnly = true) BlockPos pos) {
        Level self = (Level) (Object) this;
        return self.isClientSide ? Filters.swap(self, pos, state) : state;
    }
}
