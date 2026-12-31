package com.halcyon.puzzle;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The part of a puzzle that keeps track of the others. */
public class PuzzleHeart extends PuzzlePart implements EntityBlock {
    private final Supplier<? extends BlockEntityType<? extends PuzzleEntity>> type;

    public PuzzleHeart(Properties properties, VoxelShape north, Role role, Supplier<? extends BlockEntityType<? extends PuzzleEntity>> type) {
        super(properties, north, role);
        this.type = type;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> t) {
        return !level.isClientSide && t == type.get() ? (l, p, s, e) -> ((PuzzleEntity) e).serverTick((ServerLevel) l) : null;
    }
}
