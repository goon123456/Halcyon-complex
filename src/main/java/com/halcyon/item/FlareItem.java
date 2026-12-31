package com.halcyon.item;

import com.halcyon.Config;
import com.halcyon.entity.Flare;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Use one to strike it, use it again to throw it. It burns only in a hand or on the ground: put away, it falls at your feet. */
public class FlareItem extends Item {
    public FlareItem(Properties properties) {
        super(properties);
    }

    public static Item item() {
        return ModItems.FLARE.get();
    }

    public static int burnTicks() {
        return Config.FLARE_SECONDS.get() * 20;
    }

    public static ItemStack burning(long end) {
        ItemStack stack = new ItemStack(item());
        stack.set(ModComponents.BURNS_UNTIL, end);
        return stack;
    }

    /** Struck, whether or not there is any of it left. */
    public static boolean lit(ItemStack stack) {
        return stack.getItem() instanceof FlareItem && stack.has(ModComponents.BURNS_UNTIL);
    }

    public static boolean burns(ItemStack stack, Level level) {
        return lit(stack) && level.getGameTime() < end(stack);
    }

    public static long end(ItemStack stack) {
        return stack.getOrDefault(ModComponents.BURNS_UNTIL, 0L);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (lit(stack)) {
            fling(level, player, stack);
            stack.shrink(1);
            player.awardStat(Stats.ITEM_USED.get(this));
            player.getCooldowns().addCooldown(this, 8);
            return InteractionResultHolder.success(stack.isEmpty() ? next(player) : stack);
        }
        ItemStack rest = stack.copy();
        if (!player.hasInfiniteMaterials()) rest.shrink(1);
        ItemStack burning = burning(level.getGameTime() + burnTicks());
        player.setItemInHand(hand, burning);
        if (!rest.isEmpty() && !player.getInventory().add(rest)) player.drop(rest, false);
        player.getCooldowns().addCooldown(this, 12); // a button held down does not throw it at once
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.FLARE_STRIKE.get(), player.getSoundSource(), 0.9f, 0.95f + level.random.nextFloat() * 0.1f);
        if (!player.isSpectator()) Noise.emit((ServerLevel) level, player.position(), 10, player);
        return InteractionResultHolder.success(burning);
    }

    /** The rest of them, for the hand that has just thrown one. */
    private static ItemStack next(Player player) {
        Inventory all = player.getInventory();
        for (int i = 0; i < all.items.size(); i++) {
            ItemStack stack = all.items.get(i);
            if (!(stack.getItem() instanceof FlareItem) || lit(stack)) continue;
            all.items.set(i, ItemStack.EMPTY);
            return stack;
        }
        return ItemStack.EMPTY;
    }

    private static void fling(Level level, Player player, ItemStack stack) {
        Flare flare = ModEntities.FLARE.get().create(level);
        Vec3 look = player.getLookAngle();
        flare.setEnd(end(stack));
        flare.setOwner(player);
        flare.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
        boolean soft = player.isShiftKeyDown(); // only let go of, a step ahead
        flare.setDeltaMovement(look.scale(soft ? 0.28 : 0.95).add(0, soft ? 0.05 : 0.12, 0).add(player.getKnownMovement().multiply(1, 0, 1)));
        level.addFreshEntity(flare);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.FLARE_THROW.get(), player.getSoundSource(), soft ? 0.25f : 0.6f, 0.95f + level.random.nextFloat() * 0.1f);
    }

    private static Flare fallen(Level level, Vec3 at, Vec3 speed, ItemStack stack) {
        Flare flare = ModEntities.FLARE.get().create(level);
        flare.setEnd(end(stack));
        flare.setPos(at);
        flare.setDeltaMovement(speed);
        return flare;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity by, int slot, boolean selected) {
        if (!lit(stack) || !(level instanceof ServerLevel server)) return;
        if (level.getGameTime() >= end(stack)) {
            stack.shrink(1);
            level.playSound(null, by.getX(), by.getEyeY(), by.getZ(), ModSounds.FLARE_OUT.get(), by.getSoundSource(), 0.7f, 1);
            return;
        }
        if (by instanceof LivingEntity body && body.getMainHandItem() != stack && body.getOffhandItem() != stack) {
            level.addFreshEntity(fallen(level, by.position().add(0, by.getBbHeight() * 0.5, 0), by.getLookAngle().multiply(0.12, 0, 0.12), stack));
            stack.shrink(1);
            return;
        }
        if ((by.tickCount + by.getId()) % 40 == 0 && !by.isSpectator()) Noise.hiss(server, by.position(), 8, by);
    }

    /** Dropped, or left by the dead: it is the burning thing itself that falls. */
    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return lit(stack);
    }

    @Override
    public Entity createEntity(Level level, Entity item, ItemStack stack) {
        return fallen(level, item.position(), item.getDeltaMovement(), stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (lit(stack)) lines.add(Component.translatable("item.halcyon.flare.lit").withStyle(ChatFormatting.GRAY));
        else {
            lines.add(Component.translatable("item.halcyon.flare.about", Config.FLARE_SECONDS.get()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.halcyon.flare.about2").withStyle(ChatFormatting.GRAY));
        }
    }
}
