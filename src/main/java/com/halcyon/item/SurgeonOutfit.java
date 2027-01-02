package com.halcyon.item;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModItems;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * What whoever runs the server wears to operate on people: a face, an apron, scrubs and boots, one for each place armor goes. Nothing gives them
 * out but the creative tab and /halcyon outfit: keep them out of every loot table and shop. It is as good as the best armor the game has, and never
 * wears out, so that nobody has to choose between how they look and staying alive. Drawn by client/SurgeonLook.
 */
public final class SurgeonOutfit {
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Halcyon.MODID);
    private static final Holder<ArmorMaterial> SKIN = MATERIALS.register("surgeon", () -> {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        defense.put(ArmorItem.Type.HELMET, 3);
        defense.put(ArmorItem.Type.CHESTPLATE, 8);
        defense.put(ArmorItem.Type.LEGGINGS, 6);
        defense.put(ArmorItem.Type.BOOTS, 3);
        defense.put(ArmorItem.Type.BODY, 0);
        return new ArmorMaterial(defense, 0, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(Halcyon.id("surgeon"))), 3, 0.1f);
    });

    private SurgeonOutfit() {}

    public static final class Piece extends ArmorItem {
        public Piece(Type type, Properties properties) {
            super(SKIN, type, properties.stacksTo(1).fireResistant().rarity(Rarity.EPIC));
        }
    }

    /** Whether they wear the piece that goes there. */
    public static boolean has(LivingEntity who, EquipmentSlot slot) {
        return who.getItemBySlot(slot).getItem() instanceof Piece;
    }

    /** All of it at once. What they had on goes into their pockets, or on the floor if those are full. */
    public static void wear(ServerPlayer player) {
        for (var item : List.of(ModItems.SURGEON_MASK, ModItems.SURGEON_APRON, ModItems.SURGEON_SCRUBS, ModItems.SURGEON_BOOTS)) {
            EquipmentSlot slot = item.get().getEquipmentSlot();
            if (has(player, slot)) continue;
            ItemStack had = player.getItemBySlot(slot).copy();
            player.setItemSlot(slot, new ItemStack(item.get()));
            if (!had.isEmpty()) player.getInventory().placeItemBackInInventory(had);
        }
        player.inventoryMenu.broadcastChanges();
    }
}
