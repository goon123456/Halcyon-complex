package com.halcyon.limb;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Somebody's arm. Its owner sews it on again with the hand they have left, or a friend who stands beside them does. */
public class ArmItem extends Item {
    public static final int LENGTH = 70;
    private static final double BESIDE = 3.5;

    public ArmItem(Properties properties) {
        super(properties);
    }

    /** Whoever is here to have it back: the one holding it, or somebody beside them. */
    @Nullable
    private static Player patient(Level level, LivingEntity holder, ItemStack stack) {
        Arms.Owner owner = Arms.Owner.of(stack);
        if (owner == null) return null;
        Player p = level.getPlayerByUUID(owner.id());
        return p != null && p.isAlive() && Arms.lost(p) && p.distanceToSqr(holder) < BESIDE * BESIDE ? p : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (patient(level, player, stack) == null) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int remaining) {
        if (level.isClientSide) return;
        Player p = patient(level, who, stack);
        if (p == null) {
            who.stopUsingItem();
            return;
        }
        int t = LENGTH - remaining;
        if (t % 12 != 4) return;
        level.playSound(null, p.getX(), p.getY() + 1.3, p.getZ(), ModSounds.ARM_SEW.get(), p.getSoundSource(), 1, 0.95f + level.random.nextFloat() * 0.1f);
        Blood.hit(p, shoulder(p), new Vec3(0, -0.3, 0), 2, Blood.Style.CUT);
    }

    private static Vec3 shoulder(Player p) {
        double side = Arms.side(p) == HumanoidArm.LEFT ? 0.33 : -0.33;
        return p.position().add(new Vec3(side, 1.35, 0).yRot(-p.yBodyRot * ((float) Math.PI / 180)));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        Player p = patient(level, who, stack);
        if (p == null || level.isClientSide) return stack;
        Arms.give(p);
        level.playSound(null, p.getX(), p.getY() + 1.3, p.getZ(), ModSounds.GORE_CRUNCH.get(), p.getSoundSource(), 0.8f, 1.4f);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 0, false, false, true));
        return ItemStack.EMPTY; // in creative too: there is only the one
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return LENGTH;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    /** It does not rot away while somebody is looking for it. */
    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;
    }

    @Override
    public Component getName(ItemStack stack) {
        Arms.Owner owner = Arms.Owner.of(stack);
        return owner == null || owner.name().isEmpty() ? super.getName(stack) : Component.translatable("item.halcyon.arm.of", owner.name());
    }
}
