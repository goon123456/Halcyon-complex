package com.halcyon.facility;

import com.halcyon.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** For the lock at the back of a head: that of whoever stands in front of them, or their own. It takes a moment to find the hole. */
public class TrapKeyItem extends Item {
    private static final int TURNS = 34;

    public TrapKeyItem(Properties properties) {
        super(properties);
    }

    static boolean trapped(LivingEntity who) {
        return who instanceof Player p && p.isAlive() && p.getData(ModAttachments.JAW_TRAP) > 0;
    }

    /** Whether what they do with their hands now is to use one, whatever they look at. */
    public static boolean turns(Player by) {
        return by.getMainHandItem().getItem() instanceof TrapKeyItem && whom(by) != null;
    }

    /** Whom it would be used on. */
    private static Player whom(Player by) {
        Player best = null;
        Vec3 eye = by.getEyePosition(), look = by.getViewVector(1);
        for (Player p : by.level().players()) {
            Vec3 to = p.getEyePosition().subtract(eye);
            if (p != by && trapped(p) && to.length() < 2.8 && to.normalize().dot(look) > 0.8 && (best == null || p.distanceToSqr(by) < best.distanceToSqr(by))) best = p;
        }
        return best != null ? best : trapped(by) ? by : null;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity who) { return TURNS; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BRUSH; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (whom(player) == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!level.isClientSide && left % 9 == 4) level.playSound(null, who.getX(), who.getEyeY(), who.getZ(), com.halcyon.registry.ModSounds.TRIAL_TICK.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.6f);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (who instanceof ServerPlayer by && whom(by) instanceof ServerPlayer other) {
            Trials.unlock(other);
            stack.shrink(1);
        }
        return stack;
    }
}
