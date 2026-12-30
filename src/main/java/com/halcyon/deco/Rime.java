package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Frost on a floor. People slide on it. What the Frost leaves melts again after half a minute; placed by hand it stays. */
public class Rime extends Block {
    public static final BooleanProperty PERMANENT = BooleanProperty.create("permanent");
    /** How much of their speed people keep on it. Ice is 0.98, and an ordinary floor 0.6. */
    public static final float SLIP = 0.945f;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public Rime(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PERMANENT, false));
    }

    /** Whether this one's feet are on it. */
    public static boolean under(Entity e) {
        return e instanceof Player && e.level().getBlockState(BlockPos.containing(e.getX(), e.getY() + 0.05, e.getZ())).getBlock() instanceof Rime;
    }

    /** Freezes one place on a floor, or a step above or below it. Only ever takes the place of air, and of the top of still water. */
    public static void freeze(ServerLevel level, BlockPos at, float chance) {
        BlockState rime = ModBlocks.RIME.get().defaultBlockState();
        for (int dy : new int[] {0, -1, 1}) {
            BlockPos pos = at.above(dy);
            BlockState was = level.getBlockState(pos);
            if (was.is(rime.getBlock())) return;
            if (was.is(Blocks.WATER) && was.getFluidState().isSourceOfType(Fluids.WATER) && level.getBlockState(pos.above()).isAir()) {
                level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
                level.scheduleTick(pos, Blocks.FROSTED_ICE, 60 + level.random.nextInt(60));
                return;
            }
            if (!was.isAir() || !rime.canSurvive(level, pos)) continue;
            if (level.random.nextFloat() < chance + 0.4f) level.setBlockAndUpdate(pos, rime);
            return;
        }
    }

    @Override
    protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!state.getValue(PERMANENT)) level.scheduleTick(pos, this, 400 + level.random.nextInt(240));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(PERMANENT)) level.removeBlock(pos, false);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(PERMANENT, true);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PERMANENT);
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
