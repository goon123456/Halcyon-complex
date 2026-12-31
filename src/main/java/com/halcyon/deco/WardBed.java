package com.halcyon.deco;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One of the beds of the long ward, as far as anybody can bump into it. What is seen there is part of the Ward, and goes when it gets up. */
public class WardBed extends Pair {
    public WardBed(Properties properties, VoxelShape head, VoxelShape foot) {
        super(properties, false, head, foot);
    }

    public static boolean head(BlockState state) {
        return state.getValue(CELL) == 0;
    }

    public static void away(Level level, BlockPos head) {
        level.removeBlock(head, false);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
