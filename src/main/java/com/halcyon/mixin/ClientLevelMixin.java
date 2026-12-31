package com.halcyon.mixin;

import com.halcyon.client.Changes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The skin over the walls and the map of what stops light are only made anew where something is different. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void halcyon$block(BlockPos pos, BlockState was, BlockState is, int flags, CallbackInfo info) {
        if (was != is) Changes.on(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4, true);
    }

    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
    private void halcyon$section(int x, int y, int z, CallbackInfo info) {
        Changes.on(x, y, z, true);
    }
}
