package com.halcyon.deco;

import com.halcyon.infection.Drip;
import com.halcyon.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The stand with a bag of morphine on it, see infection/Drip.java. The ones in the Annex are full, and one that somebody puts up is not. */
public class DripStand extends Pair {
    /** How much is left in the bag. */
    public static final IntegerProperty BAG = IntegerProperty.create("bag", 0, 3);

    public DripStand(Properties properties, VoxelShape first, VoxelShape second) {
        super(properties, true, first, second);
        registerDefaultState(defaultBlockState().setValue(BAG, 3));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BAG);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(BAG, context.getPlayer() != null && context.getPlayer().isCreative() ? 3 : 0);
    }

    /** at: the lower block. */
    public void fill(Level level, BlockPos at, int left) {
        for (BlockPos p : new BlockPos[] {at, at.above()}) if (level.getBlockState(p).is(this)) level.setBlock(p, level.getBlockState(p).setValue(BAG, left), Block.UPDATE_CLIENTS);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.DRIP_BAG.get()) || state.getValue(BAG) == 3) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            fill(level, origin(state, pos), 3);
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1, 0.8f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isPassenger()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer who) Drip.use(who, origin(state, pos), state.getValue(BAG));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
