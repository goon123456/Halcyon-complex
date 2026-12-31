package com.halcyon.deco;

import com.halcyon.entity.LongMan;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The coolant main, as wide as a person: lengths of glass, the castings that turn it a corner, and the gates across it. Whoever lives in it is entity/LongMan.java. */
public final class Mains {
    private Mains() {}

    /** Something the main can go through. */
    public interface Part {
        boolean opens(BlockState state, Direction side);
    }

    public enum Glass implements StringRepresentable {
        WHOLE, COLD, BROKEN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static class Length extends Block implements Part {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
        public static final EnumProperty<Glass> GLASS = EnumProperty.create("glass", Glass.class);
        private static final VoxelShape WHOLE = Shapes.box(.04, .04, .04, .96, .96, .96), X = Shapes.box(0, .02, .15, 1, .16, .85), Y = Shapes.empty(), Z = Shapes.box(.15, .02, 0, .85, .16, 1);

        public Length(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(GLASS, Glass.WHOLE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AXIS, GLASS);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis());
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation turn) {
            Direction.Axis axis = state.getValue(AXIS);
            boolean quarter = turn == Rotation.CLOCKWISE_90 || turn == Rotation.COUNTERCLOCKWISE_90;
            return !quarter || axis == Direction.Axis.Y ? state : state.setValue(AXIS, axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        }

        @Override
        public boolean opens(BlockState state, Direction side) {
            return state.getValue(AXIS) == side.getAxis();
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            if (state.getValue(GLASS) != Glass.BROKEN) return WHOLE;
            return switch (state.getValue(AXIS)) { case X -> X; case Y -> Y; case Z -> Z; };
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return 1;
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }

        @Override
        protected boolean isPathfindable(BlockState state, PathComputationType type) {
            return false;
        }

        /** Whoever has no gun can still hit it. */
        @Override
        protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
            if (level instanceof ServerLevel server && state.getValue(GLASS) == Glass.COLD) LongMan.crack(server, pos, player, 14);
        }
    }

    public static class Joint extends Block implements Part {
        public Joint(Properties properties) {
            super(properties);
        }

        @Override
        public boolean opens(BlockState state, Direction side) {
            return true;
        }
    }

    /** Its wheel is where it faces, and it is worked by hand. The main goes through it from its left to its right. */
    public static class Sluice extends Block implements Part {
        public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
        public static final BooleanProperty SHUT = BooleanProperty.create("shut");

        public Sluice(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SHUT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, SHUT);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation turn) {
            return state.setValue(FACING, turn.rotate(state.getValue(FACING)));
        }

