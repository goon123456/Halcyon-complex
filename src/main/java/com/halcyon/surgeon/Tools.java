package com.halcyon.surgeon;

import com.halcyon.entity.Fallen;
import com.halcyon.facility.Trials;
import com.halcyon.hunt.Burrow;
import com.halcyon.infection.Numb;
import com.halcyon.hunt.Clutch;
import com.halcyon.infection.Fits;
import com.halcyon.limb.Body;
import com.halcyon.limb.Limb;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What the mad surgeon has in their bag. Anybody can carry it, but it does nothing in the hand of somebody who is not an operator. */
public final class Tools {
    private Tools() {}

    public static boolean may(Player by) {
        return by.hasPermissions(2) && !by.isSpectator();
    }

    /** Whether the hand does something with this, whoever lies there, and does not take hold of them instead. */
    public static boolean held(Player by) {
        Item item = by.getMainHandItem().getItem();
        return may(by) && !by.isShiftKeyDown() && (item instanceof LimbSawItem || item instanceof SyringeItem || item instanceof HeadTrapItem || item instanceof com.halcyon.limb.ArmItem && Aim.at(by, true) != null);
    }

    /** One of each that they have not got. */
    public static void give(ServerPlayer to) {
        List<Item> all = new ArrayList<>();
        all.add(ModItems.LIMB_SAW.get());
        ModItems.SYRINGES.values().forEach(s -> all.add(s.get()));
        all.add(ModItems.HEAD_TRAP.get());
        for (Item item : all) if (!to.getInventory().hasAnyMatching(s -> s.is(item))) give(to, new ItemStack(item));
    }

    public static void give(ServerPlayer to, ItemStack what) {
        if (!to.getInventory().add(what) && !what.isEmpty()) to.drop(what, false);
    }

    /** As if none of it had ever happened. */
    public static void mend(ServerPlayer who) {
        for (Limb l : Limb.values()) Body.heal(who, l);
        Clutch.end(who);
        Burrow.end(who);
        Fits.stop(who);
        Trials.open(who);
        Dose.wearOff(who);
        if (who.getVehicle() instanceof Fallen f && f.asleep()) f.wake();
    }

    public static void scream(ServerPlayer who, float volume) {
        Numb.cry(who, ModSounds.ENDING_SCREAM.get(), ModSounds.ENDING_BREATH.get(), volume, 0.95f + who.getRandom().nextFloat() * 0.12f);
    }

    public static void groan(ServerPlayer who, float volume) {
        Numb.cry(who, ModSounds.ENDING_SQUEEZED.get(), ModSounds.ENDING_BREATH.get(), volume, 0.95f + who.getRandom().nextFloat() * 0.15f);
    }

    /** It hurts, and it does not kill. */
    static void harm(ServerPlayer who, float amount) {
        if (!who.isCreative() && !com.halcyon.hunt.Down.is(who)) who.setHealth(Math.max(Math.min(who.getHealth(), 4), who.getHealth() - amount));
    }
}
