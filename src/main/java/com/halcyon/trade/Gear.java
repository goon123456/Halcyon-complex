package com.halcyon.trade;

import com.halcyon.Halcyon;
import com.halcyon.facility.Annex;
import com.halcyon.hunt.Firepower;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.api.item.builder.AttachmentItemBuilder;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.resource.index.CommonGunIndex;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * The guns, rounds, attachments and armour in the boxes of the facility. They are not in the loot tables, because a table that names
 * something from a mod that is not installed does not load at all, and because every gun of every pack that is installed should turn up.
 * Nobody needs to bring anything: whoever goes down with empty hands can find all of it, if they are lucky.
 */
public final class Gear {
    private Gear() {}

    // ---- guns
    /** TaCZ's kinds of guns, and how common each is on the top floor and on the bottom one. */
    enum Arms {
        PISTOL(10, 1.5f), SMG(2.5f, 3), SHOTGUN(2, 3), RIFLE(0.5f, 6), DMR(0.2f, 2.5f), SNIPER(0.1f, 1.8f), MG(0, 1.4f), RPG(0, 0.35f);

        final float above, below;
        Arms(float above, float below) { this.above = above; this.below = below; }
        String type() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    /** They fire water. That is a joke, and not one for down there. */
    private static final Set<String> TOYS = Set.of("daffas_arsenal:southeastmomssecretweapon", "daffas_arsenal:southeastmomssecretweapon2", "daffas_arsenal:southeastmomssecretweapon3");

    record Gun(ResourceLocation id, CommonGunIndex index, Arms kind) {
        /** Roughly how good it is among its kind. */
        double worth() {
            var data = index.getGunData();
            var blast = data.getBulletData().getExplosionData();
            return (data.getBulletData().getDamageAmount() + (blast != null && blast.isExplode() ? blast.getDamage() : 0)) * Math.sqrt(Math.max(30, data.getRoundsPerMinute())) * Math.sqrt(data.getAmmoAmount());
        }
    }

    private static List<Gun> all = List.of();
    private static int counted = Integer.MIN_VALUE;
    @Nullable
    private static net.minecraft.server.MinecraftServer of;

    /** Every gun of every pack that is installed, but for those that hurt nobody or that take no rounds that could be found. Looked up again now and then, as packs can be loaded again. */
    static List<Gun> guns() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        int now = server == null ? 0 : server.getTickCount();
        if (server != null && server == of && now - counted >= 0 && now - counted < 200 && !all.isEmpty()) return all;
        // What a gun turns into once a rail or a grenade launcher is on it is a gun of its own to TaCZ, but no workbench makes it. Packs that have nothing for the workbench mean all of theirs.
        Set<ResourceLocation> made = new java.util.HashSet<>();
        if (server != null) for (var recipe : server.getRecipeManager().getAllRecipesFor(com.tacz.guns.init.ModRecipe.GUN_SMITH_TABLE_CRAFTING.get())) {
            ItemStack out = recipe.value().getOutput();
            if (out != null && IGun.getIGunOrNull(out) instanceof IGun gun) made.add(gun.getGunId(out));
        }
        Set<String> makers = made.stream().map(ResourceLocation::getNamespace).collect(java.util.stream.Collectors.toSet());
        List<Gun> found = new ArrayList<>();
        TimelessAPI.getAllCommonGunIndex().forEach(e -> {
            try {
                var data = e.getValue().getGunData();
                if (TOYS.contains(e.getKey().toString()) || makers.contains(e.getKey().getNamespace()) && !made.contains(e.getKey())) return;
                if (data.getAmmoAmount() <= 0 || data.getAmmoId() == null || TimelessAPI.getCommonAmmoIndex(data.getAmmoId()).isEmpty() || !(Firepower.strength(data) > 0)) return;
                if (data.getReloadData() != null && data.getReloadData().getType() == com.tacz.guns.resource.pojo.data.gun.FeedType.INVENTORY && Firepower.strength(data) > Firepower.MOST) return; // eats whatever is carried in a second
                found.add(new Gun(e.getKey(), e.getValue(), kind(e.getValue())));
            } catch (RuntimeException broken) {
                Halcyon.LOGGER.warn("A gun pack has something wrong with {}, so it is left out: {}", e.getKey(), broken.toString());
            }
        });
        found.sort(java.util.Comparator.comparing(Gun::id)); // the same seed gives the same gun
        all = List.copyOf(found);
        counted = now;
        of = server;
        return all;
    }

