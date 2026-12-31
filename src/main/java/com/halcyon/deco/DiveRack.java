package com.halcyon.deco;

import com.halcyon.dive.BangStickItem;
import com.halcyon.dive.Diving;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The rack by the divers' lockers, with what still works under water. Each use hands over one thing the taker does not have yet: the
 * pole spear, the pipe wrench, the bang stick, and then two rounds for it when they have none left.
 */
public class DiveRack extends Pair {
    public DiveRack(Properties properties, VoxelShape bottom, VoxelShape top) {
        super(properties, true, bottom, top);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ItemStack give = ItemStack.EMPTY;
        for (Item item : new Item[] {ModItems.POLE_SPEAR.get(), ModItems.PIPE_WRENCH.get()}) if (give.isEmpty() && !Diving.has(player, item)) give = new ItemStack(item);
        if (give.isEmpty() && !Diving.has(player, ModItems.BANG_STICK.get())) give = BangStickItem.loadedStack();
        if (give.isEmpty() && !Diving.has(player, ModItems.POWERHEAD_ROUND.get())) give = new ItemStack(ModItems.POWERHEAD_ROUND.get(), 2);
        if (give.isEmpty()) return InteractionResult.CONSUME;
        player.getInventory().placeItemBackInInventory(give);
        level.playSound(null, pos, ModSounds.DIVE_LOCKER.get(), SoundSource.BLOCKS, 0.7f, 1.2f + level.random.nextFloat() * 0.1f);
        return InteractionResult.CONSUME;
    }
}
