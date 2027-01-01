package com.halcyon.mixin;

import com.halcyon.lift.Lift;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * What the game does for each of the 25 floors that somebody is on, and that is of no use there. Its own mobs never spawn in the Annex, whose biome has none,
 * but it went looking for a place for them in every chunk and every tick all the same: about 40% of what a server with players on every floor had to do.
 * Residents and the others put creatures there by themselves and never come through here.
 */
@Mixin(ServerChunkCache.class)
public class ServerChunkCacheMixin {
    /** So far everything there is loaded, in chunks: the fog ends after 46 blocks, and nothing of ours reaches further than 90. */
    private static final int halcyon$FAR = 8;
    @Shadow @Final ServerLevel level;

    @ModifyVariable(method = "setSpawnSettings", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean halcyon$noMonsters(boolean spawn) {
        return spawn && !Lift.below(level);
    }

    @ModifyVariable(method = "setSpawnSettings", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private boolean halcyon$noAnimals(boolean spawn) {
        return spawn && !Lift.below(level);
    }

    @ModifyVariable(method = "setViewDistance", at = @At("HEAD"), argsOnly = true)
    private int halcyon$view(int chunks) {
        return Lift.below(level) ? Math.min(chunks, halcyon$FAR) : chunks;
    }

    @ModifyVariable(method = "setSimulationDistance", at = @At("HEAD"), argsOnly = true)
    private int halcyon$simulation(int chunks) {
        return Lift.below(level) ? Math.min(chunks, halcyon$FAR) : chunks;
    }
}
