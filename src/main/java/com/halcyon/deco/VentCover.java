package com.halcyon.deco;

import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A grille over the end or the side of a duct, which swings open by hand. The broken one hangs loose and stops nobody. */
public class VentCover extends Fixture {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private final boolean broken;

    public VentCover(Properties properties, boolean broken) {
        super(properties, Shapes.box(.06, 0, .06, .94, .07, .94), false);
        this.broken = broken;
        registerDefaultState(defaultBlockState().setValue(OPEN, broken));
    }

    /** The way it looks out, away from what it is fixed to. */
    public static Direction out(BlockState state) {
        return getConnectedDirection(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    /** An open side of a duct holds it as well as a wall does. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.relative(out(state).getOpposite())).getBlock() instanceof Duct || super.canSurvive(state, level, pos);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : super.getCollisionShape(state, level, pos, context);
    }

    /** One that is open is a thin edge at its hinge, so that the hole behind it can be clicked. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) && !broken ? SWUNG[state.getValue(FACE).ordinal()][state.getValue(FACING).get2DDataValue()] : super.getShape(state, level, pos, context);
    }

    private static final VoxelShape[][] SWUNG = new VoxelShape[3][4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int i = d.get2DDataValue();
            // the model stands on the side of its own west, and is turned as the block states turn it
            SWUNG[net.minecraft.world.level.block.state.properties.AttachFace.FLOOR.ordinal()][i] = Shapes3.turn(Shapes.box(0, 0, .06, .08, .9, .94), d);
            SWUNG[net.minecraft.world.level.block.state.properties.AttachFace.WALL.ordinal()][i] = Shapes3.turn(Shapes.box(.92, .06, .1, 1, .94, 1), d);
            SWUNG[net.minecraft.world.level.block.state.properties.AttachFace.CEILING.ordinal()][i] = Shapes3.turn(Shapes.box(.92, .1, .06, 1, 1, .94), d);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (broken) return Crawl.climbIn(level, pos.relative(out(state).getOpposite()), out(state), player) ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
        boolean open = !state.getValue(OPEN);
        level.setBlock(pos, state.setValue(OPEN, open), 10);
        level.playSound(player, pos, ModSounds.VENT_COVER.get(), SoundSource.BLOCKS, 0.7f, (open ? 1.05f : 0.9f) + level.random.nextFloat() * 0.08f);
        level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
