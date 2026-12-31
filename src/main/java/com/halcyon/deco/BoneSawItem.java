package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A surgeon's saw. Held against a {@link BoneDoor} it goes back and forth for as long as use is held, and faster for whoever moves the mouse with it. */
public class BoneSawItem extends Item {
    public BoneSawItem(Properties properties) {
        super(properties);
    }

    /** Whether they are in the middle of it. */
    public static boolean saws(LivingEntity who) {
        return who.isUsingItem() && who.getUseItem().getItem() instanceof BoneSawItem;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var state = context.getLevel().getBlockState(context.getClickedPos());
        if (context.getPlayer() == null || !state.is(ModBlocks.BONE_DOOR.get()) || state.getValue(BoneDoor.OPEN)) return InteractionResult.PASS;
        context.getPlayer().startUsingItem(context.getHand());
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return 72000;
    }

    /** 1, and up to 1.7 with the whole arm. */
    public static float hard(LivingEntity who) {
        return 1 + .7f * Math.min(1, (Math.abs(Mth.wrapDegrees(who.getYRot() - who.yRotO)) + Math.abs(who.getXRot() - who.xRotO)) / 5);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!(who instanceof Player player)) return;
        HitResult hit = player.pick(player.blockInteractionRange(), 1, false);
        BoneDoorEntity door = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? ModBlocks.BONE_DOOR.get().entity(level, block.getBlockPos()) : null;
        boolean struck = player.hurtTime > 0 && player.hurtTime == player.hurtDuration;
        if (door == null || door.open() || struck) {
            if (!level.isClientSide) player.stopUsingItem();
            return;
        }
        if (player instanceof ServerPlayer server) door.saw(server, hit.getLocation(), hard(player));
    }
}
