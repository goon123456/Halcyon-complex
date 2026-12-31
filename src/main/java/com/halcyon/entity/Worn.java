package com.halcyon.entity;

import com.halcyon.compat.Trinkets;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * What somebody had on when they died. Their things are on the floor or in a grave a moment later, but their body still wears them.
 * This is only ever for looking at: nothing can be taken from it.
 */
public final class Worn {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** What is in a bag cannot be seen, and is not everybody's business. */
    private static final Set<String> INSIDE = Set.of("minecraft:container", "minecraft:bundle_contents", "minecraft:container_loot");
    /** Everybody who is near is told all of it, so there is an end to it. */
    private static final int MOST = 60_000;
    private static final Map<Player, CompoundTag> LAST = new WeakHashMap<>();

    private Worn() {}

    /** Before anything is dropped. */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player p && !p.level().isClientSide) LAST.put(p, of(p));
    }

    /** What they died in. */
    static CompoundTag last(Player who) {
        return LAST.getOrDefault(who, new CompoundTag());
    }

    /** What they have on now. */
    public static CompoundTag of(Player who) {
        CompoundTag all = armor(who);
        if (ModList.get().isLoaded("curios")) {
            Tag more = Trinkets.save(who);
            prune(more);
            if (more != null && more.sizeInBytes() < MOST) all.put("Curios", more);
        }
        return all;
    }

    /** Only what is in the four armor slots, by the name of the slot. */
    static CompoundTag armor(Player who) {
        CompoundTag all = new CompoundTag();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = who.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            Tag tag = stack.save(who.registryAccess());
            prune(tag);
            all.put(slot.getName(), tag);
        }
        return all;
    }

    /** Puts it on somebody who is only there to be drawn. */
    public static void dress(Player doll, CompoundTag worn) {
        for (EquipmentSlot slot : SLOTS) doll.setItemSlot(slot, ItemStack.parseOptional(doll.registryAccess(), worn.getCompound(slot.getName())));
        if (worn.contains("Curios") && ModList.get().isLoaded("curios")) Trinkets.load(doll, worn.get("Curios"));
    }

    private static void prune(Tag tag) {
        if (tag instanceof CompoundTag c) {
            INSIDE.forEach(c::remove);
            for (String key : c.getAllKeys()) prune(c.get(key));
        } else if (tag instanceof ListTag list) for (Tag t : list) prune(t);
    }
}
