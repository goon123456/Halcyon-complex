package com.halcyon.dive;

import com.halcyon.registry.ModComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A steel bottle of air. Whoever wears the diving suit breathes from it under water. It is filled at an air station. */
public class AirTankItem extends Item {
    /** Eight minutes, in ticks. */
    public static final int FULL = 8 * 60 * 20;
    /** From here on it warns. */
    public static final int LOW = 90 * 20;

    public AirTankItem(Properties properties) {
        super(properties);
    }

    public static int air(ItemStack stack) {
        return stack.getItem() instanceof AirTankItem ? Mth.clamp(stack.getOrDefault(ModComponents.AIR, FULL), 0, FULL) : 0;
    }

    public static void set(ItemStack stack, int air) {
        stack.set(ModComponents.AIR, Mth.clamp(air, 0, FULL));
    }

    public static ItemStack full() {
        ItemStack stack = new ItemStack(com.halcyon.registry.ModItems.AIR_TANK.get());
        set(stack, FULL);
        return stack;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return air(stack) < FULL;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * air(stack) / FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return air(stack) <= LOW ? 0xD8402A : 0x7FD6E8;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int seconds = air(stack) / 20;
        lines.add(Component.translatable("item.halcyon.air_tank.left", String.format("%d:%02d", seconds / 60, seconds % 60)).withStyle(air(stack) <= LOW ? ChatFormatting.RED : ChatFormatting.AQUA));
    }
}
