package com.halcyon.mixin;

import com.halcyon.facility.Annex;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Explosions that other mods work out themselves, such as Superb Warfare's rockets, ask nobody which blocks may go. See {@link Annex#onExplosion}. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class BlockStateMixin {
    @Inject(method = "onExplosionHit", at = @At("HEAD"), cancellable = true)
    private void halcyon$holds(Level level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, CallbackInfo ci) {
        if (Annex.holds(level, pos, (BlockState) (Object) this)) ci.cancel();
    }

    /** As hard as bedrock, for Create's drills and the like, which break a block without any player and only ask this. */
    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void halcyon$hard(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (Annex.unbreakable(level, pos, (BlockState) (Object) this)) cir.setReturnValue(-1f);
    }
}
