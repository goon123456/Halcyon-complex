package com.halcyon.donor;

import com.halcyon.deco.Prop;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A card with three drops of blood on it, on a wall. In the Annex it is what the machines on that floor drink. */
public class BloodCard extends Prop {
    public static final IntegerProperty TYPE = IntegerProperty.create("type", 0, 7);

    public BloodCard(Properties properties, VoxelShape north) {
        super(properties, north);
        registerDefaultState(defaultBlockState().setValue(TYPE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(TYPE);
    }

    /** What somebody puts up themselves has their own blood on it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return context.getPlayer() == null || context.getLevel().isClientSide ? state : state.setValue(TYPE, BloodType.of(context.getPlayer()));
    }
}
