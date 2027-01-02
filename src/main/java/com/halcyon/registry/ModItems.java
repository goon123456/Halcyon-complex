package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.infection.CureItem;
import com.halcyon.infection.SolventItem;
import com.halcyon.item.FlareItem;
import com.halcyon.item.FlashlightItem;
import com.halcyon.item.RadioItem;
import com.halcyon.trade.Scrap;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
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
            BLUE_KEYCARD = ITEMS.registerSimpleItem("blue_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)), BLACK_KEYCARD = ITEMS.registerSimpleItem("black_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.RARE)),
            EXIT_KEYCARD = ITEMS.registerSimpleItem("exit_keycard", new Item.Properties().stacksTo(1).rarity(Rarity.RARE)); // what the surgeon leaves, see lift/Keeper
    public static final DeferredItem<Item> ID_TAG = ITEMS.registerSimpleItem("id_tag", new Item.Properties().stacksTo(1)), TISSUE_SAMPLE = ITEMS.registerSimpleItem("tissue_sample", new Item.Properties().stacksTo(1)),
            REACTOR_KEY = ITEMS.registerSimpleItem("reactor_key", new Item.Properties().stacksTo(2).rarity(Rarity.RARE));
    public static final DeferredItem<FlareItem> FLARE = ITEMS.registerItem("flare", FlareItem::new, new Item.Properties().stacksTo(16));
    /** For the flooded floor: the suit and the tank are needed down there, and the knife is what still works. */
    public static final DeferredItem<com.halcyon.dive.DivingSuitItem> DIVING_SUIT = ITEMS.registerItem("diving_suit", com.halcyon.dive.DivingSuitItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<com.halcyon.dive.AirTankItem> AIR_TANK = ITEMS.registerItem("air_tank", com.halcyon.dive.AirTankItem::new, new Item.Properties().stacksTo(1));
    /** For the doorways that have grown shut, see com.halcyon.deco.BoneDoor. */
    public static final DeferredItem<com.halcyon.deco.BoneSawItem> BONE_SAW = ITEMS.registerItem("bone_saw", com.halcyon.deco.BoneSawItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.SwordItem> DIVE_KNIFE = ITEMS.registerItem("dive_knife", p -> new net.minecraft.world.item.SwordItem(net.minecraft.world.item.Tiers.IRON, p),
            new Item.Properties().attributes(net.minecraft.world.item.SwordItem.createAttributes(net.minecraft.world.item.Tiers.IRON, 4, -2.0f)));
    /** Other things to hand down there. The spear reaches further, the wrench hits harder and slower, and the bang stick fires one round into what it touches. */
    public static final DeferredItem<Item> POLE_SPEAR = ITEMS.registerSimpleItem("pole_spear", new Item.Properties().stacksTo(1).attributes(melee(7, -2.7f, 1.5, 0))),
            PIPE_WRENCH = ITEMS.registerSimpleItem("pipe_wrench", new Item.Properties().stacksTo(1).attributes(melee(10, -3.1f, 0, 1.2))), POWERHEAD_ROUND = ITEMS.registerSimpleItem("powerhead_round", new Item.Properties().stacksTo(8));
    public static final DeferredItem<com.halcyon.dive.BangStickItem> BANG_STICK = ITEMS.registerItem("bang_stick", com.halcyon.dive.BangStickItem::new, new Item.Properties().stacksTo(1).attributes(melee(4, -2.8f, 0.75, 0)));

    /** What something does in the hand: damage in all, the usual slowness, and how much further it reaches and throws back. */
    private static net.minecraft.world.item.component.ItemAttributeModifiers melee(double damage, float speed, double reach, double knock) {
        var slot = net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND;
        var add = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        var b = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, add), slot)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed, add), slot);
        if (reach != 0) b.add(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.halcyon.Halcyon.id("reach"), reach, add), slot);
        if (knock != 0) b.add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_KNOCKBACK, new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.halcyon.Halcyon.id("knock"), knock, add), slot);
        return b.build();
    }
    /** What the deeper floors want found and brought somewhere, see facility/Jobs.java. */
    public static final DeferredItem<Item> FORKLIFT_BATTERY = ITEMS.registerSimpleItem("forklift_battery", new Item.Properties().stacksTo(1)), SURGICAL_PASS = ITEMS.registerSimpleItem("surgical_pass", new Item.Properties().stacksTo(1)),
            WARDEN_KEYS = ITEMS.registerSimpleItem("warden_keys", new Item.Properties().stacksTo(1)), FUEL_CAN = ITEMS.registerSimpleItem("fuel_can", new Item.Properties().stacksTo(4)),
            BLAST_CHARGE = ITEMS.registerSimpleItem("blast_charge", new Item.Properties().stacksTo(4));
    /** For the machines that run on blood, see com.halcyon.donor. */
    public static final DeferredItem<com.halcyon.donor.BloodBag> BLOOD_BAG = ITEMS.registerItem("blood_bag", com.halcyon.donor.BloodBag::new, new Item.Properties().stacksTo(4));
    /** To patch somebody up without a table, see entity/Fallen.java. */
    public static final DeferredItem<com.halcyon.infection.AdrenalineItem> ADRENALINE = ITEMS.registerItem("adrenaline", com.halcyon.infection.AdrenalineItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    /** What takes the pain away, see infection/Numb.java. The bag goes on an IV stand. */
    public static final DeferredItem<com.halcyon.infection.PainkillerItem> PAINKILLERS = ITEMS.registerItem("painkillers", com.halcyon.infection.PainkillerItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<com.halcyon.infection.MorphineItem> MORPHINE = ITEMS.registerItem("morphine", com.halcyon.infection.MorphineItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> DRIP_BAG = ITEMS.registerSimpleItem("drip_bag", new Item.Properties().stacksTo(4).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> TRAUMA_KIT = ITEMS.registerSimpleItem("trauma_kit", new Item.Properties().stacksTo(4).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<RadioItem> RADIO = ITEMS.registerItem("radio", RadioItem::new, new Item.Properties().stacksTo(1));
    /** What the Surgeon took. Whose it is, is on it. */
    public static final DeferredItem<com.halcyon.limb.ArmItem> ARM = ITEMS.registerItem("arm", com.halcyon.limb.ArmItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.RARE));
    public static final DeferredItem<com.halcyon.limb.ArmItem> LEG = ITEMS.registerItem("leg", com.halcyon.limb.ArmItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.RARE));
    /** What the mad surgeon carries. They are only any good to an operator, see com.halcyon.surgeon. */
    public static final DeferredItem<com.halcyon.surgeon.LimbSawItem> LIMB_SAW = ITEMS.registerItem("limb_saw", com.halcyon.surgeon.LimbSawItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    public static final java.util.Map<com.halcyon.surgeon.Dose, DeferredItem<com.halcyon.surgeon.SyringeItem>> SYRINGES = new java.util.EnumMap<>(com.halcyon.surgeon.Dose.class);
    static {
        for (com.halcyon.surgeon.Dose d : com.halcyon.surgeon.Dose.values()) SYRINGES.put(d, ITEMS.register(d.id, () -> new com.halcyon.surgeon.SyringeItem(d, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC))));
    }
    public static final DeferredItem<com.halcyon.surgeon.HeadTrapItem> HEAD_TRAP = ITEMS.registerItem("head_trap", com.halcyon.surgeon.HeadTrapItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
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
    /** What is hidden in people on the floor of the trials. The key is for what is round somebody's head, the rest for the table with the spikes. */
    public static final DeferredItem<com.halcyon.facility.TrapKeyItem> TRAP_KEY = ITEMS.registerItem("trap_key", com.halcyon.facility.TrapKeyItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> TRIAL_HEART = ITEMS.registerSimpleItem("trial_heart", new Item.Properties().stacksTo(1)), TRIAL_EYE = ITEMS.registerSimpleItem("trial_eye", new Item.Properties().stacksTo(1)),
            TRIAL_HAND = ITEMS.registerSimpleItem("trial_hand", new Item.Properties().stacksTo(1));
    public static final DeferredItem<DeferredSpawnEggItem> PROCTOR_EGG = ITEMS.register("proctor_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.PROCTOR, 0xC2A48C, 0x3E5A3A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CALLUS_EGG = ITEMS.register("callus_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CALLUS, 0x8A5A4C, 0xC9A878, new Item.Properties()));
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
    public static final DeferredItem<DeferredSpawnEggItem> HOLLOW_EGG = ITEMS.register("hollow_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.HOLLOW, 0xC7A98C, 0x2A0B0A, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> FATHOM_EGG = ITEMS.register("fathom_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.FATHOM, 0x8E8F86, 0xE9D27A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CLINGER_EGG = ITEMS.register("clinger_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CLINGER, 0xB98D84, 0x5B1A1A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SURGEON_EGG = ITEMS.register("surgeon_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.SURGEON, 0xA88A72, 0x6E8E86, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> QUARTERMASTER_EGG = ITEMS.register("quartermaster_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.QUARTERMASTER, 0xC9A27C, 0x4A5648, new Item.Properties()));

    /** For whoever runs the server, see item/SurgeonOutfit.java. */
    public static final DeferredItem<com.halcyon.item.SurgeonOutfit.Piece> SURGEON_MASK = ITEMS.registerItem("surgeon_mask", p -> new com.halcyon.item.SurgeonOutfit.Piece(net.minecraft.world.item.ArmorItem.Type.HELMET, p));
    public static final DeferredItem<com.halcyon.item.SurgeonOutfit.Piece> SURGEON_APRON = ITEMS.registerItem("surgeon_apron", p -> new com.halcyon.item.SurgeonOutfit.Piece(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, p));
    public static final DeferredItem<com.halcyon.item.SurgeonOutfit.Piece> SURGEON_SCRUBS = ITEMS.registerItem("surgeon_scrubs", p -> new com.halcyon.item.SurgeonOutfit.Piece(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, p));
    public static final DeferredItem<com.halcyon.item.SurgeonOutfit.Piece> SURGEON_BOOTS = ITEMS.registerItem("surgeon_boots", p -> new com.halcyon.item.SurgeonOutfit.Piece(net.minecraft.world.item.ArmorItem.Type.BOOTS, p));

    /** A piece of paper to take off a wall, read and pin up again. */
    public static final DeferredItem<com.halcyon.lore.NoteItem> NOTE = ITEMS.registerItem("note", com.halcyon.lore.NoteItem::new, new Item.Properties().stacksTo(1));

    /** Good for points, see trade/Scrap.java. */
    public static final java.util.Map<Scrap, DeferredItem<Scrap.Thing>> SCRAP = new java.util.EnumMap<>(Scrap.class);
    static {
        for (Scrap s : Scrap.values()) SCRAP.put(s, ITEMS.register(s.id(), () -> new Scrap.Thing(s)));
    }

    /** What the bosses leave, see graft/Graft.java. */
    public static final java.util.Map<com.halcyon.graft.Graft, DeferredItem<com.halcyon.graft.GraftItem>> GRAFTS = new java.util.EnumMap<>(com.halcyon.graft.Graft.class);
    static {
        for (com.halcyon.graft.Graft g : com.halcyon.graft.Graft.values()) if (g != com.halcyon.graft.Graft.NONE)
            GRAFTS.put(g, ITEMS.register(g.id(), () -> new com.halcyon.graft.GraftItem(g, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC))));
    }

    /** Everything that is not a block, for the one tab in ModBlocks. Nothing of ours goes into Minecraft's own tabs. */
    public static void showAll(CreativeModeTab.Output out) {
        out.accept(FLASHLIGHT);
        out.accept(FLARE);
        out.accept(RADIO);
        out.accept(DIVING_SUIT);
        out.accept(AIR_TANK);
        out.accept(SURGEON_MASK);
        out.accept(SURGEON_APRON);
        out.accept(SURGEON_SCRUBS);
        out.accept(SURGEON_BOOTS);
        out.accept(BONE_SAW);
        out.accept(DIVE_KNIFE);
        out.accept(POLE_SPEAR);
        out.accept(PIPE_WRENCH);
        out.accept(BANG_STICK);
        out.accept(POWERHEAD_ROUND);
        out.accept(CURE);
        out.accept(SOLVENT);
        out.accept(ADRENALINE);
        out.accept(TRAUMA_KIT);
        out.accept(PAINKILLERS);
        out.accept(MORPHINE);
        out.accept(DRIP_BAG);
        GRAFTS.values().forEach(out::accept);
        out.accept(LIMB_SAW);
        SYRINGES.values().forEach(out::accept);
        out.accept(HEAD_TRAP);
        out.accept(FUSE);
        out.accept(RED_KEYCARD);
        out.accept(BLUE_KEYCARD);
        out.accept(BLACK_KEYCARD);
        out.accept(EXIT_KEYCARD);
        out.accept(ID_TAG);
        out.accept(TISSUE_SAMPLE);
        out.accept(REACTOR_KEY);
        out.accept(FORKLIFT_BATTERY);
        out.accept(SURGICAL_PASS);
        out.accept(WARDEN_KEYS);
        out.accept(FUEL_CAN);
        out.accept(BLAST_CHARGE);
        out.accept(TRAP_KEY);
        out.accept(TRIAL_HEART);
        out.accept(TRIAL_EYE);
        out.accept(TRIAL_HAND);
        for (com.halcyon.lore.Notes note : com.halcyon.lore.Notes.values()) if (note.written() && !note.scratched()) out.accept(com.halcyon.lore.NoteItem.of(note.id()));
        out.accept(LACQUER_SAMPLE);
        SCRAP.values().forEach(out::accept);
        out.accept(INKHOUND_EGG);
        out.accept(SEEPER_EGG);
        out.accept(MOTH_EGG);
        out.accept(ECHO_EGG);
        out.accept(VIPER_EGG);
        out.accept(ROSEMAW_EGG);
        out.accept(NOCTURNAL_EGG);
        out.accept(REEF_EGG);
        out.accept(ANACONDA_EGG);
        out.accept(GULLET_EGG);
        out.accept(GLUTTON_EGG);
        out.accept(GUISE_EGG);
        out.accept(LIKENESS_EGG);
        out.accept(OUTGROWTH_EGG);
        out.accept(VENT_RAT_EGG);
        out.accept(FROST_EGG);
        out.accept(CAST_EGG);
        out.accept(CALLUS_EGG);
        out.accept(PROCTOR_EGG);
        out.accept(PAUNCH_EGG);
        out.accept(CUD_EGG);
        out.accept(BROOD_MOTHER_EGG);
        out.accept(CRAWLER_EGG);
        out.accept(BROOD_HOST_EGG);
        out.accept(LODGER_EGG);
        out.accept(HOLLOW_EGG);
        out.accept(FATHOM_EGG);
        out.accept(CLINGER_EGG);
        out.accept(WEAVER_EGG);
        out.accept(WEAVERLING_EGG);
        out.accept(SURGEON_EGG);
        out.accept(QUARTERMASTER_EGG);
    }

    private ModItems() {}
}
