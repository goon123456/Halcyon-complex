package com.halcyon.infection;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Burns some of the lacquer out of you. It does not feel good, and it never gets all of a bad case. */
public class SolventItem extends Item {
    /** How much of the way to the end one bottle takes back: about three minutes. Only the Cure clears everything. */
    public static final float STRENGTH = 0.25f;

    public SolventItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            Infection.set(player, Infection.get(player) - STRENGTH);
            com.halcyon.hunt.Burrow.poison(player);
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 0, false, false, true));
            level.playSound(null, player.blockPosition(), SoundEvents.LAVA_EXTINGUISH, player.getSoundSource(), 0.5f, 0.7f);
        }
        if (entity instanceof Player player) stack.consume(1, player);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.halcyon.solvent.about", Math.round(STRENGTH * 100)).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 48;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }
}
