package com.halcyon.mixin;

import com.halcyon.client.Jammed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Static in the place of JourneyMap's minimap in the Annex. */
@Pseudo
@Mixin(targets = "journeymap.client.ui.minimap.MiniMap", remap = false)
public abstract class JourneyMapMixin {
    @Inject(method = "drawMap(Lnet/minecraft/client/gui/GuiGraphics;Z)V", require = 0, cancellable = true, at = @At("HEAD"))
    private void halcyon$jammed(GuiGraphics gui, boolean preview, CallbackInfo ci) {
        if (!Jammed.on()) return;
        ci.cancel();
        Object at = Jammed.look(this, "getDisplayVars()");
        if (halcyon$shown() && Jammed.look(at, "minimapWidth") instanceof Integer w && Jammed.look(at, "minimapHeight") instanceof Integer h
                && Jammed.look(at, "textureX") instanceof Integer x && Jammed.look(at, "textureY") instanceof Integer y) {
            float unit = gui.guiWidth() / (float) Minecraft.getInstance().getWindow().getScreenWidth(); // it counts in pixels
            Jammed.draw(gui, x * unit, y * unit, w * unit, h * unit, String.valueOf(Jammed.look(at, "getShape()")).equals("Circle"));
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean halcyon$shown() {
        try {
            return Boolean.TRUE.equals(Jammed.look(Class.forName("journeymap.client.JourneymapClient"), "getInstance()", "getStateHandler()", "isMinimapEnabled()"));
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
