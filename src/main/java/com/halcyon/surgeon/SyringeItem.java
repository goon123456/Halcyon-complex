package com.halcyon.surgeon;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** In it goes, into whoever is in front. It is never empty. */
public class SyringeItem extends Item {
    private static final int LENGTH = 16, IN = 7, REST = 15;
    public final Dose dose;

    public SyringeItem(Dose dose, Properties properties) {
        super(properties);
        this.dose = dose;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity who) { return LENGTH; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!Tools.may(player) || Aim.whom(player) == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!(who instanceof ServerPlayer by) || LENGTH - left != IN) return;
        if (!(Aim.whom(by) instanceof ServerPlayer on)) {
            by.stopUsingItem();
            return;
        }
        Vec3 at = on.position().add(0, on.getBbHeight() * 0.75, 0);
        level.playSound(null, at.x, at.y, at.z, ModSounds.CURE_STAB.get(), SoundSource.PLAYERS, 1, 0.9f);
        Blood.hit(on, at, by.getLookAngle().scale(-1), 1.5f, Blood.Style.CUT);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!(who instanceof ServerPlayer by) || !(Aim.whom(by) instanceof ServerPlayer on)) return stack;
        level.playSound(null, on.getX(), on.getY() + 1, on.getZ(), ModSounds.CURE_FLOW.get(), SoundSource.PLAYERS, 0.9f, 1);
        by.getCooldowns().addCooldown(this, REST);
        dose.into(on);
        return stack;
    }
}
