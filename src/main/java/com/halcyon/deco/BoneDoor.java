package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModItems;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A doorway of the Annex, 3 wide and 3 high, that flesh and bone have grown shut. It faces the hallway, where its bones are. See {@link BoneDoorEntity}. */
public class BoneDoor extends Big implements EntityBlock {
    private static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 8);
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    private static final Vec3i[] CELLS = new Vec3i[9];
    static { for (int i = 0; i < 9; i++) CELLS[i] = new Vec3i(i % 3, i / 3, 0); }
    private static final Map<Direction, VoxelShape> SHAPE = Shapes3.all(Shapes3.box(0, 0, .14, 1, 1, .80));

    public BoneDoor(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override protected IntegerProperty cell() { return CELL; }
    @Override protected Vec3i[] cells() { return CELLS; }

    /** The state of one of its blocks, counted from the bottom row, and from the left of somebody who looks out of it. */
    public static BlockState part(Direction facing, int across, int up) {
        return ModBlocks.BONE_DOOR.get().defaultBlockState().setValue(FACING, facing).setValue(CELL, up * 3 + across);
    }

    /** Puts a whole one into a doorway. */
    public static void grow(Level level, BlockPos middle, Direction facing) {
        BlockPos from = step(middle, facing, -1, 0, 0);
        for (int i = 0; i < 9; i++) level.setBlock(step(from, facing, i % 3, i / 3, 0), part(facing, i % 3, i / 3), 2);
    }

    @Nullable
    public BoneDoorEntity entity(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(this) && level.getBlockEntity(origin(state, pos)) instanceof BoneDoorEntity door ? door : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : SHAPE.get(state.getValue(FACING));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE; // client/BoneDoorRenderer
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.is(ModItems.BONE_SAW.get()) ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** Somebody lays a hand on it. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && entity(level, pos) instanceof BoneDoorEntity door) door.touched();
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(CELL) == 0 ? new BoneDoorEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return state.getValue(CELL) == 0 && type == ModBlocks.GROWN.get() ? (l, p, s, e) -> ((BoneDoorEntity) e).tick() : null;
    }
}
