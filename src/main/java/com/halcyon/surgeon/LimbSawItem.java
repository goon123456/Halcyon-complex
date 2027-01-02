package com.halcyon.surgeon;

import com.halcyon.blood.Blood;
import com.halcyon.deco.BoneSawItem;
import com.halcyon.hunt.Noise;
import com.halcyon.limb.Arms;
import com.halcyon.limb.Body;
import com.halcyon.limb.Limb;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Held against somebody, it goes through whichever arm or leg is looked at, faster for whoever moves the mouse with it. What comes off is in the hand of whoever did it. */
public class LimbSawItem extends Item {
    private static final int ARM = 56, LEG = 84, STROKE = 13;

    /** Whose, which, and how far through. */
    private static final class Cut {
        ServerPlayer on;
        Limb limb;
        float done;
        int ticks;
    }

    private static final Map<Player, Cut> CUTS = new WeakHashMap<>();

    public LimbSawItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!Tools.may(player) || Aim.at(player, false) == null) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) CUTS.remove(player);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!(who instanceof ServerPlayer by)) return;
        Cut cut = CUTS.computeIfAbsent(by, k -> new Cut());
        Player in = Aim.whom(by);
        if (cut.on == null) { // where it is put first is where it stays, however much they struggle
            Aim aim = Aim.at(by, false);
            if (aim == null || !(aim.who() instanceof ServerPlayer on)) {
                by.stopUsingItem();
                return;
            }
            cut.on = on;
            cut.limb = aim.limb();
            Tools.scream(on, 2.2f);
        }
        ServerPlayer on = cut.on;
        if (in != on || !on.isAlive() || Body.of(on).gone(cut.limb)) {
            by.stopUsingItem();
            return;
        }
        Vec3 at = Aim.joint(on, cut.limb);
        on.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 5, false, false));
        if (cut.ticks % STROKE == 0) {
            level.playSound(null, at.x, at.y, at.z, ModSounds.BONE_DOOR_SAW.get(), SoundSource.PLAYERS, 1.1f, 0.9f + by.getRandom().nextFloat() * 0.2f);
            Blood.hit(on, at, by.getLookAngle().scale(-1), 7, Blood.Style.CUT);
            PacketDistributor.sendToPlayer(on, new GorePayload(0.22f));
            Noise.emit(by.serverLevel(), at, 20, on);
        }
        if (cut.ticks % 34 == 30) Tools.groan(on, 1.8f);
        cut.ticks++;
        cut.done += BoneSawItem.hard(by) / (cut.limb.leg() ? LEG : ARM);
        if (cut.done < 1) return;
        by.stopUsingItem();
        CUTS.remove(by);
        off(by, on, cut.limb);
    }

    /** Through. */
    public static void off(ServerPlayer by, ServerPlayer on, Limb limb) {
        Vec3 at = Aim.joint(on, limb);
        Arms.Owner what = Body.take(on, limb);
        Tools.give(by, what.item());
        on.level().playSound(null, at.x, at.y, at.z, ModSounds.GORE_CRUNCH.get(), SoundSource.PLAYERS, 1.5f, 0.9f);
        on.level().playSound(null, at.x, at.y, at.z, ModSounds.GORE_TEAR.get(), SoundSource.PLAYERS, 1.1f, 1);
        Blood.hit(on, at, new Vec3(0, 0.5, 0), 26, Blood.Style.BURST);
        Blood.burst(on.serverLevel(), at, by.getLookAngle().scale(-0.4).add(0, 0.15, 0), 16, Blood.Kind.RED);
        PacketDistributor.sendToPlayer(on, new GorePayload(0.6f));
        Tools.scream(on, 2.6f);
        Tools.harm(on, 6);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(old, now);
    }
}
