package com.halcyon.infection;

import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** An injector with one dose in it. The dose takes everything the lacquer has done with it, if there is time to stand there and push. */
public class CureItem extends Item {
    /** Ticks into it: the cap comes off, the needle goes in, the dose is all in, the needle comes out, and the hands are down again. */
    public static final int UNCAP = 13, STAB = 28, DRAINED = 50, PULL = 53, LENGTH = 66;

    public CureItem(Properties properties) {
        super(properties);
    }

    public static boolean spent(ItemStack stack) {
        return stack.getOrDefault(ModComponents.SPENT, false);
    }

    /** How far someone is into using one, in ticks, or -1. */
    public static float progress(LivingEntity who, float partial) {
        if (!who.isUsingItem() || !(who.getUseItem().getItem() instanceof CureItem)) return -1;
        return Math.max(0, LENGTH - who.getUseItemRemainingTicks() - 1 + partial);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (spent(stack)) return InteractionResultHolder.pass(stack);
        if (!player.isCreative() && !(level.isClientSide ? com.halcyon.client.Senses.infected() : Infection.get(player) > 0)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.halcyon.cure.clean"), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int remaining) {
        switch (LENGTH - remaining) {
            case UNCAP -> sound(level, who, ModSounds.CURE_UNCAP.get(), 0.7f);
            case STAB -> sound(level, who, ModSounds.CURE_STAB.get(), 0.9f);
            case STAB + 2 -> sound(level, who, ModSounds.CURE_FLOW.get(), 0.7f);
            case DRAINED -> {
                sound(level, who, ModSounds.CURE_RELIEF.get(), 0.9f);
                if (who instanceof ServerPlayer player) inject(player, stack);
            }
            case PULL -> sound(level, who, ModSounds.CURE_PULL.get(), 0.7f);
            default -> {}
        }
    }

    /** Everyone else hears it from the server. The one using it hears it from their own game, in time with their hands. */
    private static void sound(Level level, LivingEntity who, SoundEvent sound, float volume) {
        level.playSound(who instanceof Player p ? p : null, who.getX(), who.getY() + 1.2, who.getZ(), sound, who.getSoundSource(), volume, 1f);
    }

    /** The same item stays in the hand, only empty, so nothing interrupts the rest of the movement. */
    protected void inject(ServerPlayer player, ItemStack stack) {
        Infection.set(player, 0f);
        com.halcyon.hunt.Burrow.poison(player);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 0, false, false, true));
        empty(player, stack);
    }

    protected static void empty(ServerPlayer player, ItemStack stack) {
        if (!player.isCreative()) stack.set(ModComponents.SPENT, true);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return LENGTH;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.CUSTOM;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(old, now);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return super.getDescriptionId(stack) + (spent(stack) ? ".spent" : "");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId(stack) + ".about").withStyle(ChatFormatting.GRAY));
    }
}
