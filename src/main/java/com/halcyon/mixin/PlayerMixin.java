package com.halcyon.mixin;

import com.halcyon.deco.Crawl;
import com.halcyon.lift.Seat;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In a duct there is only one way to be, and without legs too. */
@Mixin(Player.class)
public class PlayerMixin {
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void halcyon$crawl(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.getForcedPose() != null || !Crawl.flat(self) && !com.halcyon.limb.Body.crawls(self)) return;
        self.setPose(Pose.SWIMMING);
        ci.cancel();
    }

    /** Sneaking keeps people back from an edge. In a shaft it is how they go down. */
    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void halcyon$noEdge(CallbackInfoReturnable<Boolean> cir) {
        if (Crawl.flat((Player) (Object) this)) cir.setReturnValue(false);
    }

    /** On a bench it is the bench that says whether and how they get up. */
    @Inject(method = "wantsToStopRiding", at = @At("RETURN"), cancellable = true)
    private void halcyon$getUp(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !(((Player) (Object) this).getVehicle() instanceof Seat seat)) return;
        seat.asked();
        cir.setReturnValue(false);
    }
}
