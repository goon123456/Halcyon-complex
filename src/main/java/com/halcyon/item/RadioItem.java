package com.halcyon.item;

import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** A handheld radio. Use it to switch it on or off, sneak and use it for the next channel. It works from anywhere in the bag: see Radios. */
public class RadioItem extends Item {
    public static final int CHANNELS = 8;

    public RadioItem(Properties properties) {
        super(properties);
    }

    public static boolean on(ItemStack stack) {
        return stack.getItem() instanceof RadioItem && stack.getOrDefault(ModComponents.LIT, false);
    }

    public static int channel(ItemStack stack) {
        return Math.clamp(stack.getOrDefault(ModComponents.CHANNEL, 1), 1, CHANNELS);
    }

    /** The radio somebody listens and talks with: one that is on, in the hands before the bag. Empty if there is none. */
    public static ItemStack carried(Player player) {
        for (InteractionHand hand : InteractionHand.values()) if (on(player.getItemInHand(hand))) return player.getItemInHand(hand);
        Inventory all = player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (on(all.getItem(i))) return all.getItem(i);
        return ItemStack.EMPTY;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.consume(stack);
        if (player.isSecondaryUseActive() && on(stack)) {
            stack.set(ModComponents.CHANNEL, channel(stack) % CHANNELS + 1);
            sound(player, ModSounds.RADIO_CHANNEL.get());
        } else {
            boolean on = !on(stack);
            Inventory all = player.getInventory();
            for (int i = 0; i < all.getContainerSize(); i++) if (on(all.getItem(i))) all.getItem(i).set(ModComponents.LIT, false); // one is enough
            stack.set(ModComponents.LIT, on);
            sound(player, (on ? ModSounds.RADIO_ON : ModSounds.RADIO_OFF).get());
        }
        player.displayClientMessage(on(stack) ? Component.translatable("item.halcyon.radio.channel", channel(stack)) : Component.translatable("item.halcyon.radio.off"), true);
        return InteractionResultHolder.consume(stack);
    }

    private static void sound(Player player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, player.getSoundSource(), 0.4f, 1);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add((on(stack) ? Component.translatable("item.halcyon.radio.channel", channel(stack)) : Component.translatable("item.halcyon.radio.off")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.halcyon.radio.about", Component.keybind("key.halcyon.radio")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.halcyon.radio.use").withStyle(ChatFormatting.GRAY));
        if (!ModList.get().isLoaded("voicechat")) lines.add(Component.translatable("item.halcyon.radio.needs").withStyle(ChatFormatting.RED));
    }
}
