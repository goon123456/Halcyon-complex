package com.halcyon.mixin;

import com.halcyon.lift.Lift;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * The game looks through every loaded chunk in every tick for up to 20 that are worth saving by now. With players on all 25 floors that is fifty thousand
 * chunks a tick, for next to nothing: an Annex floor is looked through twice a second instead. Chunks that unload and a server that stops save as ever.
 */
@Mixin(ChunkMap.class)
public class ChunkMapMixin {
    private static final int halcyon$EVERY = 10;
    @Shadow @Final ServerLevel level;

    @ModifyConstant(method = "processUnloads", constant = @Constant(intValue = 20))
    private int halcyon$lookNow(int most) {
        return !Lift.below(level) || Math.floorMod(level.getGameTime() + level.dimension().location().hashCode(), halcyon$EVERY) == 0 ? most : 0;
    }
}
