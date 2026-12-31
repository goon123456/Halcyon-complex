package com.halcyon.deco;

import com.halcyon.facility.Lockdown;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One block of a steel shutter that comes down from the ceiling, a quarter of a block at a time. facility/Lockdown.java moves it, and one that it knows nothing of goes away by itself. */
public class Shutter extends Block {
    public enum Head implements StringRepresentable {
        NONE, BOX, LAMP;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Which way it runs across the hallway. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** How many quarters of this block it covers, from the top. */
    public static final IntegerProperty DROP = IntegerProperty.create("drop", 0, 4);
    /** Whether it ends here. */
    public static final BooleanProperty EDGE = BooleanProperty.create("edge");
    public static final EnumProperty<Head> HEAD = EnumProperty.create("head", Head.class);
    private static final int CHECK = 60;

    public Shutter(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X).setValue(DROP, 4).setValue(EDGE, false).setValue(HEAD, Head.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, DROP, EDGE, HEAD);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        double low = Math.min(1 - state.getValue(DROP) / 4.0, state.getValue(HEAD) == Head.NONE ? 1 : 0.8125);
        if (low >= 1) return Shapes.empty();
        return state.getValue(AXIS) == Direction.Axis.X ? Shapes.box(0, low, 0.4, 1, 1, 0.6) : Shapes.box(0.4, low, 0, 0.6, 1, 1);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(DROP) == 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer p) Lockdown.crank(p, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) level.scheduleTick(pos, this, CHECK);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (Lockdown.holds(level, pos)) level.scheduleTick(pos, this, CHECK);
        else Lockdown.clear(level, pos); // the game was closed in the middle of it
    }
}