    /** What its pack calls it, unless that is no kind TaCZ has, or it is far too strong to lie about where others of its kind do. */
    private static Arms kind(CommonGunIndex index) {
        var data = index.getGunData();
        var bullet = data.getBulletData();
        boolean bursts = bullet.getExplosionData() != null && bullet.getExplosionData().isExplode();
        Arms said = java.util.Arrays.stream(Arms.values()).filter(k -> k.type().equalsIgnoreCase(index.getType())).findFirst().orElse(null);
        if (said == null) said = bursts ? Arms.RPG : bullet.getBulletAmount() > 1 ? Arms.SHOTGUN : data.getAmmoAmount() >= 60 ? Arms.MG : bullet.getDamageAmount() >= 30 ? Arms.SNIPER : bullet.getDamageAmount() >= 12 ? Arms.DMR : data.getAmmoAmount() <= 18 ? Arms.PISTOL : Arms.RIFLE;
        if (said == Arms.RPG || said == Arms.MG || said == Arms.SNIPER) return said;
        return bursts ? Arms.RPG : Firepower.strength(data) > Firepower.MOST ? Arms.MG : said;
    }

    static List<Gun> guns(Arms kind) {
        return new ArrayList<>(guns().stream().filter(g -> g.kind == kind).toList());
    }

    /** Of two that come up, the deeper it is the more often the better one. */
    @Nullable
    private static Gun gun(RandomSource random, float depth) {
        List<Gun> all = guns(pick(random, List.of(Arms.values()), k -> Mth.lerp(depth, k.above, k.below)));
        if (all.isEmpty()) all = guns(Arms.PISTOL);
        if (all.isEmpty()) return null;
        Gun a = all.get(random.nextInt(all.size())), b = all.get(random.nextInt(all.size()));
        return a.worth() > b.worth() == random.nextFloat() < 0.25f + 0.55f * depth ? a : b;
    }

    /** With that much of a magazine in it. Empty if no pack has it. */
    static ItemStack gun(ResourceLocation id, float full, HolderLookup.Provider registries) {
        return TimelessAPI.getCommonGunIndex(id).map(index -> {
            List<FireMode> modes = index.getGunData().getFireModeSet();
            return GunItemBuilder.create().setId(id).setAmmoCount(Math.max(1, (int) (index.getGunData().getAmmoAmount() * full))).setAmmoInBarrel(false)
                    .setFireMode(modes.contains(FireMode.AUTO) ? FireMode.AUTO : modes.isEmpty() ? FireMode.SEMI : modes.getFirst()).build(registries);
        }).orElse(ItemStack.EMPTY);
    }

    private static ItemStack ammo(ResourceLocation calibre, int count) {
        return TimelessAPI.getCommonAmmoIndex(calibre).map(index -> AmmoItemBuilder.create().setId(calibre).setCount(Mth.clamp(count, 1, Math.max(1, index.getStackSize()))).build()).orElse(ItemStack.EMPTY);
    }

    /** What fits this gun, or anything if there is none. */
    static List<ItemStack> parts(@Nullable ItemStack gun) {
        List<ItemStack> all = new ArrayList<>();
        TimelessAPI.getAllCommonAttachmentIndex().stream().filter(e -> !e.getValue().getPojo().isHidden() && !e.getKey().getPath().startsWith("oem_")).sorted(java.util.Map.Entry.comparingByKey()).forEach(e -> {
            ItemStack part = AttachmentItemBuilder.create().setId(e.getKey()).setCount(1).build();
            if (gun == null || IGun.getIGunOrNull(gun).allowAttachment(gun, part)) all.add(part);
        });
        return all;
    }

    /** Puts a few parts on it, never two of a kind. */
    private static void dress(ItemStack gun, int many, RandomSource random, HolderLookup.Provider registries) {
        List<ItemStack> fit = parts(gun);
        Set<AttachmentType> on = EnumSet.noneOf(AttachmentType.class);
        for (int tries = 0; tries < 12 && on.size() < many && !fit.isEmpty(); tries++) {
            ItemStack part = fit.get(random.nextInt(fit.size()));
            if (com.tacz.guns.api.item.IAttachment.getIAttachmentOrNull(part) instanceof com.tacz.guns.api.item.IAttachment kind && on.add(kind.getType(part))) IGun.getIGunOrNull(gun).installAttachment(registries, gun, part.copy());
        }
    }

