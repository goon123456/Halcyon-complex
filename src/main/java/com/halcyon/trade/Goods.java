package com.halcyon.trade;

import com.halcyon.registry.ModItems;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.api.item.builder.AttachmentItemBuilder;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What the Quartermaster has on its shelves, and for how many points. A few of each kind, and there is never much ammunition. */
public final class Goods {
    /** How many places it has for anything that is not a gun. */
    public static final int THINGS = 13;

    private Goods() {}

    /** @param left how many times it can still be bought */
    public record Offer(ItemStack item, int price, int left) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.composite(ItemStack.STREAM_CODEC, Offer::item, ByteBufCodecs.VAR_INT, Offer::price, ByteBufCodecs.VAR_INT, Offer::left, Offer::new);

        public Offer less() {
            return new Offer(item, price, left - 1);
        }

        public CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.put("Item", item.save(registries));
            tag.putInt("Price", price);
            tag.putInt("Left", left);
            return tag;
        }

        /** Null if it was from a mod that is gone. */
        @Nullable
        public static Offer load(HolderLookup.Provider registries, CompoundTag tag) {
            return ItemStack.parse(registries, tag.getCompound("Item")).map(item -> new Offer(item, tag.getInt("Price"), tag.getInt("Left"))).orElse(null);
        }
    }

    private record Arm(String id, int price) {}
    private record Lot(int count, int price) {}

    /** From the cheapest to the best. The top floor has the first of these, the bottom one the last. */
    private static final Arm[] ARMS = {new Arm("glock_17", 130), new Arm("m1911", 130), new Arm("taurus943", 150), new Arm("m870", 240), new Arm("hk_mp5a5", 270), new Arm("ump45", 270), new Arm("m16a1", 400),
            new Arm("ak47", 420), new Arm("m1014", 420), new Arm("spas_12", 480), new Arm("aug", 540), new Arm("hk416d", 560), new Arm("mk14", 640), new Arm("scar_h", 700), new Arm("ai_awp", 760), new Arm("aa12", 820), new Arm("m249", 950)};
    private static final Map<String, Lot> AMMO = Map.of("9mm", new Lot(12, 30), "45acp", new Lot(10, 30), "12g", new Lot(6, 40), "556x45", new Lot(15, 60), "762x39", new Lot(15, 60),
            "308", new Lot(10, 70), "338", new Lot(5, 75), "50ae", new Lot(7, 55));
    /** For whatever else somebody's gun takes. */
    private static final Lot OTHER = new Lot(10, 70);
    private static final String[] PARTS = {"sight_552", "sight_t1", "sight_exp3", "grip_magpul_afg", "grip_cobra", "laser_compact", "light_extended_mag_1", "extended_mag_1", "muzzle_silencer_knight_qd", "scope_acog_ta31", "muzzle_brake_cyclone_d2", "stock_moe"};

    /**
     * @param depth 0 on the top floor, 1 on the bottom one
     * @param near who is there. It has seen their guns, and lays out something for them
     */
    public static List<Offer> roll(RandomSource random, float depth, Collection<? extends Player> near, HolderLookup.Provider registries) {
        List<Offer> all = new ArrayList<>();
        Set<ResourceLocation> calibres = new LinkedHashSet<>();
        List<ResourceLocation> theirs = new ArrayList<>();
        for (Player p : near) for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ResourceLocation takes = takes(p.getInventory().getItem(i));
            if (takes != null && !theirs.contains(takes)) theirs.add(takes);
        }
        Collections.shuffle(theirs, new java.util.Random(random.nextLong()));
        theirs.stream().limit(2).forEach(calibres::add);

        int last = -1;
        for (int i = 0; i < 2; i++) {
            int at = Math.clamp(Math.round((ARMS.length - 1) * (depth * 0.8f + (random.nextFloat() - 0.3f) * 0.4f)), 0, ARMS.length - 1);
            if (at == last) at = at == 0 ? 1 : at - 1;
            last = at;
            ItemStack gun = gun(ARMS[at].id, registries);
            if (gun.isEmpty()) continue;
            all.add(new Offer(gun, ARMS[at].price, 1));
            if (i == 0 && takes(gun) instanceof ResourceLocation takes) calibres.add(takes);
        }
        if (calibres.size() < 3) calibres.add(tacz(depth < 0.35f ? "9mm" : random.nextBoolean() ? "556x45" : "12g"));
        for (ResourceLocation calibre : calibres) if (TimelessAPI.getCommonAmmoIndex(calibre).isPresent()) {
            Lot lot = calibre.getNamespace().equals("tacz") ? AMMO.getOrDefault(calibre.getPath(), OTHER) : OTHER;
            all.add(new Offer(AmmoItemBuilder.create().setId(calibre).setCount(lot.count).build(), lot.price, 1 + random.nextInt(3)));
        }
        ResourceLocation part = tacz(PARTS[random.nextInt(PARTS.length)]);
        if (random.nextFloat() < 0.6f && TimelessAPI.getCommonAttachmentIndex(part).isPresent()) all.add(new Offer(AttachmentItemBuilder.create().setId(part).setCount(1).build(), 90, 1));

        all.add(new Offer(new ItemStack(ModItems.SOLVENT.get()), 70, 1 + random.nextInt(2)));
        if (random.nextFloat() < 0.6f) all.add(new Offer(new ItemStack(ModItems.TRAUMA_KIT.get()), 85, 1 + random.nextInt(2)));
        if (random.nextFloat() < 0.4f) all.add(new Offer(new ItemStack(ModItems.ADRENALINE.get()), 170, 1));
        if (random.nextFloat() < 0.35f + 0.25f * depth) all.add(new Offer(new ItemStack(ModItems.CURE.get()), 240, 1));
        if (random.nextFloat() < 0.35f) all.add(new Offer(new ItemStack(Items.MILK_BUCKET), 25, 1)); // for venom
        if (random.nextFloat() < 0.4f) other(all, "packengine:fracturepoint_gas_filter", 1, 80, 1);

        List<Offer> food = new ArrayList<>(List.of(new Offer(new ItemStack(Items.BREAD, 3), 12, 3), new Offer(new ItemStack(Items.BAKED_POTATO, 4), 14, 2), new Offer(new ItemStack(Items.COOKED_BEEF, 2), 22, 2),
                new Offer(new ItemStack(Items.DRIED_KELP, 8), 10, 2), new Offer(new ItemStack(Items.HONEY_BOTTLE), 12, 2), new Offer(new ItemStack(Items.GOLDEN_CARROT, 2), 32, 1), new Offer(new ItemStack(Items.COOKED_PORKCHOP, 2), 18, 2)));
        Collections.shuffle(food, new java.util.Random(random.nextLong()));
        int eat = all.size();
        all.addAll(food.subList(0, 3));

        if (random.nextFloat() < 0.35f) all.add(new Offer(new ItemStack(ModItems.FUSE.get()), 110, 1));
        if (random.nextFloat() < 0.6f) other(all, "halcyon:flare", 2, 25, 3);
        if (random.nextFloat() < 0.4f) all.add(new Offer(new ItemStack(ModItems.FLASHLIGHT.get()), 45, 1));
        if (random.nextFloat() < 0.35f) all.add(new Offer(new ItemStack(ModItems.RADIO.get()), 60, 2));
        while (all.size() > 2 + THINGS) all.remove(eat); // it only has so much room
        return all;
    }

    /** From a mod that may not be there. */
    private static void other(List<Offer> all, String id, int count, int price, int left) {
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).ifPresent(item -> all.add(new Offer(new ItemStack(item, count), price, left)));
    }

    private static ResourceLocation tacz(String name) {
        return ResourceLocation.fromNamespaceAndPath("tacz", name);
    }

    /** What it is loaded with, or null if it is no gun. */
    @Nullable
    private static ResourceLocation takes(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        return gun == null ? null : TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).map(index -> index.getGunData().getAmmoId()).orElse(null);
    }

    /** With half a magazine in it. */
    private static ItemStack gun(String name, HolderLookup.Provider registries) {
        return TimelessAPI.getCommonGunIndex(tacz(name)).map(index -> {
            List<FireMode> modes = index.getGunData().getFireModeSet();
            return GunItemBuilder.create().setId(tacz(name)).setAmmoCount(Math.max(1, index.getGunData().getAmmoAmount() / 2)).setAmmoInBarrel(false)
                    .setFireMode(modes.contains(FireMode.AUTO) ? FireMode.AUTO : modes.isEmpty() ? FireMode.SEMI : modes.getFirst()).build(registries);
        }).orElse(ItemStack.EMPTY);
    }

    public static boolean isGun(ItemStack stack) {
        return IGun.getIGunOrNull(stack) != null;
    }
}
