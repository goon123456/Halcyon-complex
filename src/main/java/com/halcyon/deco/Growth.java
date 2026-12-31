package com.halcyon.deco;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;

/** Blood, scratches, flesh or Lacquer lying on the faces around it. It never spreads by itself. */
public class Growth extends MultifaceBlock implements net.minecraft.world.level.block.SimpleWaterloggedBlock {
    private final MultifaceSpreader spreader = new MultifaceSpreader(this);

    public Growth(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(Wet.IN, false));
    }

    @Override
    public MultifaceSpreader getSpreader() {
        return spreader;
    }

    @Override
    protected MapCodec<? extends MultifaceBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Wet.IN);
    }

    @Override
    protected net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.world.level.block.state.BlockState state) {
        return Wet.fluid(state);
    }

    @Override
    protected net.minecraft.world.level.block.state.BlockState updateShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, net.minecraft.world.level.block.state.BlockState neighbor, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, net.minecraft.core.BlockPos neighborPos) {
        Wet.stir(state, level, pos);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }
}
