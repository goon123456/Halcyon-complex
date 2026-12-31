package com.halcyon.deco;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Something screwed to a floor, a wall or a ceiling. Its outline is written for the floor, facing north. */
public class Fixture extends FaceAttachedHorizontalDirectionalBlock implements net.minecraft.world.level.block.SimpleWaterloggedBlock {
    private final Map<Direction, VoxelShape> floor, wall, ceiling;
    private final boolean sparks;

    public Fixture(Properties properties, VoxelShape onFloor, boolean sparks) {
        super(properties);
        this.sparks = sparks;
        AABB b = onFloor.bounds();
        floor = Shapes3.all(onFloor);
        ceiling = Shapes3.all(Shapes.box(b.minX, 1 - b.maxY, b.minZ, b.maxX, 1 - b.minY, b.maxZ)); // all of them are even front to back, near enough
        wall = Shapes3.all(Shapes.box(b.minX, 1 - b.maxZ, 1 - b.maxY, b.maxX, 1 - b.minZ, 1 - b.minY));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(Wet.IN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING, Wet.IN);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (switch (state.getValue(FACE)) {
            case FLOOR -> floor;
            case WALL -> wall;
            case CEILING -> ceiling;
        }).get(state.getValue(FACING));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!sparks || random.nextInt(14) != 0) return;
        Direction out = getConnectedDirection(state);
        for (int i = 0; i < 6; i++) level.addParticle(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5 + out.getStepX() * 0.1, pos.getY() + 0.5 + out.getStepY() * 0.1, pos.getZ() + 0.5 + out.getStepZ() * 0.1,
                (random.nextDouble() - 0.5) * 1.4, (random.nextDouble() - 0.7) * 1.2, (random.nextDouble() - 0.5) * 1.4);
        level.playLocalSound(pos, com.halcyon.registry.ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 0.5f, 0.8f + random.nextFloat() * 0.5f, false);
    }

    @Override
    protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() {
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
