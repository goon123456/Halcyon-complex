package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A door that slides into the walls beside it. A terminal opens it, or a redstone signal, never a hand.
 * OPEN says whether there is room to walk through. Where the leaves are is kept by {@link SlidingDoorEntity}.
 */
public class SlidingDoor extends Big implements EntityBlock {
    /** width, height, ticks from shut to open, half the depth of a leaf, how much of the frame shows, and how far the leaves sit from the middle */
    public enum Kind {
        LAB(2, 2, 14, 0.07, 0.07, 0.2, 0, ModSounds.LAB_DOOR, ModSounds.LAB_DOOR, null),
        BLAST(3, 3, 74, 0.3, 0.16, 0.46, 0, ModSounds.BLAST_DOOR, ModSounds.BLAST_DOOR, ModSounds.BLAST_DOOR_STOP),
        CELL(1, 2, 22, 0.035, 0, 0.13, -0.115, ModSounds.CELL_DOOR, ModSounds.CELL_DOOR, ModSounds.CELL_DOOR_STOP);

        public final int width, height, time;
        final double leaf, frame, depth, off;
        final Supplier<SoundEvent> opening, closing;
        @Nullable final Supplier<SoundEvent> stop;
        private final IntegerProperty cell;
        final Vec3i[] cells;

        Kind(int width, int height, int time, double leaf, double frame, double depth, double off, Supplier<SoundEvent> opening, Supplier<SoundEvent> closing, @Nullable Supplier<SoundEvent> stop) {
            this.width = width; this.height = height; this.time = time; this.leaf = leaf; this.frame = frame; this.depth = depth; this.off = off;
            this.opening = opening; this.closing = closing; this.stop = stop;
            cell = IntegerProperty.create("cell", 0, width * height - 1);
            cells = new Vec3i[width * height];
            for (int i = 0; i < cells.length; i++) cells[i] = new Vec3i(i % width, i / width, 0);
        }

        public IntegerProperty cell() {
            return cell;
        }
    }

    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final ThreadLocal<Kind> MAKING = new ThreadLocal<>(); // the states are made before the constructor can keep the kind
    public final Kind kind;
    private final Map<Direction, VoxelShape[]> shut = new EnumMap<>(Direction.class), open = new EnumMap<>(Direction.class);

    public static SlidingDoor of(Properties properties, Kind kind) {
        MAKING.set(kind);
        try {
            return new SlidingDoor(properties, kind);
        } finally {
            MAKING.remove();
        }
    }

    private SlidingDoor(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape[] a = new VoxelShape[kind.cells.length], b = new VoxelShape[a.length];
            for (int i = 0; i < a.length; i++) {
                VoxelShape frame = Shapes.empty();
                double z0 = 0.5 - kind.depth, z1 = 0.5 + kind.depth;
                if (kind.frame > 0 && i % kind.width == 0) frame = Shapes.or(frame, Shapes.box(0, 0, z0, kind.frame, 1, z1));
                if (kind.frame > 0 && i % kind.width == kind.width - 1) frame = Shapes.or(frame, Shapes.box(1 - kind.frame, 0, z0, 1, 1, z1));
                if (i / kind.width == kind.height - 1) frame = Shapes.or(frame, Shapes.box(0, kind == Kind.BLAST ? 0.8 : 0.9, z0, 1, 1, z1));
                b[i] = Shapes3.turn(frame, d);
                a[i] = Shapes3.turn(Shapes.or(frame, Shapes.box(0, 0, 0.5 + kind.off - kind.leaf, 1, 1, 0.5 + kind.off + kind.leaf)), d);
            }
            shut.put(d, a);
            open.put(d, b);
        }
    }

    @Override
    protected IntegerProperty cell() {
        return kind == null ? MAKING.get().cell : kind.cell;
    }

    @Override
    protected Vec3i[] cells() {
        return kind.cells;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(OPEN) ? open : shut).get(state.getValue(FACING))[state.getValue(cell())];
    }

    /** An open lift door still stops the mod's own creatures. The lift is the one place they cannot follow. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind == Kind.BLAST && state.getValue(OPEN) && context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext c && c.getEntity() instanceof net.minecraft.world.entity.Mob mob
                && net.minecraft.world.entity.EntityType.getKey(mob.getType()).getNamespace().equals(com.halcyon.Halcyon.MODID) && !(mob instanceof com.halcyon.entity.Outgrowth && !com.halcyon.lift.Lift.below(mob.level()))) { // that one came up in it
            SlidingDoorEntity door = entity(level, state, pos);
            if (door != null && door.lift()) return shut.get(state.getValue(FACING))[state.getValue(cell())];
        }
        return super.getCollisionShape(state, level, pos, context);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN);
    }

    @Nullable
    public SlidingDoorEntity entity(BlockGetter level, BlockState state, BlockPos pos) {
        return level.getBlockEntity(origin(state, pos)) instanceof SlidingDoorEntity door ? door : null;
    }

    /** Lets people through, or stops them. */
    void setOpen(Level level, BlockPos origin, BlockState state, boolean value) {
        for (Vec3i c : kind.cells) {
            BlockPos at = step(origin, state.getValue(FACING), c.getX(), c.getY(), c.getZ());
            BlockState there = level.getBlockState(at);
            if (there.is(this)) level.setBlock(at, there.setValue(OPEN, value), 2);
        }
    }

    boolean blocked(Level level, BlockPos origin, BlockState state) {
        for (int i = 0; i < kind.cells.length; i++) {
            Vec3i c = kind.cells[i];
            BlockPos at = step(origin, state.getValue(FACING), c.getX(), c.getY(), c.getZ());
            VoxelShape leaf = shut.get(state.getValue(FACING))[i];
            VoxelShape added = Shapes.join(leaf, open.get(state.getValue(FACING))[i], BooleanOp.ONLY_FIRST);
            if (!added.isEmpty() && !level.getEntities((net.minecraft.world.entity.Entity) null, added.bounds().move(at), e -> e instanceof net.minecraft.world.entity.LivingEntity && !e.isSpectator()).isEmpty()) return true;
        }
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.playSound(null, pos, ModSounds.TERMINAL_NO.get(), SoundSource.BLOCKS, 0.4f, 0.8f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level.isClientSide || block == this) return;
        SlidingDoorEntity door = entity(level, state, pos);
        if (door == null) return;
        BlockPos origin = origin(state, pos);
        boolean powered = false;
        for (Vec3i c : kind.cells) powered |= level.hasNeighborSignal(step(origin, state.getValue(FACING), c.getX(), c.getY(), c.getZ()));
        door.power(powered);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(cell()) == 0 ? new SlidingDoorEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlocks.SLIDING_DOOR.get() ? (l, p, s, e) -> ((SlidingDoorEntity) e).tick() : null;
    }

}
