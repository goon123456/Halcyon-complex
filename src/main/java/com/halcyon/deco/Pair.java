package com.halcyon.deco;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Two blocks: one over the other, or one behind the other. */
public class Pair extends Big {
    public static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 1);
    private static final Vec3i[] TALL = {Vec3i.ZERO, new Vec3i(0, 1, 0)}, LONG = {Vec3i.ZERO, new Vec3i(0, 0, 1)};
    private final boolean tall;
    private final Map<Direction, VoxelShape> first, second;

    public Pair(Properties properties, boolean tall, VoxelShape first, VoxelShape second) {
        super(properties);
        this.tall = tall;
        this.first = Shapes3.all(first);
        this.second = Shapes3.all(second);
    }

    @Override
    protected IntegerProperty cell() {
        return CELL;
    }

    @Override
    protected Vec3i[] cells() {
        return tall ? TALL : LONG;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(CELL) == 0 ? first : second).get(state.getValue(FACING));
    }
}
