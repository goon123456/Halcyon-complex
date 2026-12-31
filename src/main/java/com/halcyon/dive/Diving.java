package com.halcyon.dive;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import com.halcyon.registry.ModSounds;
import com.tacz.guns.api.event.common.GunShootEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Being under water. With the suit on, somebody breathes from the tank they carry for as long as it lasts.
 * In the water of the Annex nobody lasts without the suit. And no gun fires with its barrel full of water, anywhere.
 */
public final class Diving {
    private static final AttributeModifier FINS = new AttributeModifier(Halcyon.id("diving_suit"), 0.45, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    /** How much of the tank a Clinger on the hose takes each tick. */
    public static final int LEAK = 11;

    private Diving() {}

    public static boolean suited(LivingEntity who) {
        return who.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof DivingSuitItem;
    }

    public static boolean under(LivingEntity who) {
        return who.isEyeInFluid(FluidTags.WATER);
    }

    /** The tank they breathe from: the first with anything in it. */
    public static ItemStack tank(Player player) {
        Inventory all = player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (AirTankItem.air(all.getItem(i)) > 0) return all.getItem(i);
        return ItemStack.EMPTY;
    }

    public static boolean has(Player player, net.minecraft.world.item.Item item) {
        Inventory all = player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (all.getItem(i).is(item)) return true;
        return false;
    }

    /** Whether they are breathing from a tank right now. */
    public static boolean breathing(Player player) {
        return under(player) && suited(player) && !tank(player).isEmpty();
    }

    /** Something lets their air out. Gives whether there was any. */
    public static boolean leak(Player player, int ticks) {
        ItemStack tank = tank(player);
        if (tank.isEmpty() || !suited(player)) return false;
        AirTankItem.set(tank, AirTankItem.air(tank) - ticks);
        return true;
    }

    /** Fills every tank they carry. Gives whether any needed it. */
    public static boolean fill(Player player) {
        boolean any = false;
        Inventory all = player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) {
            ItemStack stack = all.getItem(i);
            if (!(stack.getItem() instanceof AirTankItem) || AirTankItem.air(stack) >= AirTankItem.FULL) continue;
            AirTankItem.set(stack, AirTankItem.FULL);
            any = true;
        }
        return any;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        boolean suit = suited(p);
        AttributeInstance swim = p.getAttribute(NeoForgeMod.SWIM_SPEED);
        if (swim != null && suit != swim.hasModifier(FINS.id())) {
            if (suit) swim.addTransientModifier(FINS);
            else swim.removeModifier(FINS.id());
        }
        if (!p.isAlive() || p.isSpectator() || p.isCreative() || !under(p)) return;
        if (!suit) {
            if (!Lift.below(p.level()) || p.tickCount % 20 != 0) return; // the cold, and all that water on top of it
            p.hurt(p.damageSources().freeze(), 2);
            p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze(), p.getTicksFrozen() + 60));
            return;
        }
        ItemStack tank = tank(p);
        if (tank.isEmpty()) return; // nobody tells them: they start to drown
        int left = AirTankItem.air(tank) - 1;
        AirTankItem.set(tank, left);
        p.setAirSupply(p.getMaxAirSupply());
        ServerLevel level = p.serverLevel();
        if (p.tickCount % 76 == 0) {
            level.playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.DIVE_BREATH.get(), SoundSource.PLAYERS, 0.7f, 0.96f + p.getRandom().nextFloat() * 0.08f);
            Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.3));
            level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, at.x, at.y + 0.1, at.z, 7, 0.12, 0.1, 0.12, 0.02);
        }
        if (left == 0) level.playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.DIVE_EMPTY.get(), SoundSource.PLAYERS, 1f, 1f);
        else if (left <= AirTankItem.LOW && left % (left < 30 * 20 ? 20 : 60) == 0) p.playNotifySound(ModSounds.DIVE_LOW.get(), SoundSource.PLAYERS, 0.6f, 1f);
    }

    /** Nothing fires with its barrel under water. Knives and fists are all that is left. */
    public static void onShoot(GunShootEvent event) {
        LivingEntity shooter = event.getShooter();
        if (shooter == null || !under(shooter)) return;
        event.setCanceled(true);
        if (shooter instanceof ServerPlayer p && p.tickCount - p.getPersistentData().getInt("HalcyonWetGun") > 12) {
            p.getPersistentData().putInt("HalcyonWetGun", p.tickCount);
            p.serverLevel().playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.DIVE_GUN.get(), SoundSource.PLAYERS, 0.8f, 0.95f + p.getRandom().nextFloat() * 0.1f);
        }
    }
}
