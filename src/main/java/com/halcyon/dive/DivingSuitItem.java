package com.halcyon.dive;

import com.halcyon.Halcyon;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Suit, helmet and harness in one piece. It goes where a chestplate goes, and keeps out the cold and the weight of the water down there. */
public class DivingSuitItem extends ArmorItem {
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Halcyon.MODID);
    public static final Holder<ArmorMaterial> RUBBER = MATERIALS.register("diving", () -> {
        EnumMap<Type, Integer> defense = new EnumMap<>(Type.class);
        for (Type type : Type.values()) defense.put(type, type == Type.CHESTPLATE ? 4 : 1);
        return new ArmorMaterial(defense, 0, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(Halcyon.id("diving"))), 0, 0);
    });

    public DivingSuitItem(Properties properties) {
        super(RUBBER, Type.CHESTPLATE, properties);
    }
}