    /** The guns whoever opens it has on them. */
    private static List<ItemStack> theirs(@Nullable Player player) {
        List<ItemStack> all = new ArrayList<>();
        if (player != null) for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (Goods.takes(player.getInventory().getItem(i)) != null) all.add(player.getInventory().getItem(i));
        return all;
    }

    // ---- what is worn and carried
    /** @param above how common it is on the top floor, and on the bottom one */
    private record Thing(String id, float above, float below, int most) {
        Thing(String id, float above, float below) { this(id, above, below, 1); }
    }
    private static final String PACK = "packengine:fracturepoint_", MASK = PACK + "ratnik_pmk-4";
    /** From a cook's cap to the plating of those who were sent in to end it. The commander's is only in the best box there is, see prize. */
    private static final List<Thing> WORN = List.of(
            new Thing(PACK + "fsb_vkpo_cap", 3, .2f), new Thing(PACK + "fsb_panama", 3, .2f), new Thing(PACK + "balaclava_open_face", 3, .4f), new Thing(PACK + "balaclava_eye_slit", 3, .4f), new Thing(PACK + "iz_balaclava", 2, .4f),
            new Thing(PACK + "fsb_uniform", 3, .6f), new Thing(PACK + "soviet_uniform", 3, .4f), new Thing(PACK + "ratnik_crew_uniform", 3, .6f), new Thing(PACK + "beta7_uniform", 1, 1),
            new Thing(PACK + "ratnik_crew_helmet", 4, .5f), new Thing(PACK + "soviet_soldier_helmet", 3, 1), new Thing(PACK + "soviet_boots", 3, 1), new Thing(PACK + "fsb_boots", 3, 1), new Thing(PACK + "soviet_leggings", 2, 1),
            new Thing(PACK + "fsb_soldier_helmet", 1.5f, 2), new Thing(PACK + "nato_helmet", 1, 2), new Thing(PACK + "ratnik_helmet", 1, 2), new Thing(PACK + "sso_soldier_helmet", .5f, 2), new Thing(PACK + "iz_helmet_ops", .5f, 2),
            new Thing(PACK + "ratnik_crew_vest", 2, 1.5f), new Thing(PACK + "soviet_soldier_chestplate", .8f, 2), new Thing(PACK + "fsb_soldier_chestplate", .5f, 2), new Thing(PACK + "ratnik_chestplate", .3f, 2),
            new Thing(PACK + "nato_ukr_chestplate", .3f, 2), new Thing(PACK + "iz_chestplate_ops", .2f, 2), new Thing(PACK + "sso_soldier_chestplate", .2f, 2), new Thing(PACK + "beta7_chestplate", .1f, 2),
            new Thing(PACK + "fsb_leggings", 1, 2), new Thing(PACK + "ratnik_leggings", .6f, 2), new Thing(PACK + "beta7_leggings", .2f, 2), new Thing(PACK + "sso_soldier_leggings", .3f, 2),
            new Thing(PACK + "ratnik_boots", 1, 2), new Thing(PACK + "iz_boots_ops", .5f, 2), new Thing(PACK + "beta7_boots", .3f, 2), new Thing(PACK + "nato_shoulderpads", .5f, 1.5f), new Thing(PACK + "beta7_shoulderpads", .3f, 1.5f),
            new Thing(PACK + "beta7_nvg_helmet", 0, 1.2f), new Thing(PACK + "rys_t_black_helmet", 0, 1.2f), new Thing(PACK + "rys_t_olive_helmet", 0, 1.2f), new Thing(PACK + "killa_helmet", 0, .7f), new Thing(PACK + "killa_chestplate", 0, .7f),
            new Thing(PACK + "tagilla_helmet", 0, .7f), new Thing(PACK + "tagilla_chestplate", 0, .7f), new Thing(PACK + "tagilla_leggings", 0, .7f));
    private static final List<Thing> CARRIED = List.of(
            new Thing(MASK, 5, 4), new Thing(PACK + "gas_filter", 8, 8, 2), new Thing("fracturepoint:spare_lens", 1.5f, 1.5f),
            new Thing(PACK + "kevlar_plate_level_iiia", 6, 2, 2), new Thing(PACK + "steel_plate_level_iii", 2.5f, 5, 2), new Thing(PACK + "polyethylene_plate_level_iii", 1.5f, 5, 2),
            new Thing(PACK + "ceramic_plate_level_iv", 0, 4), new Thing(PACK + "composite_plate_level_iv", 0, 2.5f), new Thing(PACK + "propital", 3, 5),
            new Thing(PACK + "ratnik_6sh72", 3, 1), new Thing(PACK + "soviet_soldier_backpack", 2, 1), new Thing(PACK + "iz_backpack_ops", .8f, 2), new Thing(PACK + "sso_soldier_backpack", .8f, 2),
            new Thing("fracturepoint:backpack_upgrade_tier2", 1, 2), new Thing("fracturepoint:backpack_upgrade_tier3", 0, 1),
            new Thing("fracturepoint:simple_nvg_goggles", 1, 1), new Thing("fracturepoint:nvg_1pn138", 1, 1), new Thing("fracturepoint:nvg_goggles", .2f, 1.5f), new Thing("fracturepoint:digital_goggles", 0, 1), new Thing("fracturepoint:quad_nvg_goggles", 0, .8f), new Thing("fracturepoint:thermal_goggles", 0, .7f),
            new Thing("fracturepoint:nvg_battery", 2.5f, 3.5f), new Thing("fracturepoint:gssh01_headset", 1.5f, 1.5f), new Thing("fracturepoint:glasses_6b34", 1.5f, 1),
            new Thing("fracturepoint:fsb_shield", .2f, 1.2f), new Thing("fracturepoint:tagilla_molot", 0, .8f));
    /** Where Fracture Point is not installed. */
    private static final List<Thing> PLAIN = List.of(new Thing("leather_helmet", 3, .3f), new Thing("leather_chestplate", 3, .3f), new Thing("leather_boots", 3, .3f), new Thing("chainmail_helmet", 2, 1.5f), new Thing("chainmail_chestplate", 1.5f, 1.5f),
            new Thing("chainmail_leggings", 1.5f, 1.5f), new Thing("chainmail_boots", 2, 1.5f), new Thing("iron_helmet", .8f, 3), new Thing("iron_chestplate", .4f, 3), new Thing("iron_leggings", .5f, 3), new Thing("iron_boots", .8f, 3),
            new Thing("shield", 1, 2), new Thing("diamond_helmet", 0, .5f), new Thing("diamond_chestplate", 0, .3f));

