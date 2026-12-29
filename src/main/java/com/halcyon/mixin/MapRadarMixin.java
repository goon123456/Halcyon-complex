package com.halcyon.mixin;

import com.halcyon.compat.Maps;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every map mod asks the level for all entities in one place, and these are those places. Any that is not installed, or that has
 * moved in another version, is passed over: the map then shows our creatures, but the game still starts.
 */
@Pseudo
@Mixin(targets = {
        "xaero.hud.minimap.radar.state.RadarStateUpdater", // Xaero's Minimap, which the World Map takes its mobs from
        "xaero.common.minimap.radar.MinimapRadar", // the same before 2025
        "journeymap.client.model.entity.EntityHelper",
        "journeymap.client.model.EntityHelper", // the first betas of 6.0
        "com.mamiyaotaru.voxelmap.interfaces.AbstractRadar",
        "dev.ftb.mods.ftbchunks.client.FTBChunksClient",
        "com.charted.client.radar.Radar",
        "dev.diorama.render.Radar",
        "com.frikinjay.dungeonminimap.client.MinimapHud"
}, remap = false)
public abstract class MapRadarMixin {
    @ModifyExpressionValue(method = "*", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
    private static Iterable<Entity> halcyon$hidden(Iterable<Entity> all) {
        return Maps.shown(all);
    }
}
