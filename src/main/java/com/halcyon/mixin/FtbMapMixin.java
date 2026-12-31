package com.halcyon.mixin;

import com.halcyon.client.Jammed;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Static in the place of FTB Chunks' minimap in the Annex: just before it draws anything, when it has worked out where. */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbchunks.client.FTBChunksClient", remap = false)
public abstract class FtbMapMixin {
    @Inject(method = "renderHud", require = 0, cancellable = true, at = @At(value = "INVOKE", ordinal = 0, target = "Lcom/mojang/blaze3d/vertex/Tesselator;getInstance()Lcom/mojang/blaze3d/vertex/Tesselator;"))
    private void halcyon$jammed(GuiGraphics gui, DeltaTracker delta, CallbackInfo ci, @Local(index = 28) int size, @Local(index = 33) int x, @Local(index = 34) int y) {
        if (!Jammed.on()) return;
        Jammed.draw(gui, x, y, size, size, !Boolean.TRUE.equals(Jammed.look(halcyon$config(), "SQUARE_MINIMAP", "get()")));
        ci.cancel();
    }

    @org.spongepowered.asm.mixin.Unique
    private static Class<?> halcyon$config() {
        try {
            return Class.forName("dev.ftb.mods.ftbchunks.client.FTBChunksClientConfig");
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
