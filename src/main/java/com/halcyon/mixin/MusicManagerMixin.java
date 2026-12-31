package com.halcyon.mixin;

import com.halcyon.client.CurdledMusic;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game still picks the tune and when to play it, but for the first one in the Annex. We only change what comes out. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Shadow private int nextSongDelay;
    @Unique private boolean halcyon$below;

    /** The game can leave 20 minutes between tunes. The first one down there comes within half a minute, or nobody would notice the change. */
    @Inject(method = "tick", at = @At("HEAD"))
    private void halcyon$arrive(CallbackInfo ci) {
        boolean below = CurdledMusic.here();
        if (below && !halcyon$below) nextSongDelay = Math.min(nextSongDelay, 600);
        halcyon$below = below;
    }

    @Redirect(method = "startPlaying", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;forMusic(Lnet/minecraft/sounds/SoundEvent;)Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;"))
    private SimpleSoundInstance halcyon$curdle(SoundEvent sound) {
        return CurdledMusic.of(sound);
    }
}
