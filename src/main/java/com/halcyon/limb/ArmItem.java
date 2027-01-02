package com.halcyon.limb;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModSounds;
import com.halcyon.surgeon.Aim;
import com.halcyon.surgeon.Tools;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Somebody's arm or leg. Its owner sews it on again with the hand they have left, or a friend who stands beside them does. */
public class ArmItem extends Item {
    public static final int LENGTH = 70;
    private static final double BESIDE = 3.5;

    public ArmItem(Properties properties) {
        super(properties);
    }

    /** Who would get it, and where. */
    private record Place(Player patient, Limb limb) {}

    /** Whoever is here to have it back: the one holding it, or somebody beside them. A mad surgeon puts it on anybody, anywhere that something is missing. */
    @Nullable
    private static Place place(Level level, LivingEntity holder, ItemStack stack) {
        Arms.Owner owner = Arms.Owner.of(stack);
        if (owner == null) return null;
        if (holder instanceof Player by && Tools.may(by)) {
            Aim aim = Aim.at(by, true);
            if (aim != null) return new Place(aim.who(), aim.limb());
        }
        Player p = level.getPlayerByUUID(owner.id());
        Limb limb = Limb.of(owner);
        return p != null && p.isAlive() && Body.of(p).gone(limb) && p.distanceToSqr(holder) < BESIDE * BESIDE ? new Place(p, limb) : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (place(level, player, stack) == null) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int remaining) {
        if (level.isClientSide) return;
        Place to = place(level, who, stack);
        if (to == null) {
            who.stopUsingItem();
            return;
        }
        Player p = to.patient;
        int t = LENGTH - remaining;
        if (t % 12 != 4) return;
        level.playSound(null, p.getX(), p.getY() + 1.3, p.getZ(), ModSounds.ARM_SEW.get(), p.getSoundSource(), 1, 0.95f + level.random.nextFloat() * 0.1f);
        Blood.hit(p, Aim.joint(p, to.limb), new Vec3(0, -0.3, 0), 2, Blood.Style.CUT);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        Place to = place(level, who, stack);
        if (to == null || level.isClientSide) return stack;
        Player p = to.patient;
        Body.sew(p, to.limb, Arms.Owner.of(stack));
        level.playSound(null, p.getX(), p.getY() + 1.3, p.getZ(), ModSounds.GORE_CRUNCH.get(), p.getSoundSource(), 0.8f, 1.4f);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 0, false, false, true));
        return ItemStack.EMPTY; // in creative too: there is only the one
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return LENGTH;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    /** It does not rot away while somebody is looking for it. */
    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;
    }

    @Override
    public Component getName(ItemStack stack) {
        Arms.Owner owner = Arms.Owner.of(stack);
        return owner == null || owner.name().isEmpty() ? super.getName(stack) : Component.translatable(getDescriptionId() + ".of", owner.name());
    }
}