    /** Something of a list, worn by whoever had it before. Empty if this version of its mod no longer has it. */
    private static ItemStack thing(List<Thing> list, RandomSource random, float depth, float worst) {
        Thing thing = pick(random, list, t -> Mth.lerp(depth, t.above, t.below));
        ItemStack stack = item(thing.id, 1 + random.nextInt(thing.most));
        if (thing.id.equals(MASK)) CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("FilterLeft", 40 + random.nextInt(260))); // out of 300 seconds
        if (stack.isDamageableItem()) stack.setDamageValue((int) (stack.getMaxDamage() * random.nextFloat() * worst));
        return stack;
    }

    /** For the check: what its lists name that is not there. */
    public static List<String> missing() {
        List<String> all = new ArrayList<>();
        for (List<Thing> list : ModList.get().isLoaded("fracturepoint") ? List.of(WORN, CARRIED, PLAIN) : List.of(PLAIN)) for (Thing t : list) if (item(t.id, 1).isEmpty())
            all.add(t.id + " but " + BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.toString().endsWith(t.id.substring(t.id.startsWith(PACK) ? PACK.length() : 0))).toList());
        return all;
    }

    /** For the check: every gun there is, what it counts as down there, and whether it can be made and dressed at all. */
    public static int list(HolderLookup.Provider registries) {
        for (Gun g : guns()) {
            var data = g.index.getGunData();
            ItemStack stack = gun(g.id, 1, registries);
            int fit = parts(stack).size();
            dress(stack, 5, RandomSource.create(1), registries);
            Halcyon.LOGGER.info("GUN {} {} as {} strength {} share {} price {} rounds {} parts {} {}", g.id, g.index.getType(), g.kind, Math.round(Firepower.strength(data)), String.format("%.2f", Firepower.share(g.id)), Goods.price(g), Goods.lot(data.getAmmoId()), fit, stack.isEmpty() ? "EMPTY" : "");
        }
        List<ResourceLocation> out = new ArrayList<>(TimelessAPI.getAllCommonGunIndex().stream().map(java.util.Map.Entry::getKey).sorted().toList());
        guns().forEach(g -> out.remove(g.id));
        Halcyon.LOGGER.info("GUN {} in all, left out {}", guns().size(), out);
        return guns().size();
    }

    private static ItemStack item(String id, int count) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(i -> new ItemStack(i, count)).orElse(ItemStack.EMPTY);
    }

    private static <T> T pick(RandomSource random, List<T> all, ToDoubleFunction<T> weight) {
        double sum = 0;
        for (T t : all) sum += weight.applyAsDouble(t);
        double at = random.nextDouble() * sum;
        for (T t : all) if ((at -= weight.applyAsDouble(t)) < 0) return t;
        return all.getFirst();
    }

    // ---- boxes
    /** How often a box has one: on the top floor, on the bottom one, and behind a blast door or at the end of a duct. */
    private record Chance(float above, float below, float vault) {
        float at(float depth, boolean shut) { return shut ? vault : Mth.lerp(depth, above, below); }
    }
    private static final Chance GUN = new Chance(.013f, .025f, .13f), AMMO = new Chance(.1f, .2f, .5f), PART = new Chance(.025f, .08f, .3f), WEAR = new Chance(.022f, .04f, .18f), CARRY = new Chance(.03f, .06f, .25f);
    /** Guardrooms have more of all that. */
    private static final float ARMED = 2.5f;

    static void fill(List<ItemStack> loot, RandomSource random, float depth, boolean shut, float more, @Nullable Player player, HolderLookup.Provider registries) {
        float better = shut ? Math.min(1, depth + .2f) : depth;
        if (random.nextFloat() < GUN.at(depth, shut) * more && gun(random, better) instanceof Gun gun) {
            ItemStack stack = gun(gun.id, .2f + .6f * random.nextFloat(), registries);
            int parts = random.nextFloat() < .15f + .5f * better ? 1 + random.nextInt(2) : 0;
            dress(stack, parts, random, registries);
            loot.add(stack);
            if (random.nextFloat() < .6f) loot.add(rounds(gun.index, random, 1)); // whoever had it had more for it
        }
        List<ItemStack> theirs = theirs(player);
        if (random.nextFloat() < AMMO.at(depth, shut) * more) {
            // every second time for something they have, or with so many kinds of guns nothing would ever fit
            CommonGunIndex index = null;
            if (!theirs.isEmpty() && random.nextBoolean()) {
                ItemStack one = theirs.get(random.nextInt(theirs.size()));
                index = TimelessAPI.getCommonGunIndex(IGun.getIGunOrNull(one).getGunId(one)).orElse(null);
            }
            if (index == null && gun(random, better) instanceof Gun gun) index = gun.index;
            if (index != null) loot.add(rounds(index, random, shut ? 1.6f : 1));
        }
        if (random.nextFloat() < PART.at(depth, shut) * more) {
            List<ItemStack> parts = parts(!theirs.isEmpty() && random.nextBoolean() ? theirs.get(random.nextInt(theirs.size())) : null);
            if (!parts.isEmpty()) loot.add(parts.get(random.nextInt(parts.size())));
        }
        boolean fracture = ModList.get().isLoaded("fracturepoint") && ModList.get().isLoaded("packengine");
        if (random.nextFloat() < WEAR.at(depth, shut) * more) loot.add(thing(fracture ? WORN : PLAIN, random, better, shut ? .35f : .75f));
        if (fracture && random.nextFloat() < CARRY.at(depth, shut) * more) loot.add(thing(CARRIED, random, better, .5f));
    }

    /** A third of a magazine to nearly all of one, and never a belt. */
    private static ItemStack rounds(CommonGunIndex index, RandomSource random, float more) {
        var data = index.getGunData();
        return ammo(data.getAmmoId(), Math.round(Mth.clamp(data.getAmmoAmount() * (.35f + .6f * random.nextFloat()), 2, 30) * more));
    }

    /** One thing that is better than anything found elsewhere: a gun of the best with all that fits it and four magazines, or what the commander wore, as good as new. */
    static void prize(List<ItemStack> loot, RandomSource random, HolderLookup.Provider registries) {
        List<ItemStack> suit = new ArrayList<>();
        for (String part : new String[] {"helmet", "chestplate", "leggings", "boots", "shoulderpads"}) suit.add(item(PACK + "insurgency_commander_" + part, 1));
        suit.add(item(PACK + "composite_plate_level_iv", 2));
        suit.removeIf(ItemStack::isEmpty);
        if (!suit.isEmpty() && random.nextBoolean()) {
            loot.addAll(suit);
            return;
        }
        List<Gun> best = guns(List.of(Arms.RIFLE, Arms.MG, Arms.SNIPER, Arms.DMR).get(random.nextInt(4)));
        best.sort(java.util.Comparator.comparingDouble(Gun::worth).reversed());
        if (best.isEmpty()) return;
        Gun gun = best.get(random.nextInt(Math.clamp(best.size() / 4, 1, 8) + Math.min(2, best.size() - Math.clamp(best.size() / 4, 1, 8))));
        ItemStack stack = gun(gun.id, 1, registries);
        dress(stack, 5, random, registries);
        loot.add(stack);
        for (int i = 0; i < 4; i++) loot.add(ammo(gun.index.getGunData().getAmmoId(), gun.index.getGunData().getAmmoAmount()));
    }

    /** What somebody still sends: always a gun with two magazines, rounds for what whoever opens it has already, and something to wear. Better than the top floor has, not as good as the bottom. */
    static void airdrop(List<ItemStack> loot, RandomSource random, @Nullable Player player, HolderLookup.Provider registries) {
        float depth = .45f;
        if (gun(random, depth) instanceof Gun gun) {
            ItemStack stack = gun(gun.id, 1, registries);
            dress(stack, 1 + random.nextInt(2), random, registries);
            loot.add(stack);
            for (int i = 0; i < 2; i++) loot.add(ammo(gun.index.getGunData().getAmmoId(), Mth.clamp(gun.index.getGunData().getAmmoAmount(), 2, 40)));
        }
        List<ItemStack> theirs = theirs(player);
        if (!theirs.isEmpty()) {
            ItemStack one = theirs.get(random.nextInt(theirs.size()));
            TimelessAPI.getCommonGunIndex(IGun.getIGunOrNull(one).getGunId(one)).ifPresent(index -> { for (int i = 0; i < 2; i++) loot.add(rounds(index, random, 1.6f)); });
        }
        List<ItemStack> parts = parts(theirs.isEmpty() ? null : theirs.get(random.nextInt(theirs.size())));
        if (!parts.isEmpty() && random.nextFloat() < .6f) loot.add(parts.get(random.nextInt(parts.size())));
        boolean fracture = ModList.get().isLoaded("fracturepoint") && ModList.get().isLoaded("packengine");
        loot.add(thing(fracture ? WORN : PLAIN, random, depth, .25f));
        if (fracture) for (int n = 1 + random.nextInt(2); n > 0; n--) loot.add(thing(CARRIED, random, depth, .25f));
    }

    /** Fills every loot table of ours whose name begins with "annex/", as Scrap does. */
    public static final class InBoxes extends LootModifier {
        public static final MapCodec<InBoxes> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i).apply(i, InBoxes::new));

        public InBoxes(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
            ResourceLocation table = context.getQueriedLootTableId();
            if (!table.getNamespace().equals(Halcyon.MODID) || !table.getPath().startsWith("annex/")) return loot;
            HolderLookup.Provider registries = context.getLevel().registryAccess();
            if (table.getPath().equals("annex/vault_wrong_stop")) {
                prize(loot, context.getRandom(), registries);
            } else if (table.getPath().equals("annex/airdrop")) {
                airdrop(loot, context.getRandom(), context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Player p ? p : null, registries);
            } else {
                float depth = context.getParamOrNull(LootContextParams.ORIGIN) instanceof Vec3 at ? Annex.depth(context.getLevel(), BlockPos.containing(at)) : 0;
                float more = table.getPath().equals("annex/guard") ? ARMED : 1;
                fill(loot, context.getRandom(), depth, table.getPath().startsWith("annex/vault_"), more, context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Player p ? p : null, registries);
            }
            loot.removeIf(ItemStack::isEmpty);
            return loot;
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }
}
