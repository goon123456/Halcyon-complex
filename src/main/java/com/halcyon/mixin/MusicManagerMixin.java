package com.halcyon.mixin;

import com.halcyon.client.CurdledMusic;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The game still picks the tune and when to play it. We only change what comes out. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Redirect(method = "startPlaying", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;forMusic(Lnet/minecraft/sounds/SoundEvent;)Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;"))
    private SimpleSoundInstance halcyon$curdle(SoundEvent sound) {
        return CurdledMusic.of(sound);
    }
}
