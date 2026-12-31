package com.halcyon.command;

import com.halcyon.compat.Trinkets;
import com.halcyon.infection.CureItem;
import com.halcyon.registry.ModItems;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.util.AttachmentDataUtils;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

/**
 * What somebody carries to try the mod out: guns, armour, medicine, tools, and each thing in the same slot every time.
 * Much of it is from other mods. Whatever is not installed is left out.
 */
final class TestKit {
    private TestKit() {}

    private static final String ARMOUR = "packengine:fracturepoint_beta7_";
    private static final int FEET = 36, LEGS = 37, CHEST = 38, HEAD = 39; // where Inventory keeps what is worn

    /** Hands it over. Asking again fills up what was used, and nothing somebody already had is lost. Returns the names of what is not installed. */
    static List<String> give(ServerPlayer player) {
        List<String> missing = new ArrayList<>();
        put(player, HEAD, item(ARMOUR + "nvg_helmet", 1, missing));
        put(player, CHEST, item(ARMOUR + "chestplate", 1, missing));
        put(player, LEGS, item(ARMOUR + "leggings", 1, missing));
        put(player, FEET, item(ARMOUR + "boots", 1, missing));

        if (ModList.get().isLoaded("curios")) {
            wear(player, "mask", item(player, "packengine:fracturepoint_ratnik_pmk-4", "{'minecraft:custom_data':{FilterLeft:300}}", missing)); // a full filter
            wear(player, "uniform", item(ARMOUR + "uniform", 1, missing));
            wear(player, "shoulderpads", item(ARMOUR + "shoulderpads", 1, missing));
            wear(player, "back", item(player, "packengine:fracturepoint_iz_backpack_ops", "{'fracturepoint:fitted':{backpack_upgrade:[{item:{id:'fracturepoint:backpack_upgrade_tier3',count:1},slot:0}]}}", missing));
        }

        put(player, 0, gun(player, "tacz:fn_evolys", Map.of(
                AttachmentType.EXTENDED_MAG, "tacz:extended_mag_3",
                AttachmentType.GRIP, "tacz:grip_vertical_ranger",
                AttachmentType.STOCK, "tacz:stock_m4ss",
                AttachmentType.MUZZLE, "tacz:muzzle_silencer_ursus",
                AttachmentType.SCOPE, "tacz:sight_coyote"), missing));
        put(player, 1, gun(player, "tacz:glock_17", Map.of(), missing));
        put(player, 3, item("superbwarfare:hand_grenade", 16, missing));
        put(player, 5, item("superbwarfare:medical_kit", 16, missing));
        put(player, 6, item("fracturepoint:fsb_shield", 1, missing));
        put(player, 7, new ItemStack(Items.COOKED_BEEF, 64));
        put(player, 8, item("packengine:fracturepoint_propital", 1, missing));

        put(player, 15, item("packengine:fracturepoint_steel_plate_level_iii", 2, missing));
        put(player, 16, new ItemStack(Items.IRON_PICKAXE));
        put(player, 17, ammo(missing));
        put(player, 24, new ItemStack(ModItems.CURE.get()));
        put(player, 22, new ItemStack(ModItems.ADRENALINE.get()));
        put(player, 23, new ItemStack(ModItems.TRAUMA_KIT.get(), 2));
        put(player, 14, new ItemStack(ModItems.BONE_SAW.get()));
        put(player, 25, new ItemStack(Items.IRON_AXE));
        put(player, 26, item("superbwarfare:drone", 1, missing));
        put(player, 33, new ItemStack(ModItems.FLASHLIGHT.get()));
        put(player, 34, item("packengine:fracturepoint_gas_filter", 3, missing));
        put(player, 35, item("superbwarfare:monitor", 1, missing));
        player.inventoryMenu.broadcastChanges();
        return missing;
    }

    private static void put(ServerPlayer player, int slot, ItemStack stack) {
        if (stack.isEmpty()) return;
        Inventory all = player.getInventory();
        ItemStack had = all.getItem(slot);
        if (same(had, stack)) {
            if (had.isStackable()) had.setCount(Math.max(had.getCount(), stack.getCount()));
            return; // armour keeps its plates, a gun what is fitted to it, a monitor its drone
        }
        all.setItem(slot, stack);
        if (!had.isEmpty()) all.placeItemBackInInventory(had); // drops it if there is no room
    }

    /** The same, for one of the slots Curios adds. What is worn there already stays on: a backpack may be full. */
    private static void wear(ServerPlayer player, String slot, ItemStack stack) {
        if (!stack.isEmpty()) Trinkets.wear(player, slot, stack);
    }

    private static boolean same(ItemStack had, ItemStack stack) {
        if (!ItemStack.isSameItem(had, stack)) return false;
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun != null) return gun.getGunId(had).equals(gun.getGunId(stack));
        if (stack.getItem() instanceof IAmmoBox box) return box.isAllTypeCreative(had);
        return !(stack.getItem() instanceof CureItem) || ItemStack.isSameItemSameComponents(had, stack); // a spent one is no use
    }

    private static ItemStack item(String id, int count, List<String> missing) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(i -> new ItemStack(i, count)).orElseGet(() -> {
            missing.add(id);
            return ItemStack.EMPTY;
        });
    }

    /** With parts written the way they are saved. Without them, if that mod has changed how it writes them. */
    private static ItemStack item(ServerPlayer player, String id, String parts, List<String> missing) {
        ItemStack plain = item(id, 1, missing);
        if (plain.isEmpty()) return plain;
        try {
            return DataComponentPatch.CODEC.parse(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseTag(parts)).result().map(patch -> {
                plain.applyComponents(patch);
                return plain;
            }).orElse(plain);
        } catch (CommandSyntaxException e) {
            return plain;
        }
    }

    /** Loaded, with those parts on it. TaCZ is always there, but a server can take guns and parts out of it. */
    private static ItemStack gun(ServerPlayer player, String id, Map<AttachmentType, String> parts, List<String> missing) {
        ResourceLocation name = ResourceLocation.parse(id);
        return TimelessAPI.getCommonGunIndex(name).map(index -> {
            List<FireMode> modes = index.getGunData().getFireModeSet();
            GunItemBuilder builder = GunItemBuilder.create().setId(name).setAmmoInBarrel(true).setFireMode(modes.contains(FireMode.AUTO) ? FireMode.AUTO : modes.getFirst());
            parts.forEach((type, part) -> {
                ResourceLocation fitted = ResourceLocation.parse(part);
                if (TimelessAPI.getCommonAttachmentIndex(fitted).isPresent()) builder.putAttachment(type, fitted);
                else missing.add(part);
            });
            ItemStack gun = builder.build(player.registryAccess());
            IGun.getIGunOrNull(gun).setCurrentAmmoCount(gun, AttachmentDataUtils.getAmmoCountWithAttachment(gun, index.getGunData())); // a bigger magazine is full too
            return gun;
        }).orElseGet(() -> {
            missing.add(id);
            return ItemStack.EMPTY;
        });
    }

    /** TaCZ's box that never runs out and fits every gun. */
    private static ItemStack ammo(List<String> missing) {
        ItemStack box = item("tacz:ammo_box", 1, missing);
        return box.getItem() instanceof IAmmoBox kind ? kind.setCreative(box, true) : box;
    }
}
