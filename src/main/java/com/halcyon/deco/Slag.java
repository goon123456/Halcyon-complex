package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Metal that has been spilled on a floor. It burns whoever stands on it, goes dark after some seconds, and crumbles a while after that. */
public class Slag extends Block {
    public static final BooleanProperty HOT = BooleanProperty.create("hot");
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public Slag(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HOT, true));
    }

    /** Whether this one's feet are in it while it is hot. */
    public static boolean under(Entity e) {
        BlockState at = e.level().getBlockState(BlockPos.containing(e.getX(), e.getY() + 0.05, e.getZ()));
        return e instanceof Player && at.getBlock() instanceof Slag && at.getValue(HOT);
    }

    /** Spills some on one place of a floor, or a step above or below it. Only ever takes the place of air, or of what has gone cold. */
    public static void spill(ServerLevel level, BlockPos at) {
        BlockState slag = ModBlocks.SLAG.get().defaultBlockState();
        for (int dy : new int[] {0, -1, 1}) {
            BlockPos pos = at.above(dy);
            BlockState was = level.getBlockState(pos);
            if (!was.isAir() && !was.is(slag.getBlock()) || !slag.canSurvive(level, pos)) continue;
            if (!was.equals(slag)) level.setBlockAndUpdate(pos, slag);
            return;
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, state.getValue(HOT) ? 110 + level.random.nextInt(70) : 300 + level.random.nextInt(200));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(HOT)) level.setBlockAndUpdate(pos, state.setValue(HOT, false));
        else level.removeBlock(pos, false);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HOT);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction from, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return from == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, from, other, level, pos, otherPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return MapCodec.unit(this);
    }
}
