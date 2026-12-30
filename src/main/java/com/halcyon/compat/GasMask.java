package com.halcyon.compat;

import com.halcyon.Halcyon;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * Fracture Point's gas mask, if it is installed. Anything of ours that gets into someone through the air should ask here first.
 * Their mask only knows the effects its pack lists, so the filter is used up here, by their rules: a second of it for every second
 * it is stopping something. If their code has moved in another version, a mask does nothing against us, but the game still runs.
 */
public final class GasMask {
    private static final String THEIRS = "com.raiiiden.fracturepoint.gear.";
    /** What they wear, in armour slots and trinket slots; whether a thing is a mask; whether its glass is broken; seconds left in its filter, and when full. */
    private static MethodHandle worn, isMask, broken, left, setLeft, capacity;
    private static boolean works;
    /** When each player's filter last lost a second. */
    private static final Map<Player, Long> USED = new WeakHashMap<>();

    static {
        if (ModList.get().isLoaded("fracturepoint")) {
            try {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Class<?> mask = Class.forName(THEIRS + "Respirator");
                worn = lookup.findStatic(Class.forName(THEIRS + "GearMenus"), "worn", MethodType.methodType(List.class, Player.class));
                broken = lookup.findStatic(Class.forName(THEIRS + "LensGlass"), "broken", MethodType.methodType(boolean.class, ItemStack.class));
                isMask = lookup.findStatic(mask, "isRespirator", MethodType.methodType(boolean.class, ItemStack.class));
                left = lookup.findStatic(mask, "filterLeft", MethodType.methodType(int.class, ItemStack.class));
                setLeft = lookup.findStatic(mask, "setFilterLeft", MethodType.methodType(void.class, ItemStack.class, int.class));
                capacity = lookup.findStatic(mask, "capacity", MethodType.methodType(int.class, ItemStack.class));
                works = true;
            } catch (ReflectiveOperationException | LinkageError e) {
                failed(e);
            }
        }
    }

    private GasMask() {}

    /** For something that goes on for as long as they stand in it, however often it asks. True if it did not get through. */
    public static boolean filters(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = USED.get(player);
        boolean due = last == null || now - last >= 20 || now < last;
        if (!filters(player, due ? 1 : 0)) return false;
        if (due) USED.put(player, now);
        return true;
    }

    /** For one big breath of something, worth this many seconds of filter. True if it did not get through. */
    public static boolean filters(ServerPlayer player, int seconds) {
        if (!works || player.isCreative() || player.isSpectator()) return false;
        try {
            for (Object o : (List<?>) worn.invoke((Player) player)) {
                ItemStack stack = (ItemStack) o;
                if (!(boolean) isMask.invoke(stack) || (boolean) broken.invoke(stack)) continue;
                int before = (int) left.invoke(stack);
                if (before <= 0) continue;
                if (seconds > 0) use(player, stack, before, Math.max(0, before - seconds));
                return true;
            }
        } catch (Throwable e) {
            works = false;
            failed(e);
        }
        return false;
    }

    /** Theirs says these things too, but only for the effects it stops itself. */
    private static void use(ServerPlayer player, ItemStack mask, int before, int after) throws Throwable {
        setLeft.invoke(mask, after);
        int low = (int) capacity.invoke(mask) / 5;
        if (after == 0) {
            player.displayClientMessage(Component.translatable("message.fracturepoint.filter.spent").withStyle(ChatFormatting.RED), true);
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.5f, 1.4f);
        } else if (before > low && after <= low) {
            player.displayClientMessage(Component.translatable("message.fracturepoint.filter.low").withStyle(ChatFormatting.GOLD), true);
        }
    }

    private static void failed(Throwable e) {
        Halcyon.LOGGER.warn("This version of Fracture Point is not the one Halcyon knows, so its gas mask will not stop the Moth's dust or the Rosemaw's breath", e);
    }
}
