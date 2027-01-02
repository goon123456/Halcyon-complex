package com.halcyon.surgeon;

import com.halcyon.facility.Trials;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** What is round people's heads on the floor of the trials, for any head, anywhere. Whoever locks it has the key. Used on the same head again, it comes off. */
public class HeadTrapItem extends Item {
    private static final int LENGTH = 24, CLOCK = 20 * 90;

    public HeadTrapItem(Properties properties) {
        super(properties);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity who) { return LENGTH; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BRUSH; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!Tools.may(player) || Aim.whom(player) == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!(who instanceof ServerPlayer by) || !(Aim.whom(by) instanceof ServerPlayer on)) return stack;
        int left = on.getData(ModAttachments.JAW_TRAP);
        if (left > 0) Trials.open(on);
        else if (left == 0) {
            Trials.shut(on, CLOCK);
            Tools.groan(on, 1.8f);
            if (!by.getInventory().hasAnyMatching(s -> s.is(ModItems.TRAP_KEY.get()))) Tools.give(by, new ItemStack(ModItems.TRAP_KEY.get()));
        }
        return stack;
    }
}
