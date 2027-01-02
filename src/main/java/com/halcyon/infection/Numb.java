package com.halcyon.infection;

import com.halcyon.registry.ModEffects;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** How little somebody feels. Nothing says so on the screen: they scream less on a table, their own hand shakes less, and they stay awake. */
public final class Numb extends MobEffect {
    /** What it comes from, weakest first. The strongest counts, and a weaker one that lasts longer is still there afterwards. */
    public enum Dose {
        PILLS(0.45f, 20 * 240), INJECTOR(0.8f, 20 * 180), DRIP(1, 20 * 20);

        private final float numb;
        private final int ticks;

        Dose(float numb, int ticks) {
            this.numb = numb;
            this.ticks = ticks;
        }

        public void give(LivingEntity to) {
            to.addEffect(new MobEffectInstance(ModEffects.NUMB, ticks, ordinal(), false, false, false));
        }
    }

    public Numb() {
        super(MobEffectCategory.BENEFICIAL, 0xB082CE);
    }

    /** 0 to 1: 0 feels all of it, and 1 nothing at all. Of other players only the server knows. */
    public static float of(@Nullable LivingEntity who) {
        MobEffectInstance e = who == null ? null : who.getEffect(ModEffects.NUMB);
        return e == null ? 0 : Dose.values()[Math.min(e.getAmplifier(), Dose.values().length - 1)].numb;
    }

    /** Out of pain, in their own voice: quieter the less they feel, and then no more than a breath. */
    public static void cry(ServerPlayer who, SoundEvent sound, SoundEvent breath, float volume, float pitch) {
        float numb = of(who);
        if (numb < 0.7f) com.halcyon.entity.Fallen.voice(who, sound, volume * (1 - numb), pitch - 0.1f * numb);
        else if (numb < 0.95f || who.getRandom().nextInt(3) == 0) com.halcyon.entity.Fallen.voice(who, breath, 0.45f, 0.85f);
    }
}
