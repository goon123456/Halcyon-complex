package com.halcyon.item;

import com.halcyon.network.FlashlightPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Shines where its owner looks, from the hand, or clipped to the chest when the hands are full. The beam is drawn by client/Lights.java. */
public class FlashlightItem extends Item {
    public FlashlightItem(Properties properties) {
        super(properties);
    }

    public static boolean lit(ItemStack stack) {
        return stack.getItem() instanceof FlashlightItem && stack.getOrDefault(ModComponents.LIT, false);
    }

    private static void flip(Player player, ItemStack stack) {
        boolean on = !lit(stack);
        Inventory all = player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (lit(all.getItem(i))) all.getItem(i).set(ModComponents.LIT, false); // one is enough
        stack.set(ModComponents.LIT, on);
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.FLASHLIGHT.get(), player.getSoundSource(), 0.5f, on ? 1.05f : 0.92f);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) flip(player, stack);
        return InteractionResultHolder.consume(stack);
    }

    /** The key: the one that is on, or else the one in the hands, or else the first in the bag. */
    public static void onKey(FlashlightPayload payload, IPayloadContext context) {
        Player player = context.player();
        if (player.isSpectator() || !player.isAlive()) return;
        ItemStack best = ItemStack.EMPTY;
        Inventory all = player.getInventory();
        for (int i = all.getContainerSize() - 1; i >= 0; i--) if (all.getItem(i).getItem() instanceof FlashlightItem && !lit(best)) best = all.getItem(i);
        for (InteractionHand hand : InteractionHand.values()) if (player.getItemInHand(hand).getItem() instanceof FlashlightItem && !lit(best)) best = player.getItemInHand(hand);
        if (!best.isEmpty()) flip(player, best);
    }

    /** Others cannot see into a bag, so they are told when something in it shines. */
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean on = false;
        if (!player.isSpectator() && player.isAlive()) for (int i = 0; i < player.getInventory().getContainerSize() && !on; i++) on = lit(player.getInventory().getItem(i));
        if (on != player.getData(ModAttachments.SHINING)) player.setData(ModAttachments.SHINING, on);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.halcyon.flashlight.about", Component.keybind("key.halcyon.flashlight")).withStyle(ChatFormatting.GRAY));
    }
}
