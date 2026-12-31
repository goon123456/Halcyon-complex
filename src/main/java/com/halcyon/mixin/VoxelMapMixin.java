package com.halcyon.mixin;

import com.halcyon.client.Jammed;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Static in the place of VoxelMap's minimap in the Annex. It is drawn when VoxelMap has put its own picture, now empty, on the screen. */
@Pseudo
@Mixin(targets = "com.mamiyaotaru.voxelmap.Map", remap = false)
public abstract class VoxelMapMixin {
    /** Left, top and size of the map, or a size of 0 for the whole screen. */
    @Unique private float[] halcyon$place;

    @Inject(method = "renderMap", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$corner(@Coerce Object pass, Matrix4fStack stack, int x, int y, int scale, float unit, CallbackInfo ci) {
        if (!Jammed.on()) return;
        halcyon$place = new float[]{(x - 32) * unit, (y - 32) * unit, 64 * unit};
        ci.cancel();
    }

    @Inject(method = "renderMapFull", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$full(CallbackInfo ci) {
        if (!Jammed.on()) return;
        halcyon$place = new float[3];
        ci.cancel();
    }

    @Inject(method = {"drawArrow", "drawDirections", "showCoords"}, require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$nothing(CallbackInfo ci) {
        if (Jammed.on()) ci.cancel();
    }

    @Inject(method = "drawMinimap", require = 0, at = @At("RETURN"))
    private void halcyon$jammed(GuiGraphics gui, CallbackInfo ci) {
        float[] at = halcyon$place;
        halcyon$place = null;
        if (at == null) return;
        if (at[2] == 0) Jammed.draw(gui, 0, 0, gui.guiWidth(), gui.guiHeight(), false);
        else Jammed.draw(gui, at[0], at[1], at[2], at[2], Boolean.FALSE.equals(Jammed.look(this, "options", "squareMap")));
    }
}
