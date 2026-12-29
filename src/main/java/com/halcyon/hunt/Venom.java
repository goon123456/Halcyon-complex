package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** What the Viper leaves in people. It slows them and closes their sight, and it never quite kills: the Viper wants to do that. Milk cures it. */
public final class Venom extends MobEffect {
    public static final ResourceKey<DamageType> SOURCE = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("venom"));
    /** Doses it takes before someone can hardly move. */
    public static final int FULL = 4;
    private static final int TICKS = 45 * 20;

    public Venom() {
        super(MobEffectCategory.HARMFUL, 0xA8C22A);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, Halcyon.id("venom"), -0.13, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** 0 to 4. */
    public static int doses(LivingEntity who) {
        MobEffectInstance e = who.getEffect(ModEffects.VENOM);
        return e == null ? 0 : Math.min(FULL, e.getAmplifier() + 1);
    }

    public static void inject(LivingEntity who, LivingEntity from) {
        who.addEffect(new MobEffectInstance(ModEffects.VENOM, TICKS, Math.min(FULL, doses(who) + 1) - 1, false, false, true), from);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % Math.max(30, 90 - 20 * amplifier) == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity who, int amplifier) {
        if (!who.level().isClientSide && who.getHealth() > 3) who.hurt(new DamageSource(who.level().registryAccess().holderOrThrow(SOURCE)), 1);
        return true;
    }
}
