package com.halcyon.deco;

import com.halcyon.dive.AirTankItem;
import com.halcyon.dive.Diving;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A diver's locker, at the way into flooded parts. Whoever opens it gets what they are missing of suit, tank and knife, so there is
 * a set for everybody and for everybody who comes back without theirs. It is not a container, so nothing can lie in wait in it.
 */
public class DiveLocker extends Pair {
    public DiveLocker(Properties properties, VoxelShape bottom, VoxelShape top) {
        super(properties, true, bottom, top);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!Diving.suited(player) && !Diving.has(player, ModItems.DIVING_SUIT.get())) {
            ItemStack suit = new ItemStack(ModItems.DIVING_SUIT.get());
            if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) player.setItemSlot(EquipmentSlot.CHEST, suit);
            else player.getInventory().placeItemBackInInventory(suit);
        }
        if (!Diving.has(player, ModItems.AIR_TANK.get())) {
            player.getInventory().placeItemBackInInventory(AirTankItem.full());
        } else Diving.fill(player);
        if (!Diving.has(player, ModItems.DIVE_KNIFE.get())) {
            player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.DIVE_KNIFE.get()));
        }
        level.playSound(null, pos, ModSounds.DIVE_LOCKER.get(), SoundSource.BLOCKS, 0.9f, 0.95f + level.random.nextFloat() * 0.1f);
        return InteractionResult.CONSUME;
    }
}
