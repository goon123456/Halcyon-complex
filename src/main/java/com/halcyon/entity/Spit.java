package com.halcyon.entity;

import com.halcyon.deco.Puddle;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** What the Paunch has to bring up. There is always bile. Each of the others is in one of its sacs, in this order, until that is open. */
public enum Spit {
    /** What it is mostly full of. */
    BILE(3, 0xC8AC3A),
    /** Eats what they wear, and stays on the floor. */
    ACID(4, 0x86D21C),
    /** Hardly hurts, but nobody gets through it in a hurry. */
    PHLEGM(2, 0xE4DCB0),
    /** Heavy, and in their eyes. */
    BLOOD(5, 0x8A0C0E),
    /** People, as far as it had got with them. */
    BROOD(2, 0xD08A72);

    public final float damage;
    /** What it is tinted with where it is drawn. */
    public final int colour;

    Spit(float damage, int colour) {
        this.damage = damage;
        this.colour = colour;
    }

    static boolean prey(@Nullable net.minecraft.world.entity.Entity e) {
        return e instanceof Player p && p.isAlive() && !Infection.spared(p) && p.level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** Somebody is hit by some of it, from this side. When there is nothing left of them to hurt, that is how they die. */
    boolean hit(Mob by, ServerPlayer p, float much, Vec3 way) {
        if (!prey(p) || !by.isAlive()) return false;
        if (p.getHealth() + p.getAbsorptionAmount() <= 2 && drown(by, p)) return true;
        p.invulnerableTime = 0;
        if (!p.hurt(p.damageSources().mobAttack(by), damage * much)) return false;
        PacketDistributor.sendToPlayer(p, new GorePayload(this == BLOOD ? 0.55f * much : 0.08f));
        Vec3 push = way.multiply(1, 0, 1).normalize().scale(this == BLOOD ? 0.42 * much : 0.10);
        p.push(push.x, this == BLOOD ? 0.12 : 0, push.z);
        p.hurtMarked = true;
        switch (this) {
            case BILE, BROOD -> {
                Infection.add(p, 0.004f);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false));
            }
            case ACID -> {
                for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack worn = p.getItemBySlot(slot);
                    if (!worn.isEmpty()) worn.hurtAndBreak(4, p, slot);
                }
                p.playSound(ModSounds.SPIT_HISS.get(), 0.7f, 1);
            }
            case PHLEGM -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2, false, false));
            case BLOOD -> {}
        }
        return true;
    }

    /** The end of them, unless something they carry will not have it. */
    static boolean drown(Mob by, ServerPlayer p) {
        if (p.isPassenger() || Prompts.frozen(p) && !(by instanceof Paunch)) return false;
        Prompts.cancel(by, p);
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(Paunch.DROWNED, by), Float.MAX_VALUE);
        if (p.isAlive() || Ending.begin(Ending.Kind.DROWNED, by, p) == null) return false;
        if (by instanceof Paunch paunch) paunch.had(p);
        if (by instanceof Cud cud) cud.had();
        return true;
    }

    /** What stays where it comes down. */
    void settle(ServerLevel level, @Nullable Mob by, Vec3 at, Direction on, float size) {
        if (on == Direction.DOWN) return;
        BlockPos floor = BlockPos.containing(at.add(0, 0.1, 0).add(Vec3.atLowerCornerOf(on.getNormal()).scale(0.1)));
        if (this == ACID || this == PHLEGM) {
            int n = Math.round(size * 5);
            for (int i = 0; i < n; i++) {
                double a = level.random.nextDouble() * Mth.TWO_PI, d = i == 0 ? 0 : level.random.nextDouble() * (0.5 + size * 1.3);
                Puddle.spill(level, floor.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d)), this == ACID);
            }
        } else if (this == BROOD && size > 0.7f && by != null) Cud.hatch(level, by, at);
    }
}
