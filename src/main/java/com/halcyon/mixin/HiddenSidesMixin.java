package com.halcyon.mixin;

import com.halcyon.Halcyon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Our blocks that cover nothing, such as pallets and growths, say so in their shape too. The game never asks them, but More Culling does: it took the
 * outline for a solid side and left out the floor under a pallet and the wall behind a growth, so one saw through the ground.
 */
@Mixin(BlockBehaviour.class)
public abstract class HiddenSidesMixin {
    @Inject(method = "getOcclusionShape", at = @At("HEAD"), cancellable = true)
    private void halcyon$hidesNothing(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        if (!state.canOcclude() && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Halcyon.MODID)) cir.setReturnValue(Shapes.empty());
    }
}
