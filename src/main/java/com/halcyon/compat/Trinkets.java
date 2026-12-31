package com.halcyon.compat;

import java.util.List;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

/** The slots that Curios adds for masks, backpacks and the like. Only touch this class if Curios is installed. */
public final class Trinkets {
    private Trinkets() {}

    /** Puts it on, if nothing is worn there. False if something is, or if there is no such slot. */
    public static boolean wear(Player player, String slot, ItemStack stack) {
        return CuriosApi.getCuriosInventory(player).flatMap(all -> all.getStacksHandler(slot)).map(kind -> {
            if (kind.getSlots() == 0 || !kind.getStacks().getStackInSlot(0).isEmpty()) return false;
            kind.getStacks().setStackInSlot(0, stack);
            return true;
        }).orElse(false);
    }

    public interface Each { void one(String kind, int slot, ItemStack stack); }

    /** Takes everything out of them, and says what was where. */
    public static void take(Player player, Each each) {
        CuriosApi.getCuriosInventory(player).ifPresent(all -> all.getCurios().forEach((kind, slots) -> {
            for (int i = 0; i < slots.getSlots(); i++) {
                ItemStack stack = slots.getStacks().getStackInSlot(i);
                if (stack.isEmpty()) continue;
                each.one(kind, i, stack.copy());
                slots.getStacks().setStackInSlot(i, ItemStack.EMPTY);
            }
        }));
    }

    /** Puts something back where it was. False if there is something else, or no such slot any more. */
    public static boolean put(Player player, String kind, int slot, ItemStack stack) {
        return CuriosApi.getCuriosInventory(player).flatMap(all -> all.getStacksHandler(kind)).map(slots -> {
            if (slot >= slots.getSlots() || !slots.getStacks().getStackInSlot(slot).isEmpty()) return false;
            slots.getStacks().setStackInSlot(slot, stack);
            return true;
        }).orElse(false);
    }

    /** All of them, to be put on somebody else with load. */
    @Nullable
    public static Tag save(Player player) {
        return CuriosApi.getCuriosInventory(player).map(all -> all.writeTag().copy()).orElse(null);
    }

    public static void load(Player player, Tag saved) {
        CuriosApi.getCuriosInventory(player).ifPresent(all -> all.readTag(saved));
    }

    /** Everything worn in them. */
    public static List<String> worn(Player player) {
        return CuriosApi.getCuriosInventory(player).stream().flatMap(all -> all.getCurios().entrySet().stream())
                .flatMap(e -> IntStream.range(0, e.getValue().getSlots()).mapToObj(i -> e.getValue().getStacks().getStackInSlot(i)).filter(s -> !s.isEmpty()).map(s -> e.getKey() + " " + s + " " + s.getComponentsPatch())).toList();
    }
}
