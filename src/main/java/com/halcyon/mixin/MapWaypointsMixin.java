package com.halcyon.mixin;

import com.halcyon.client.Jammed;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The marks that map mods put in the world itself, seen through walls. With the map jammed, those would still show the way. */
@Pseudo
@Mixin(targets = {
        "xaero.hud.minimap.element.render.world.MinimapElementWorldRendererHandler", // render
        "journeymap.client.event.handlers.WaypointBeaconHandler", // onRenderWaypoints
        "com.mamiyaotaru.voxelmap.util.WaypointContainer", // renderWaypoints
        "dev.ftb.mods.ftbchunks.client.FTBChunksClient" // renderWorldLast
}, remap = false)
public abstract class MapWaypointsMixin {
    @Inject(method = {"render", "onRenderWaypoints", "renderWaypoints", "renderWorldLast"}, require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$jammed(CallbackInfo ci) {
        if (Jammed.on()) ci.cancel();
    }
}
