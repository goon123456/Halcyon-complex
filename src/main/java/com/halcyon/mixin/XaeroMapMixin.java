package com.halcyon.mixin;

import com.halcyon.client.Jammed;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Static in the place of Xaero's Minimap in the Annex. usingFBO comes after it has made sure that the map is on. */
@Pseudo
@Mixin(targets = "xaero.common.minimap.MinimapProcessor", remap = false)
public abstract class XaeroMapMixin {
    @Inject(method = "onRender", require = 0, cancellable = true, at = @At(value = "INVOKE", target = "Lxaero/common/minimap/MinimapInterface;usingFBO()Z"))
    private void halcyon$jammed(GuiGraphics gui, int x, int y, int width, int height, double scale, int size, int box, float partial, @org.spongepowered.asm.mixin.injection.Coerce Object buffers, CallbackInfo ci) {
        if (!Jammed.on()) return;
        Jammed.draw(gui, x, y, box, box, Jammed.XAERO_ROUND.get());
        ci.cancel();
    }
}
