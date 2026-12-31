package com.halcyon.deco;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** Furniture that can stand under water, for the flooded floor. Nothing is washed away, and no bubble of air stays around it. */
public final class Wet {
    public static final BooleanProperty IN = BlockStateProperties.WATERLOGGED;

    static FluidState fluid(BlockState state) {
        return state.getValue(IN) ? Fluids.WATER.getSource(false) : Fluids.EMPTY.defaultFluidState();
    }

    /** The water in it has to be told when something next to it changes, like any other water. */
    static void stir(BlockState state, LevelAccessor level, BlockPos pos) {
        if (state.getValue(IN)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
    }

    /** What is left when it goes. */
    public static BlockState left(BlockState state) {
        return state.hasProperty(IN) && state.getValue(IN) ? net.minecraft.world.level.block.Blocks.WATER.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    private Wet() {}
}
