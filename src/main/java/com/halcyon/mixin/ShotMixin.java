package com.halcyon.mixin;

import com.halcyon.hunt.Barrel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.entity.shooter.LivingEntityShoot;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Supplier;

/** Bullets leave the way the barrel points, not the way its owner looks. See hunt/Barrel.java. */
@Mixin(value = LivingEntityShoot.class, remap = false)
public abstract class ShotMixin {
    @WrapOperation(method = "shoot(Ljava/util/function/Supplier;Ljava/util/function/Supplier;JFZ)Lcom/tacz/guns/api/entity/ShootResult;", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/tacz/guns/api/item/gun/AbstractGunItem;shoot(Lcom/tacz/guns/entity/shooter/ShooterDataHolder;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;Ljava/util/function/Supplier;Lnet/minecraft/world/entity/LivingEntity;)V"))
    private void halcyon$barrel(AbstractGunItem gun, ShooterDataHolder data, ItemStack stack, Supplier<Float> pitch, Supplier<Float> yaw, LivingEntity shooter, Operation<Void> shoot) {
        Supplier<Float> up = () -> Barrel.turned(shooter, pitch.get(), yaw.get(), false), round = () -> Barrel.turned(shooter, pitch.get(), yaw.get(), true);
        shoot.call(gun, data, stack, up, round, shooter);
    }
}
