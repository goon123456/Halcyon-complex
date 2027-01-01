package com.halcyon.mixin;

import com.halcyon.Halcyon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The blood of the OppenCraft pack would come out of our creatures as well, red, on top of what they bleed themselves. Here it is told that they have none. */
@Pseudo
@Mixin(targets = "com.oppencraft.blood.BloodKind", remap = false)
public abstract class OppenBloodMixin {
    private static final int halcyon$NONE = 2;

    @Inject(method = "of", require = 0, cancellable = true, at = @At("HEAD"))
    private static void halcyon$ours(Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals(Halcyon.MODID)) cir.setReturnValue(halcyon$NONE);
    }
}
