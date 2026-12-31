package com.halcyon.deco;

import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A horn with a lamp on it. It is silent until somebody sounds it: facility/Klaxons.java does, one after the other along the way out. */
public class Klaxon extends Fixture {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final int FLASH = 13;

    public Klaxon(Properties properties, VoxelShape onFloor) {
        super(properties, onFloor, false);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    /** One blast, or for no volume only the lamp. It is heard as far as 16 blocks for each 1 of volume. */
    public static void blow(ServerLevel level, BlockPos pos, BlockState state, float volume, float pitch) {
        level.setBlock(pos, state.setValue(LIT, true), UPDATE_CLIENTS);
        level.scheduleTick(pos, state.getBlock(), FLASH);
        if (volume > 0) level.playSound(null, pos, ModSounds.KLAXON.get(), SoundSource.BLOCKS, volume, pitch);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, false), UPDATE_CLIENTS);
    }
}
