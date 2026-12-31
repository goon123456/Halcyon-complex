package com.halcyon.mixin;

import com.halcyon.client.RadioKey;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * For people whose voice chat only listens while a key is held: the radio's key does as well. Without this they would have to hold both.
 * If the voice chat mod is not there, or has moved this in another version, it is passed over.
 */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.PTTKeyHandler", remap = false)
public abstract class PushToTalkMixin {
    @ModifyReturnValue(method = {"isPTTDown", "isAnyDown"}, require = 0, at = @At("RETURN"))
    private boolean halcyon$radio(boolean down) {
        return down || RadioKey.talking();
    }
}
