package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.deco.StorageEntity;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * What a floor cannot be got through without is there only as often as it is needed. So that nobody can lock a floor for everybody else, those things know
 * which floor they are from, and are back in a box there as soon as whoever has them leaves the Annex, dies or logs off, or puts them where others
 * would not find them. What was bought or given has no such mark and belongs to whoever has it.
 */
public final class Keys {
    private static final Set<String> KINDS = Set.of("fuse", "red_keycard", "blue_keycard", "black_keycard", "reactor_key", "forklift_battery", "surgical_pass", "warden_keys", "fuel_can", "blast_charge");
    private static final String MARK = "halcyon_home";
    /** One that lies about goes back when nobody is this near any more, or after so many ticks: before the game would take it away. */
    private static final int NEAR = 64, LIES = 5400;

    /** Those that lie on the ground somewhere. */
    private static final Set<ItemEntity> LOOSE = new HashSet<>();

    private record Home(int id, int epoch, int floor) {}

    private Keys() {}

    /** As a box is made: marks what is in it. */
    static void mark(CompoundTag box, int id, int epoch, int floor) {
        ListTag items = box.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag thing = items.getCompound(i);
            String name = thing.getString("id");
            if (!name.startsWith(Halcyon.MODID + ":") || !KINDS.contains(name.substring(Halcyon.MODID.length() + 1))) continue;
            CompoundTag parts = thing.getCompound("components"), data = new CompoundTag();
            data.putIntArray(MARK, new int[] {id, epoch, floor});
            parts.put("minecraft:custom_data", data);
            thing.put("components", parts);
        }
    }

    @Nullable
    private static Home home(ItemStack stack) {
        CustomData data = stack.isEmpty() ? null : stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(MARK)) return null;
        int[] at = data.copyTag().getIntArray(MARK);
        return at.length == 3 && at[2] >= 0 && at[2] < Underground.FLOORS ? new Home(at[0], at[1], at[2]) : null;
    }

    // ---- back to where they belong
    /** Into the box it came out of, or another one on its floor. What belongs to a layout that is gone is gone as well. */
    private static void back(MinecraftServer server, ItemStack stack) {
        Home home = home(stack);
        if (home == null || Lifts.get(server).epoch(home.id) != home.epoch) return;
        ServerLevel level = server.getLevel(Lift.floor(home.floor));
        if (level == null) return;
        Annex.Place place = new Annex.Place(level, home.id, home.epoch, home.floor);
        Furnishing things = place.plan().things;
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        List<BlockPos> boxes = new ArrayList<>();
        for (Furnishing.Find find : things.finds) if (find.floor() == home.floor && find.item().equals(name)) boxes.add(find.at());
        int own = boxes.size();
        for (Furnishing.Box box : things.kept.get(home.floor)) if (box.piece().room() == null || box.piece().room().kind == Floor.Kind.OPEN) boxes.add(box.at());
        for (int n = stack.getCount(); n > 0; n--) {
            ItemStack one = stack.copyWithCount(1);
            if (!put(place, boxes.subList(0, own), one, true) && !put(place, boxes, one, false)) {
                Halcyon.LOGGER.warn("No box on floor {} of lift {} has room for {}", home.floor, home.id, name);
                return;
            }
        }
    }

    private static boolean put(Annex.Place place, List<BlockPos> boxes, ItemStack one, boolean without) {
        for (BlockPos local : boxes) {
            BlockPos at = place.real(local);
            if (!(place.level().getBlockEntity(at) instanceof StorageEntity box)) continue;
            int free = -1;
            boolean has = false;
            for (int i = box.getContainerSize() - 1; i >= 0; i--) {
                if (box.getItem(i).isEmpty()) free = i;
                else has |= box.getItem(i).is(one.getItem());
            }
            if (free < 0 || without && has) continue;
            box.setItem(free, one);
            box.setChanged();
            Halcyon.LOGGER.info("{} is back on floor {} of lift {}, at {}", one.getItem(), place.floor(), place.id(), at.toShortString());
            return true;
        }
        return false;
    }

    /** Takes the marked ones out of a stack: itself, or what is in it if it is a bag or a box. What is left of it is what it returns. */
    private static ItemStack empty(ItemStack stack, List<ItemStack> out) {
        if (stack.isEmpty()) return stack;
        if (home(stack) != null) {
            out.add(stack.copy());
            return ItemStack.EMPTY;
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        ItemContainerContents box = stack.get(DataComponents.CONTAINER);
        if (bundle != null && bundle.itemCopyStream().anyMatch(s -> home(s) != null)) {
            List<ItemStack> rest = new ArrayList<>();
            bundle.itemCopyStream().forEach(s -> (home(s) != null ? out : rest).add(s));
            stack = stack.copy();
            stack.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(rest));
        }
        if (box != null && box.nonEmptyStream().anyMatch(s -> home(s) != null)) {
            NonNullList<ItemStack> rest = NonNullList.withSize(box.getSlots(), ItemStack.EMPTY);
            box.copyInto(rest);
            for (int i = 0; i < rest.size(); i++) if (home(rest.get(i)) != null) out.add(rest.set(i, ItemStack.EMPTY));
            stack = stack.copy();
            stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(rest));
        }
        return stack;
    }

    private static void strip(ServerPlayer who) {
        List<ItemStack> out = new ArrayList<>();
        Inventory bag = who.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack was = bag.getItem(i), now = empty(was, out);
            if (now != was) bag.setItem(i, now);
        }
        ItemStack held = who.containerMenu.getCarried(), left = empty(held, out);
        if (left != held) who.containerMenu.setCarried(left);
        for (int i = 0; i < 4; i++) {
            ItemStack was = who.inventoryMenu.getCraftSlots().getItem(i), now = empty(was, out);
            if (now != was) who.inventoryMenu.getCraftSlots().setItem(i, now);
        }
        Belongings.get(who.server).each(who, stack -> empty(stack, out));
        if (out.isEmpty()) return;
        who.containerMenu.broadcastChanges();
        out.forEach(stack -> back(who.server, stack));
    }

    // ---- when
    static void tick(MinecraftServer server) {
        if (!Config.SHARED_ANNEX.get()) return;
        if (server.getTickCount() % 20 == 0) for (ServerPlayer who : server.getPlayerList().getPlayers()) if (who.isAlive() && !Lift.below(who.level())) strip(who);
        if (server.getTickCount() % 10 != 0 || LOOSE.isEmpty()) return;
        for (ItemEntity it : List.copyOf(LOOSE)) {
            if (it.isRemoved()) { LOOSE.remove(it); continue; }
            if (Lift.below(it.level()) && it.getAge() < LIES && it.level().getNearestPlayer(it.getX(), it.getY(), it.getZ(), NEAR, e -> e.isAlive() && !e.isSpectator()) != null) continue;
            LOOSE.remove(it);
            ItemStack stack = it.getItem().copy();
            it.discard();
            back(server, stack);
        }
    }

    public static void onDrop(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ItemEntity it) || home(it.getItem()) == null || !Config.SHARED_ANNEX.get()) return;
        it.setInvulnerable(true); // neither fire nor a blast takes it
        LOOSE.add(it);
    }

    /** Nobody hides one in a box of their own, in an ender chest or on another floor. In the box it came from it may stay. */
    public static void onClose(PlayerContainerEvent.Close event) {
        if (!(event.getEntity() instanceof ServerPlayer who) || !Config.SHARED_ANNEX.get()) return;
        List<ItemStack> out = new ArrayList<>();
        for (Slot slot : event.getContainer().slots) {
            if (slot.container instanceof Inventory || !slot.hasItem()) continue;
            Home home = home(slot.getItem());
            if (home != null && slot.container instanceof StorageEntity box && Lift.index(box.getLevel()) == home.floor && Annex.place(box.getLevel(), box.getBlockPos()) instanceof Annex.Place place
                    && place.plan().things.kept.get(home.floor).stream().anyMatch(b -> place.real(b.at()).equals(box.getBlockPos()))) continue;
            ItemStack was = slot.getItem(), now = empty(was, out);
            if (now != was) slot.set(now);
        }
        out.forEach(stack -> back(who.server, stack));
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer who && Config.SHARED_ANNEX.get()) strip(who);
    }

    /** Only on a server: in a world of their own nobody is waiting for it. */
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer who && who.server.isDedicatedServer() && Config.SHARED_ANNEX.get()) strip(who);
    }

    /** Before the players and the floors are saved, or it would be there twice. */
    public static void onStopping(ServerStoppingEvent event) {
        if (event.getServer().isDedicatedServer() && Config.SHARED_ANNEX.get()) event.getServer().getPlayerList().getPlayers().forEach(Keys::strip);
    }

    static void forget() {
        LOOSE.clear();
    }
}
