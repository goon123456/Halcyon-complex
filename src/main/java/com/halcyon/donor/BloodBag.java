package com.halcyon.donor;

import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Somebody else's blood, with what kind it is written on it. */
public class BloodBag extends Item {
    public BloodBag(Properties properties) {
        super(properties);
    }

    public static int type(ItemStack stack) {
        return stack.getOrDefault(ModComponents.BLOOD, 0) & 7;
    }

    public static ItemStack of(int type) {
        ItemStack bag = new ItemStack(ModItems.BLOOD_BAG.get());
        bag.set(ModComponents.BLOOD, type & 7);
        return bag;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.halcyon.blood_bag.of", BloodType.NAMES[type(stack)]);
    }
}
