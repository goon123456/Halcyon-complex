package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.infection.CureItem;
import com.halcyon.infection.SolventItem;
import com.halcyon.item.FlashlightItem;
import com.halcyon.item.RadioItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Halcyon.MODID);

    public static final DeferredItem<Item> LACQUER_SAMPLE = ITEMS.registerSimpleItem("lacquer_sample", new Item.Properties().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<SolventItem> SOLVENT = ITEMS.registerItem("solvent", SolventItem::new, new Item.Properties().stacksTo(4).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<CureItem> CURE = ITEMS.registerItem("cure", CureItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final DeferredItem<FlashlightItem> FLASHLIGHT = ITEMS.registerItem("flashlight", FlashlightItem::new, new Item.Properties().stacksTo(1));
    /** What the floors of the Annex run on, and what opens its locked doors. */
    public static final DeferredItem<Item> FUSE = ITEMS.registerSimpleItem("fuse", new Item.Properties().stacksTo(8)), RED_KEYCARD = ITEMS.registerSimpleItem("red_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)),
            BLUE_KEYCARD = ITEMS.registerSimpleItem("blue_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)), BLACK_KEYCARD = ITEMS.registerSimpleItem("black_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final DeferredItem<Item> ID_TAG = ITEMS.registerSimpleItem("id_tag", new Item.Properties().stacksTo(1)), TISSUE_SAMPLE = ITEMS.registerSimpleItem("tissue_sample", new Item.Properties().stacksTo(1)),
            REACTOR_KEY = ITEMS.registerSimpleItem("reactor_key", new Item.Properties().stacksTo(2).rarity(Rarity.RARE));
    /** What the deeper floors want found and brought somewhere, see facility/Jobs.java. */
    public static final DeferredItem<Item> FORKLIFT_BATTERY = ITEMS.registerSimpleItem("forklift_battery", new Item.Properties().stacksTo(1)), SURGICAL_PASS = ITEMS.registerSimpleItem("surgical_pass", new Item.Properties().stacksTo(1)),
            WARDEN_KEYS = ITEMS.registerSimpleItem("warden_keys", new Item.Properties().stacksTo(1)), FUEL_CAN = ITEMS.registerSimpleItem("fuel_can", new Item.Properties().stacksTo(4)),
            BLAST_CHARGE = ITEMS.registerSimpleItem("blast_charge", new Item.Properties().stacksTo(4));
    public static final DeferredItem<RadioItem> RADIO = ITEMS.registerItem("radio", RadioItem::new, new Item.Properties().stacksTo(1));
    /** What the Surgeon took. Whose it is, is on it. */
    public static final DeferredItem<com.halcyon.limb.ArmItem> ARM = ITEMS.registerItem("arm", com.halcyon.limb.ArmItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.RARE));
    public static final DeferredItem<DeferredSpawnEggItem> INKHOUND_EGG = ITEMS.register("inkhound_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.INKHOUND, 0x0B0B10, 0x7A1714, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SEEPER_EGG = ITEMS.register("seeper_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.SEEPER, 0x1B3E52, 0x6FA6C0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MOTH_EGG = ITEMS.register("moth_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.MOTH, 0xCDBBA4, 0x5A3F4C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ECHO_EGG = ITEMS.register("echo_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.ECHO, 0x4A3A44, 0x9A4148, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> VIPER_EGG = ITEMS.register("viper_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.VIPER, 0x2C3A20, 0xC4E035, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> ROSEMAW_EGG = ITEMS.register("rosemaw_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.ROSEMAW, 0xC9788A, 0xE8B83A, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> NOCTURNAL_EGG = ITEMS.register("nocturnal_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.NOCTURNAL, 0x0C0E1C, 0x4C5CFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> REEF_EGG = ITEMS.register("reef_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.REEF, 0x2C4854, 0xD9583F, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> ANACONDA_EGG = ITEMS.register("anaconda_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.ANACONDA, 0x3A4020, 0xD98A1E, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GULLET_EGG = ITEMS.register("gullet_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.GULLET, 0x9C5A50, 0x5A0F14, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GLUTTON_EGG = ITEMS.register("glutton_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.GLUTTON, 0xA58A62, 0xB84A44, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GUISE_EGG = ITEMS.register("guise_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.GUISE, 0x6E1512, 0xD8CBB4, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> OUTGROWTH_EGG = ITEMS.register("outgrowth_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.OUTGROWTH, 0x8E3A34, 0xD9B79A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LIKENESS_EGG = ITEMS.register("likeness_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.LIKENESS, 0xC9B3A0, 0x8E1016, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> FROST_EGG = ITEMS.register("frost_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.FROST, 0xB9CCD8, 0x5E3F52, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> PAUNCH_EGG = ITEMS.register("paunch_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.PAUNCH, 0xA8806A, 0x86D21C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CUD_EGG = ITEMS.register("cud_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CUD, 0xB08F70, 0xC8AC3A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CAST_EGG = ITEMS.register("cast_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CAST, 0x2B2A2C, 0xE8641A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BROOD_MOTHER_EGG = ITEMS.register("brood_mother_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.BROOD_MOTHER, 0xA88A7C, 0xB4501C, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> CRAWLER_EGG = ITEMS.register("crawler_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CRAWLER, 0xC08A7C, 0x5A1018, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> BROOD_HOST_EGG = ITEMS.register("brood_host_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.BROOD_HOST, 0xB4501C, 0x7A1A20, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> VENT_RAT_EGG = ITEMS.register("vent_rat_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.VENT_RAT, 0x3A2E26, 0xC98672, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> WEAVER_EGG = ITEMS.register("weaver_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.WEAVER, 0x8F7A6A, 0xD9D2BE, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WEAVERLING_EGG = ITEMS.register("weaverling_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.WEAVERLING, 0xC4A06A, 0x3A1512, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LODGER_EGG = ITEMS.register("lodger_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.LODGER, 0xB59F90, 0x6B1513, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> SURGEON_EGG = ITEMS.register("surgeon_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.SURGEON, 0xA88A72, 0x6E8E86, new Item.Properties()));

    public static void onCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(INKHOUND_EGG);
            event.accept(SEEPER_EGG);
            event.accept(MOTH_EGG);
            event.accept(ECHO_EGG);
            event.accept(VIPER_EGG);
            event.accept(ROSEMAW_EGG);
            event.accept(NOCTURNAL_EGG);
            event.accept(REEF_EGG);
            event.accept(ANACONDA_EGG);
            event.accept(GULLET_EGG);
            event.accept(GLUTTON_EGG);
            event.accept(GUISE_EGG);
            event.accept(LIKENESS_EGG);
            event.accept(OUTGROWTH_EGG);
            event.accept(VENT_RAT_EGG);
            event.accept(FROST_EGG);
            event.accept(CAST_EGG);
            event.accept(PAUNCH_EGG);
            event.accept(CUD_EGG);
            event.accept(BROOD_MOTHER_EGG);
            event.accept(CRAWLER_EGG);
            event.accept(BROOD_HOST_EGG);
            event.accept(LODGER_EGG);
            event.accept(WEAVER_EGG);
            event.accept(WEAVERLING_EGG);
            event.accept(SURGEON_EGG);
        }
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) event.accept(SOLVENT);
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(FLASHLIGHT);
            event.accept(RADIO);
            event.accept(CURE);
            event.accept(FUSE);
            event.accept(RED_KEYCARD);
            event.accept(BLUE_KEYCARD);
            event.accept(BLACK_KEYCARD);
            event.accept(ID_TAG);
            event.accept(TISSUE_SAMPLE);
            event.accept(REACTOR_KEY);
            event.accept(FORKLIFT_BATTERY);
            event.accept(SURGICAL_PASS);
            event.accept(WARDEN_KEYS);
            event.accept(FUEL_CAN);
            event.accept(BLAST_CHARGE);
        }
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) event.accept(LACQUER_SAMPLE);
    }

    private ModItems() {}
}