        @Override
        public boolean opens(BlockState state, Direction side) {
            return state.getValue(FACING).getClockWise().getAxis() == side.getAxis();
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) LongMan.turn(server, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        /** Opens or shuts it, and says so. */
        public static void set(ServerLevel level, BlockPos pos, boolean shut) {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof Sluice) || state.getValue(SHUT) == shut) return;
            level.setBlock(pos, state.setValue(SHUT, shut), Block.UPDATE_ALL);
            level.playSound(null, pos, ModSounds.LONGMAN_VALVE.get(), SoundSource.BLOCKS, 1.6f, shut ? 0.95f : 1.12f);
        }
    }

    /** On the wall by a stretch of it: lets the coolant in. */
    public static class Wheel extends Control {
        public Wheel(Properties properties, VoxelShape north) {
            super(properties, north);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server && !state.getValue(ON)) {
                level.setBlock(pos, state.setValue(ON, true), Block.UPDATE_ALL);
                level.scheduleTick(pos, this, 50);
                level.playSound(null, pos, ModSounds.LONGMAN_VALVE.get(), SoundSource.BLOCKS, 1.3f, 1.3f);
                LongMan.flood(server, pos, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (state.getValue(ON)) level.setBlock(pos, state.setValue(ON, false), Block.UPDATE_ALL);
        }
    }

    // ------------------------------------------------------------------ the way through it

    /** Where something is that lies along a line, and how it is turned there. */
    public interface Line {
        /** @param into its middle, the way it looks, and its back; nothing is left over from before */
        void at(double s, double[] into);

        default Vec3 at(double s) {
            double[] p = new double[9];
            at(s, p);
            return new Vec3(p[0], p[1], p[2]);
        }
    }

    /** All of the main that hangs together, from one block of it on: a block of it is one long. A ring if it comes back to where it began. */
    public static final class Run implements Line {
        private static final int FINE = 8;
        public final List<BlockPos> cells;
        public final boolean ring;
        /** Which of the cells are gates. */
        public final int[] gates;
        private final double[] fine;

        private Run(Level level, List<BlockPos> cells, List<Direction> in, List<Direction> out, boolean ring) {
            this.cells = cells;
            this.ring = ring;
            gates = java.util.stream.IntStream.range(0, cells.size()).filter(i -> level.getBlockState(cells.get(i)).getBlock() instanceof Sluice).toArray();
            int n = cells.size() * FINE;
            fine = new double[(n + 1) * 9];
            for (int i = 0; i <= n; i++) {
                int c = Math.min(i / FINE, cells.size() - 1);
                double u = i / (double) FINE - c;
                Vec3 mid = Vec3.atCenterOf(cells.get(c)), a = Vec3.atLowerCornerOf(in.get(c).getNormal()), b = Vec3.atLowerCornerOf(out.get(c).getNormal());
                Vec3 p = mid.subtract(a.scale(0.5 * (1 - u) * (1 - u))).add(b.scale(0.5 * u * u)), t = a.scale(1 - u).add(b.scale(u)).normalize();
                put(i, p, t, i == 0 ? Math.abs(t.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0) : get(i - 1, 6));
            }
            if (!ring) return;
            // carried all the way round it does not come back the way it left, so every bit of it takes its share of that
            Vec3 t = get(0, 3), from = get(n, 6), to = get(0, 6);
            double off = Math.atan2(t.dot(from.cross(to)), from.dot(to));
            for (int i = 0; i <= n; i++) put(i, get(i, 0), get(i, 3), turned(get(i, 6), get(i, 3), off * i / n));
        }

        private static Vec3 turned(Vec3 v, Vec3 axis, double a) {
            return v.scale(Math.cos(a)).add(axis.cross(v).scale(Math.sin(a)));
        }

        private Vec3 get(int i, int k) {
            return new Vec3(fine[i * 9 + k], fine[i * 9 + k + 1], fine[i * 9 + k + 2]);
        }

        private void put(int i, Vec3 p, Vec3 t, Vec3 up) {
            up = up.subtract(t.scale(up.dot(t))).normalize();
            double[] all = {p.x, p.y, p.z, t.x, t.y, t.z, up.x, up.y, up.z};
            System.arraycopy(all, 0, fine, i * 9, 9);
        }

        public int length() {
            return cells.size();
        }

        /** The cell something is in that far along. */
        public int cell(double s) {
            int i = Mth.floor(s);
            return ring ? Math.floorMod(i, cells.size()) : Mth.clamp(i, 0, cells.size() - 1);
        }

        @Override
        public void at(double s, double[] into) {
            double x = (ring ? Mth.positiveModulo(s, cells.size()) : Mth.clamp(s, 0, cells.size() - 1e-6)) * FINE;
            int i = Math.min((int) x, cells.size() * FINE - 1);
            double u = x - i;
            for (int k = 0; k < 9; k++) into[k] = fine[i * 9 + k] * (1 - u) + fine[(i + 1) * 9 + k] * u;
        }

        /** Which stretch a cell is in: they are counted from the first gate on, and the gate that starts one belongs to it. */
        public int stretch(int cell) {
            for (int i = gates.length - 1; i >= 0; i--) if (cell >= gates[i]) return i;
            return gates.length - 1;
        }

        public int gateAfter(int stretch) {
            return gates[(stretch + 1) % gates.length];
        }

        /** The cells between the two gates of a stretch. */
        public List<BlockPos> within(int stretch) {
            List<BlockPos> all = new ArrayList<>();
            for (int i = (gates[stretch] + 1) % cells.size(); i != gateAfter(stretch); i = (i + 1) % cells.size()) all.add(cells.get(i));
            return all;
        }
    }

    /** Null if there is none here, or some of it is not there yet. */
    @javax.annotation.Nullable
    public static Run trace(Level level, BlockPos start) {
        BlockState first = level.getBlockState(start);
        if (!(first.getBlock() instanceof Part part) || first.getBlock() instanceof Joint) return null;
        Direction dir = null;
        for (Direction d : Direction.values()) if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE && part.opens(first, d)) dir = d;
        if (dir == null) return null;
        List<BlockPos> cells = new ArrayList<>();
        List<Direction> in = new ArrayList<>(), out = new ArrayList<>();
        BlockPos at = start.immutable();
        boolean ring = false;
        while (cells.size() < 400) {
            if (!level.isLoaded(at)) return null;
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof Part p) || !p.opens(state, dir)) break;
            Direction next = dir;
            if (p instanceof Joint) {
                next = null;
                for (Direction d : Direction.values()) if (d != dir.getOpposite() && level.getBlockState(at.relative(d)) instanceof BlockState o && o.getBlock() instanceof Part q && !(q instanceof Joint) && q.opens(o, d)) next = d;
                if (next == null) next = dir;
            }
            cells.add(at);
            in.add(dir);
            out.add(next);
            dir = next;
            at = at.relative(dir);
            if (at.equals(start)) {
                ring = true;
                break;
            }
        }
        return cells.size() < 3 ? null : new Run(level, cells, in, out, ring);
    }
}
