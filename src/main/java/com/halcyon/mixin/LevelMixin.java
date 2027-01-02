package com.halcyon.mixin;

import com.halcyon.facility.Annex;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bullets that shoot out glass and creatures that break walls all come through here. */
@Mixin(Level.class)
public class LevelMixin {
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void halcyon$holds(BlockPos pos, boolean drops, Entity by, int depth, CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (Annex.holds(self, pos, self.getBlockState(pos))) cir.setReturnValue(false);
    }

    /** Some mods take a block away without asking anybody. Not for a site's doors and generators. */
    @Inject(method = "removeBlock", at = @At("HEAD"), cancellable = true)
    private void halcyon$keeps(BlockPos pos, boolean moving, CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (!self.isClientSide && Annex.keeps(self, pos, self.getBlockState(pos))) cir.setReturnValue(false);
    }
}
