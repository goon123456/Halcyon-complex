package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.compat.Trinkets;
import com.halcyon.lift.Lifts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.ModList;

/**
 * Everything that was taken off people on the floor of the trials, by whose it is. It is kept with the world and not in any box, so nothing that happens to
 * them, to the rooms or to the server loses any of it. It comes back out of a locker behind the trials, or by itself once there is no way to that locker.
 */
final class Belongings extends SavedData {
    /** One thing, and where it was: a slot of the inventory, or one that Curios adds. */
    private record Kept(String where, int slot, ItemStack stack) {}
    /** What was taken at one time, and under which lift and layout. */
    private record Bundle(int id, int epoch, List<Kept> things) {}

    private static final String OWN = "";
    private static final boolean CURIOS = ModList.get().isLoaded("curios");

    private final Map<UUID, List<Bundle>> all = new HashMap<>();
    /** What a mod that is gone now has left: kept as it was written, in case it comes back. */
    private final Map<UUID, ListTag> unread = new HashMap<>();

    static Belongings get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Belongings::new, Belongings::load), "halcyon_belongings");
    }

    /** Both at once, or a server that falls over in between would have it twice or not at all. */
    private static void write(ServerPlayer who) {
        ((com.halcyon.mixin.PlayerListAccessor) who.server.getPlayerList()).halcyon$save(who);
        who.server.overworld().getDataStorage().save();
    }

    boolean has(ServerPlayer who) {
        return all.containsKey(who.getUUID());
    }

    int count(UUID who) {
        return all.getOrDefault(who, List.of()).stream().mapToInt(b -> b.things.stream().mapToInt(k -> k.stack.getCount()).sum()).sum();
    }

    /** Takes all they have. */
    void take(ServerPlayer who, Annex.Place place) {
        who.closeContainer(); // what the mouse holds goes back first
        List<Kept> things = new ArrayList<>();
        ItemStack held = who.inventoryMenu.getCarried();
        if (!held.isEmpty()) {
            things.add(new Kept(OWN, -1, held.copy()));
            who.inventoryMenu.setCarried(ItemStack.EMPTY);
        }
        for (int i = 0; i < 4; i++) { // and what lies in the small grid
            ItemStack part = who.inventoryMenu.getCraftSlots().removeItemNoUpdate(i);
            if (!part.isEmpty()) things.add(new Kept(OWN, -1, part));
        }
        Inventory bag = who.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (stack.isEmpty()) continue;
            things.add(new Kept(OWN, i, stack.copy()));
            bag.setItem(i, ItemStack.EMPTY);
        }
        if (CURIOS) Trinkets.take(who, (kind, slot, stack) -> things.add(new Kept(kind, slot, stack)));
        who.inventoryMenu.broadcastChanges();
        if (things.isEmpty()) return;
        all.computeIfAbsent(who.getUUID(), k -> new ArrayList<>()).add(new Bundle(place.id(), place.epoch(), things));
        setDirty();
        write(who);
        Halcyon.LOGGER.info("Took {} stacks off {} on the floor of the trials", things.size(), who.getGameProfile().getName());
    }

    /** What somebody does to every stack that is kept for a player: what comes back is kept instead. */
    void each(ServerPlayer who, java.util.function.UnaryOperator<ItemStack> with) {
        List<Bundle> mine = all.get(who.getUUID());
        if (mine == null) return;
        for (Bundle bundle : mine) bundle.things.replaceAll(kept -> {
            ItemStack now = with.apply(kept.stack);
            if (now == kept.stack) return kept;
            setDirty();
            return new Kept(kept.where, kept.slot, now);
        });
        if (mine.stream().anyMatch(b -> b.things.removeIf(k -> k.stack.isEmpty()))) setDirty();
    }

    /** Gives them back all there is, each thing to where it was if that is free. True if there was anything. */
    boolean give(ServerPlayer who) {
        return give(who, all.remove(who.getUUID()));
    }

    private boolean give(ServerPlayer who, List<Bundle> bundles) {
        if (bundles == null || bundles.isEmpty()) return false;
        List<ItemStack> rest = new ArrayList<>();
        int count = 0;
        for (Bundle bundle : bundles) for (Kept kept : bundle.things) {
            count++;
            boolean back = false;
            if (kept.where.equals(OWN)) {
                if (kept.slot >= 0 && kept.slot < who.getInventory().getContainerSize() && who.getInventory().getItem(kept.slot).isEmpty()) {
                    who.getInventory().setItem(kept.slot, kept.stack);
                    back = true;
                }
            } else if (CURIOS) back = Trinkets.put(who, kept.where, kept.slot, kept.stack);
            if (!back) rest.add(kept.stack);
        }
        for (ItemStack stack : rest) {
            who.getInventory().add(stack); // takes what fits
            if (stack.isEmpty()) continue;
            ItemEntity dropped = who.drop(stack, false);
            if (dropped == null) continue;
            dropped.setNoPickUpDelay();
            dropped.setTarget(who.getUUID());
            dropped.setUnlimitedLifetime();
        }
        who.inventoryMenu.broadcastChanges();
        setDirty();
        write(who);
        Halcyon.LOGGER.info("Gave {} stacks back to {}", count, who.getGameProfile().getName());
        return true;
    }

    /** Whatever lies under a layout that no lift leads to any more goes back to whom it belongs, wherever they are. */
    void sweep(MinecraftServer server) {
        if (all.isEmpty()) return;
        Lifts lifts = Lifts.get(server);
        for (ServerPlayer who : server.getPlayerList().getPlayers()) {
            List<Bundle> mine = all.get(who.getUUID());
            if (mine == null || !who.isAlive() || who.isSpectator()) continue;
            List<Bundle> lost = mine.stream().filter(b -> lifts.epoch(b.id) != b.epoch).toList();
            if (lost.isEmpty()) continue;
            List<Bundle> left = new ArrayList<>(mine);
            left.removeAll(lost);
            if (left.isEmpty()) all.remove(who.getUUID());
            else all.put(who.getUUID(), left);
            give(who, lost);
        }
    }

    private static Belongings load(CompoundTag tag, HolderLookup.Provider registries) {
        Belongings b = new Belongings();
        for (Tag each : tag.getList("People", Tag.TAG_COMPOUND)) {
            CompoundTag person = (CompoundTag) each;
            UUID who = person.getUUID("Who");
            List<Bundle> bundles = new ArrayList<>();
            for (Tag one : person.getList("Bundles", Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) one;
                List<Kept> things = new ArrayList<>();
                for (Tag thing : t.getList("Things", Tag.TAG_COMPOUND)) {
                    CompoundTag k = (CompoundTag) thing;
                    ItemStack.parse(registries, k.getCompound("Item")).ifPresentOrElse(stack -> things.add(new Kept(k.getString("Where"), k.getInt("Slot"), stack)),
                            () -> b.unread.computeIfAbsent(who, u -> new ListTag()).add(k));
                }
                bundles.add(new Bundle(t.getInt("Lift"), t.getInt("Epoch"), things));
            }
            for (Tag thing : person.getList("Unread", Tag.TAG_COMPOUND)) b.unread.computeIfAbsent(who, u -> new ListTag()).add(thing);
            if (!bundles.isEmpty()) b.all.put(who, bundles);
        }
        return b;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Map<UUID, CompoundTag> people = new LinkedHashMap<>();
        all.forEach((who, bundles) -> {
            ListTag list = new ListTag();
            for (Bundle bundle : bundles) {
                CompoundTag t = new CompoundTag();
                t.putInt("Lift", bundle.id);
                t.putInt("Epoch", bundle.epoch);
                ListTag things = new ListTag();
                for (Kept kept : bundle.things) {
                    CompoundTag k = new CompoundTag();
                    k.putString("Where", kept.where);
                    k.putInt("Slot", kept.slot);
                    k.put("Item", kept.stack.save(registries));
                    things.add(k);
                }
                t.put("Things", things);
                list.add(t);
            }
            people.computeIfAbsent(who, k -> new CompoundTag()).put("Bundles", list);
        });
        unread.forEach((who, things) -> people.computeIfAbsent(who, k -> new CompoundTag()).put("Unread", things.copy()));
        ListTag list = new ListTag();
        people.forEach((who, person) -> {
            person.putUUID("Who", who);
            list.add(person);
        });
        tag.put("People", list);
        return tag;
    }
}
