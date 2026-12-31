package com.halcyon.infection;

import com.halcyon.entity.Bound;
import com.halcyon.entity.Fallen;
import com.halcyon.entity.Surgery;
import com.halcyon.hunt.Down;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The same injector with something else in it, for somebody who is down: through the breastbone, and they are on their feet. Nobody can do it to themselves. */
public class AdrenalineItem extends CureItem {
    private static final double REACH = 3;
    /** What they get up with, and how long their heart races. */
    private static final float HEALTH = 6;
    private static final int RACES = 200;

    public AdrenalineItem(Properties properties) {
        super(properties);
    }

    public static boolean ready(ItemStack stack) {
        return stack.getItem() instanceof AdrenalineItem && !spent(stack);
    }

    public static boolean uses(LivingEntity who) {
        return who.isUsingItem() && who.getUseItem().getItem() instanceof AdrenalineItem;
    }

    /** Whoever lies closest, on the floor or on a table, and is not being carried off. */
    @Nullable
    public static Bound target(LivingEntity who) {
        Bound best = null;
        for (Bound b : who.level().getEntitiesOfClass(Bound.class, who.getBoundingBox().inflate(REACH), b -> b instanceof Fallen f ? f.holder() == null : b instanceof Surgery s && s.wound())) {
            if (b.occupant() == null || b.occupant() == who || !Down.is(b.occupant()) || b.distanceToSqr(who) > REACH * REACH) continue;
            if (best == null || b.distanceToSqr(who) < best.distanceToSqr(who)) best = b;
        }
        return best;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (spent(stack) || Down.is(player) || Down.held(player) != null || target(player) == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int remaining) {
        if (!level.isClientSide && LENGTH - remaining < DRAINED && target(who) == null) { // somebody else has taken them, or it is too late
            who.stopUsingItem();
            return;
        }
        super.onUseTick(level, who, stack, remaining);
        if (LENGTH - remaining == STAB && !level.isClientSide && target(who) instanceof Bound b) Fallen.voice(b.occupant(), ModSounds.ENDING_SQUEEZED.get(), 1.8f, 1.15f);
    }

    @Override
    protected void inject(ServerPlayer player, ItemStack stack) {
        if (!(target(player) instanceof Bound b) || !(b.occupant() instanceof ServerPlayer on)) return;
        on.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, RACES, 0, false, false, true));
        Down.end(on, HEALTH);
        on.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        Fallen.voice(on, ModSounds.ENDING_GASP.get(), 2, 1.05f);
        empty(player, stack);
    }
}
