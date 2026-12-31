package com.halcyon.mixin;

import com.halcyon.client.LastMoments;
import com.halcyon.client.Torn;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Someone who has been pulled in half goes on seeing from the upper half for a while, and a death has its own views. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow private boolean detached;

    @Inject(method = "setup", at = @At("TAIL"))
    private void halcyon$torn(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        Vec3 vent = detached ? null : com.halcyon.client.Vents.view(entity, ((Camera) (Object) this).getPosition(), partial);
        if (vent != null) setPosition(vent);
        if (!detached) Torn.camera(entity, partial, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.Sickness.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.Daylight.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.SurgeryView.camera(partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.CureRenderer.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.HideView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.BoardingView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.PartingView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        if (!detached) com.halcyon.client.TrialView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        com.halcyon.client.ShowingView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
        com.halcyon.client.RushView.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
            this.detached = com.halcyon.client.RushView.outside(); // so that they are drawn themselves
        });
        LastMoments.camera(entity, partial, (Camera) (Object) this, (at, yaw, pitch, roll) -> {
            setRotation(yaw, pitch, roll);
            setPosition(at);
        });
    }
}
