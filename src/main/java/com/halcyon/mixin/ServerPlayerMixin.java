package com.halcyon.mixin;

import com.halcyon.hunt.Away;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A teleport takes people off what they are on, and so does becoming a spectator, see {@link Away}. */
@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {
    @WrapOperation(method = {"teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", "setGameMode"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;stopRiding()V"))
    private void halcyon$off(ServerPlayer self, Operation<Void> stopRiding) {
        Away.off(self, () -> stopRiding.call(self));
    }

    /** What travels with somebody on it puts them down first. Whoever is still on something by now would be in one world and it in the other. */
    @Inject(method = "changeDimension", at = @At("HEAD"))
    private void halcyon$offToo(DimensionTransition to, CallbackInfoReturnable<Entity> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.isPassenger() && to.newLevel() != self.level()) Away.off(self, self::stopRiding);
    }
}
