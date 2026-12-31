package com.halcyon.deco;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** Something bigger than a block. It fills several, which are placed together and go together. Cell 0 is the one that thinks. */
public abstract class Big extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.SimpleWaterloggedBlock {
    protected Big(Properties properties) {
        super(properties.pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(cell(), 0).setValue(Wet.IN, false));
    }

    /** Which of its blocks this is. Called while the block is still being made, so it has to be a constant. */
    protected abstract IntegerProperty cell();

    /** How far each cell is from cell 0 when it faces north: east, up, south. */
    protected abstract Vec3i[] cells();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, cell(), Wet.IN);
    }

    public static BlockPos step(BlockPos from, Direction facing, int east, int up, int south) {
        return from.relative(facing.getClockWise(), east).above(up).relative(facing.getOpposite(), south);
    }

    public BlockPos origin(BlockState state, BlockPos pos) {
        Vec3i c = cells()[state.getValue(cell())];
        return step(pos, state.getValue(FACING), -c.getX(), -c.getY(), -c.getZ());
    }

    /** The cell that goes where the player clicked, if there is room: the middle one first. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        Level level = context.getLevel();
        int width = 1;
        for (Vec3i c : cells()) width = Math.max(width, c.getX() + 1);
        next:
        for (int i = 0; i < width; i++) {
            BlockState here = state.setValue(cell(), (i + (width - 1) / 2) % width);
            BlockPos origin = origin(here, context.getClickedPos());
            for (Vec3i c : cells()) {
                BlockPos at = step(origin, here.getValue(FACING), c.getX(), c.getY(), c.getZ());
                if (level.isOutsideBuildHeight(at) || !level.getWorldBorder().isWithinBounds(at) || !level.getBlockState(at).canBeReplaced()) continue next;
            }
            return here;
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        BlockPos origin = origin(state, pos);
        Vec3i[] cells = cells();
        for (int i = 0; i < cells.length; i++) {
            if (i != state.getValue(cell())) level.setBlock(step(origin, state.getValue(FACING), cells[i].getX(), cells[i].getY(), cells[i].getZ()), state.setValue(cell(), i), 3);
        }
    }

    /** Whichever block goes, the rest go with it. Only the one that was broken drops anything. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            BlockPos origin = origin(state, pos);
            Vec3i[] cells = cells();
            for (int i = 0; i < cells.length; i++) {
                BlockPos at = step(origin, state.getValue(FACING), cells[i].getX(), cells[i].getY(), cells[i].getZ());
                BlockState other = level.getBlockState(at);
                if (!at.equals(pos) && other.is(this) && other.getValue(cell()) == i && other.getValue(FACING) == state.getValue(FACING)) level.setBlock(at, Wet.left(other), 1 | 2 | 32);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return Wet.fluid(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        Wet.stir(state, level, pos);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }
}
