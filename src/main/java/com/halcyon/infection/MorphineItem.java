package com.halcyon.infection;

import com.halcyon.entity.Bound;
import com.halcyon.entity.Fallen;
import com.halcyon.entity.Surgery;
import com.halcyon.hunt.Down;
import com.halcyon.registry.ModComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The same injector with morphine in it: into the thigh of whoever lies there, or into one's own arm if nobody does. */
public class MorphineItem extends AdrenalineItem {
    public MorphineItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean takes(Bound b) {
        return b instanceof Fallen f ? f.holder() == null : b instanceof Surgery;
    }

    /** Settled when it begins, so that nobody who lies down meanwhile changes where the needle goes. */
    @Override
    protected boolean intoOther(ItemStack stack) {
        return stack.getOrDefault(ModComponents.INTO_OTHER, false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (spent(stack) || Down.is(player) || Down.held(player) != null || player.isPassenger()) return InteractionResultHolder.pass(stack);
        stack.set(ModComponents.INTO_OTHER, target(player, stack) != null);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    protected void pricked(LivingEntity by, ItemStack stack) {}

    @Override
    protected void inject(ServerPlayer player, ItemStack stack) {
        LivingEntity to = player;
        if (intoOther(stack)) {
            Bound b = target(player, stack);
            if (b == null || b.occupant() == null) return;
            to = b.occupant();
        }
        Numb.Dose.INJECTOR.give(to);
        empty(player, stack);
    }
}
