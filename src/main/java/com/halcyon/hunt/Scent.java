package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** What the Rosemaw breathes out. It does not hurt. It makes everything a little further away and leaves people in no hurry. Milk cures it. */
public final class Scent extends MobEffect {
    /** Breaths it takes before there is nothing but roses. */
    public static final int FULL = 3;

    public Scent() {
        super(MobEffectCategory.HARMFUL, 0xC25A78);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, Halcyon.id("scent"), -0.08, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** 0 to 3. */
    public static int depth(LivingEntity who) {
        MobEffectInstance e = who.getEffect(ModEffects.SCENT);
        return e == null ? 0 : Math.min(FULL, e.getAmplifier() + 1);
    }

    public static void breathe(LivingEntity who, LivingEntity from, int depth, int ticks) {
        who.addEffect(new MobEffectInstance(ModEffects.SCENT, ticks, Math.min(FULL, depth) - 1, false, false, true), from);
    }
}
