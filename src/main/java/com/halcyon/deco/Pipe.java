package com.halcyon.deco;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Joins on to the pipes beside it. With one neighbour or none it carries straight on, so that a line of pipe has no stumps. */
public class Pipe extends PipeBlock implements net.minecraft.world.level.block.SimpleWaterloggedBlock {
    public enum Kind { SOUND, DRIPPING, BURST }

    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    protected final Kind kind;

    public Pipe(Properties properties, Kind kind) {
        super(0.21f, properties);
        this.kind = kind;
        BlockState state = defaultBlockState().setValue(AXIS, Direction.Axis.X).setValue(Wet.IN, false);
        for (BooleanProperty side : PROPERTY_BY_DIRECTION.values()) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, AXIS, Wet.IN);
    }

    protected boolean joins(BlockState other, Direction side) {
        return other.getBlock() instanceof Pipe && !(other.getBlock() instanceof Duct);
    }

    public BlockState joined(BlockState state, BlockGetter level, BlockPos pos) {
        int count = 0;
        Direction last = null;
        for (Map.Entry<Direction, BooleanProperty> side : PROPERTY_BY_DIRECTION.entrySet()) {
            boolean on = joins(level.getBlockState(pos.relative(side.getKey())), side.getKey());
            state = state.setValue(side.getValue(), on);
            if (on) { count++; last = side.getKey(); }
        }
        if (count == 1) state = state.setValue(PROPERTY_BY_DIRECTION.get(last.getOpposite()), true);
        if (count == 0) {
            for (Direction d : Direction.values()) if (d.getAxis() == state.getValue(AXIS)) state = state.setValue(PROPERTY_BY_DIRECTION.get(d), true);
        }
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return joined(defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis()), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        Wet.stir(state, level, pos);
        return joined(state, level, pos);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.5, y = pos.getY(), z = pos.getZ() + 0.5;
        if (kind == Kind.DRIPPING && !state.getValue(DOWN) && random.nextInt(9) == 0) {
            level.addParticle(ParticleTypes.DRIPPING_WATER, x + (random.nextDouble() - 0.5) * 0.7, y + 0.27, z + (random.nextDouble() - 0.5) * 0.1, 0, 0, 0);
            if (random.nextInt(4) == 0) level.playLocalSound(pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.5f, 0.8f + random.nextFloat() * 0.3f, false);
        }
        if (kind == Kind.BURST) {
            for (int i = 0; i < 5; i++) level.addParticle(ParticleTypes.CLOUD, x + (random.nextDouble() - 0.5) * 0.12, y + 0.8, z + (random.nextDouble() - 0.5) * 0.12, (random.nextDouble() - 0.5) * 0.06, 0.16 + random.nextDouble() * 0.16, (random.nextDouble() - 0.5) * 0.06);
            if (random.nextInt(8) == 0) level.playLocalSound(pos, com.halcyon.registry.ModSounds.STEAM.get(), SoundSource.BLOCKS, 0.5f, 0.9f + random.nextFloat() * 0.2f, false);
        }
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return Wet.fluid(state);
    }
}
