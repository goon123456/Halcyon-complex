package com.halcyon.dive;

import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A bang stick: a pole with a chamber at its end, which fires its one cartridge into whatever it is pushed against. It is not a gun to
 * the water, since nothing has to travel through it. Using it with a round in the pack loads it again, which takes both hands a while.
 */
public class BangStickItem extends Item {
    public static final float BLAST = 38;
    private static final int LOADING = 34;

    public BangStickItem(Properties properties) {
        super(properties);
    }

    public static boolean loaded(ItemStack stack) {
        return stack.getOrDefault(ModComponents.LOADED.get(), false);
    }

    public static ItemStack loadedStack() {
        ItemStack stack = new ItemStack(ModItems.BANG_STICK.get());
        stack.set(ModComponents.LOADED.get(), true);
        return stack;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!loaded(stack) || !(attacker.level() instanceof ServerLevel level)) return true;
        stack.set(ModComponents.LOADED.get(), false);
        target.invulnerableTime = 0;
        target.hurt(attacker instanceof Player player ? level.damageSources().playerAttack(player) : level.damageSources().mobAttack(attacker), BLAST);
        level.playSound(null, target.getX(), target.getY(0.5), target.getZ(), ModSounds.DIVE_BANG.get(), SoundSource.PLAYERS, 2.2f, 0.95f + level.random.nextFloat() * 0.1f);
        boolean wet = target.isInWater();
        level.sendParticles(wet ? ParticleTypes.BUBBLE : ParticleTypes.SMOKE, target.getX(), target.getY(0.5), target.getZ(), 34, 0.35, 0.35, 0.35, wet ? 0.4 : 0.03);
        level.sendParticles(ParticleTypes.FLASH, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (loaded(stack) || !Diving.has(player, ModItems.POWERHEAD_ROUND.get())) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity by) {
        if (level.isClientSide || !(by instanceof Player player)) return stack;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack round = player.getInventory().getItem(i);
            if (!round.is(ModItems.POWERHEAD_ROUND.get())) continue;
            round.shrink(1);
            stack.set(ModComponents.LOADED.get(), true);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.DIVE_LOAD.get(), SoundSource.PLAYERS, 0.8f, 1);
            break;
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity by) {
        return LOADING;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slot) {
        return slot || !from.is(to.getItem());
    }
}
