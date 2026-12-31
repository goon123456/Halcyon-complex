package com.halcyon.limb;

import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModItems;
import com.mojang.authlib.GameProfile;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.api.item.IGun;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.component.ResolvableProfile;
import net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Being without an arm. It is always the one that does not hold the gun. Until it is sewn back on there is nothing in the other hand,
 * nothing that takes two hands works, and digging is slow. Dying gives it back.
 */
public final class Arms {
    /** Somebody's arm: whose it is, and which. */
    public record Owner(UUID id, String name, boolean right) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id);
            tag.putString("Name", name);
            tag.putBoolean("Right", right);
            return tag;
        }

        public static Owner load(CompoundTag tag) {
            return new Owner(tag.hasUUID("Id") ? tag.getUUID("Id") : new UUID(0, 0), tag.getString("Name"), tag.getBoolean("Right"));
        }

        public ItemStack item() {
            ItemStack stack = new ItemStack(ModItems.ARM.get());
            stack.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(id, name.isEmpty() ? "?" : name)));
            stack.set(ModComponents.RIGHT, right);
            return stack;
        }

        /** Whose arm this is, or null for one that nobody misses. */
        @Nullable
        public static Owner of(ItemStack stack) {
            ResolvableProfile p = stack.get(DataComponents.PROFILE);
            return p == null || p.id().isEmpty() ? null : new Owner(p.id().get(), p.name().orElse(""), stack.getOrDefault(ModComponents.RIGHT, false));
        }
    }

    private Arms() {}

    public static boolean lost(@Nullable LivingEntity who) {
        return who instanceof Player p && p.getData(ModAttachments.ARM_LOST);
    }

    /** The side that is missing, or would be. */
    public static HumanoidArm side(LivingEntity who) {
        return who.getMainArm().getOpposite();
    }

    /** Off it comes. Whatever it held goes to the other things they carry, or on the floor. */
    public static Owner take(Player p) {
        p.setData(ModAttachments.ARM_LOST, true);
        empty(p);
        return new Owner(p.getUUID(), p.getGameProfile().getName(), side(p) == HumanoidArm.RIGHT);
    }

    public static void give(Player p) {
        p.setData(ModAttachments.ARM_LOST, false);
    }

    private static void empty(Player p) {
        ItemStack held = p.getOffhandItem();
        if (held.isEmpty()) return;
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (!p.getInventory().add(held) && !held.isEmpty()) p.drop(held, true);
    }

    /** Without one, or with one of them round a friend. */
    private static boolean single(LivingEntity who) {
        return lost(who) || com.halcyon.hunt.Down.held(who) != null;
    }

    // ------------------------------------------------------------------ what cannot be done with one

    /** Pistols can be fired with one hand. Nothing else can. */
    public static boolean needsTwo(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun != null) return TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).map(i -> !"pistol".equals(i.getType())).orElse(true);
        return stack.getItem() instanceof ProjectileWeaponItem;
    }

    private static long told;

    /** It sags, and rattles. That has to do. */
    private static void tell(LivingEntity who) {
        if (!who.level().isClientSide || !(who instanceof Player p) || Math.abs(p.level().getGameTime() - told) < 15) return;
        told = p.level().getGameTime();
        p.setXRot(Math.min(90, p.getXRot() + 5));
        p.playSound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.7f, 0.7f);
    }

    public static void onShoot(GunShootEvent event) {
        if (!single(event.getShooter()) || !needsTwo(event.getGunItemStack())) return;
        event.setCanceled(true);
        tell(event.getShooter());
    }

    public static void onReload(GunReloadEvent event) {
        if (!single(event.getEntity()) || !needsTwo(event.getGunItemStack())) return;
        event.setCanceled(true);
        tell(event.getEntity());
    }

    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (!single(event.getEntity()) || event.getHand() == InteractionHand.MAIN_HAND && !needsTwo(event.getItemStack())) return;
        if (IGun.getIGunOrNull(event.getItemStack()) != null) return; // that is only aiming
        event.setCanceled(true);
        tell(event.getEntity());
    }

    public static void onSwap(LivingSwapItemsEvent.Hands event) {
        if (single(event.getEntity())) event.setCanceled(true);
    }

    public static void onDig(PlayerEvent.BreakSpeed event) {
        if (single(event.getEntity())) event.setNewSpeed(event.getNewSpeed() * 0.6f);
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && lost(p)) empty(p);
    }
}
