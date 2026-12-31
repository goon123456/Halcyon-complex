package com.halcyon.facility;

import com.halcyon.deco.AnnexSign;
import com.halcyon.deco.Big;
import com.halcyon.deco.Fixture;
import com.halcyon.deco.Pair;
import com.halcyon.deco.Pipe;
import com.halcyon.deco.Prop;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * One room or stretch of hallway, painted in memory and then put into the world, turned any way.
 * x runs east from 0 to w - 1, z south from 0 to d - 1 and y up from 0, all inside; the walls stand at -1 and w, the floor lies at -1.
 */
public final class Canvas {
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** What walls and floors are made of: clean and dirty, and the band that runs round the wall at hand height. */
    public record Look(Supplier<? extends Block> wall, Supplier<? extends Block> dirtyWall, @Nullable Supplier<? extends Block> band, Supplier<? extends Block> floor, Supplier<? extends Block> dirtyFloor, Supplier<? extends Block> ceiling, float dirt) {}

    /** A doorway, 3 wide and 3 high, by the side it is in and how far along that side its middle is. This is where pieces are joined. */
    public record Way(Direction side, int along) {}
    /** Somewhere that a floor's task may be, see Tasks. */
    record Mark(String kind, BlockPos at) {}
    final List<Mark> marks = new ArrayList<>();

    public final int w, h, d, deep;
    final RandomSource random;
    /** Where the roof starts, for looking in from above. */
    int roof;
    final List<Way> ways = new ArrayList<>();
    private final BlockState[] cells;

    Canvas(int w, int h, int d, int deep, RandomSource random) {
        this.w = w; this.h = h; this.d = d; this.deep = deep; this.random = random; roof = h;
        cells = new BlockState[(w + 2) * (h + 1 + deep) * (d + 2)];
    }

    // ---- the grid
    private int index(int x, int y, int z) {
        return x < -1 || x > w || z < -1 || z > d || y < -deep || y > h ? -1 : ((y + deep) * (d + 2) + z + 1) * (w + 2) + x + 1;
    }

    @Nullable
    /** What the things in it that keep something are told, by where they stand. */
    final java.util.Map<BlockPos, net.minecraft.nbt.CompoundTag> data = new java.util.HashMap<>();

    net.minecraft.nbt.CompoundTag data(int x, int y, int z) {
        return data.computeIfAbsent(new BlockPos(x, y, z), p -> new net.minecraft.nbt.CompoundTag());
    }

    BlockState at(int x, int y, int z) {
        int i = index(x, y, z);
        return i < 0 ? null : cells[i];
    }

    void put(int x, int y, int z, BlockState state) {
        int i = index(x, y, z);
        if (i >= 0) cells[i] = state;
    }

    void put(int x, int y, int z, Supplier<? extends Block> block) {
        put(x, y, z, block.get().defaultBlockState());
    }

    boolean free(int x, int y, int z) {
        BlockState state = at(x, y, z);
        return x >= 0 && x < w && z >= 0 && z < d && state != null && state.isAir();
    }

    private boolean solid(int x, int y, int z) {
        BlockState state = at(x, y, z);
        return state != null && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) put(x, y, z, state);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Supplier<? extends Block> block) {
        fill(x0, y0, z0, x1, y1, z1, block.get().defaultBlockState());
    }

    boolean chance(double p) {
        return random.nextDouble() < p;
    }

    int between(int a, int b) {
        return a + random.nextInt(b - a + 1);
    }

    /** The same room in the materials of another floor. */
    Canvas reskin(Look from, Look to) {
        java.util.Map<Block, Block> swap = new java.util.HashMap<>();
        swap.putIfAbsent(from.wall.get(), to.wall.get());
        swap.putIfAbsent(from.floor.get(), to.floor.get());
        swap.putIfAbsent(from.ceiling.get(), to.ceiling.get());
        swap.putIfAbsent(from.dirtyWall.get(), to.dirtyWall.get());
        swap.putIfAbsent(from.dirtyFloor.get(), to.dirtyFloor.get());
        if (from.band != null) swap.putIfAbsent(from.band.get(), (to.band != null ? to.band : to.wall).get());
        for (int i = 0; i < cells.length; i++) if (cells[i] != null && swap.get(cells[i].getBlock()) instanceof Block other && cells[i] == cells[i].getBlock().defaultBlockState()) cells[i] = other.defaultBlockState();
        return this;
    }

    // ---- walls, floor and ceiling
    private boolean dirty(int x, int y, int z, float dirt) { // in patches rather than here and there
        double v = Math.sin(x * .9 + y * .7 + z * .35) + Math.sin(z * .8 - x * .45 + 2) + Math.sin(y * 1.1 + z * .6 + x * .2);
        return v * .22 + random.nextDouble() * .9 < dirt * 1.6 - .1;
    }

    void wall(Look look, int x, int y, int z) {
        wall(look, x, y, z, y);
    }

    /** @param up how far above its own floor, for storeys above the first */
    void wall(Look look, int x, int y, int z, int up) {
        put(x, y, z, up == 1 && look.band != null ? look.band : dirty(x, y, z, look.dirt * (up == 0 ? 1.7f : 1)) ? look.dirtyWall : look.wall);
    }

    void floor(Look look, int x, int z) {
        floor(look, x, -1, z);
    }

    void floor(Look look, int x, int y, int z) {
        put(x, y, z, dirty(x, y + 1, z, look.dirt * .6f) ? look.dirtyFloor : look.floor);
    }

    /** The whole box, hollow, with its doorways cut. */
    Canvas shell(Look look) {
        for (int y = -1; y <= h; y++) for (int z = -1; z <= d; z++) for (int x = -1; x <= w; x++) {
            boolean side = x == -1 || x == w || z == -1 || z == d;
            if (side) wall(look, x, y, z);
            else if (y == -1) floor(look, x, z);
            else if (y == h) put(x, y, z, look.ceiling);
            else put(x, y, z, AIR);
        }
        for (Way way : ways) for (int i = -2; i <= 2; i++) for (int y = 0; y <= 3; y++) {
            boolean frame = Math.abs(i) == 2 || y == 3;
            int[] p = on(way.side, way.along + i, -1);
            put(p[0], y, p[1], frame ? ModBlocks.PLATING.get().defaultBlockState() : AIR);
            if (y == 0 && !frame) put(p[0], -1, p[1], ModBlocks.PLATING);
        }
        return this;
    }

    /** Closes a doorway nobody was given a use for. */
    void seal(Look look, Way way) {
        for (int i = -2; i <= 2; i++) for (int y = 0; y <= 3; y++) {
            int[] p = on(way.side, way.along + i, -1);
            if (Math.abs(i) == 2 || y == 3) wall(look, p[0], y, p[1]);
            else put(p[0], y, p[1], random.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.STAINED_CONCRETE);
        }
    }

    /** Makes of a doorway a hole to crawl through, with a duct in it. */
    void crawl(Look look, Way way) {
        for (int i = -2; i <= 2; i++) for (int y = 0; y <= 3; y++) {
            int[] p = on(way.side, way.along + i, -1);
            if (i == 0 && y == 0) put(p[0], y, p[1], ModBlocks.VENT_DUCT);
            else wall(look, p[0], y, p[1]);
        }
    }

    /** A terminal on this side of a doorway, to the right of it. */
    void terminal(Way way) {
        int[] p = on(way.side, way.along + 2, 0);
        if (at(p[0], 1, p[1]) == null) return;
        on(ModBlocks.DOOR_TERMINAL, p[0], 1, p[1], AttachFace.WALL, way.side.getOpposite());
        data(p[0], 1, p[1]).putBoolean("Free", true);
    }

    /** Where something stands that is so far from a wall: 0 is right against it, -1 the wall itself. */
    int[] on(Direction side, int along, int off) {
        return switch (side) {
            case NORTH -> new int[] {along, off};
            case SOUTH -> new int[] {along, d - 1 - off};
            case WEST -> new int[] {off, along};
            default -> new int[] {w - 1 - off, along};
        };
    }

    int length(Direction side) {
        return side.getAxis() == Direction.Axis.Z ? w : d;
    }

    /** Whether nothing has been put there and it is not in anybody's way in. */
    boolean clear(int x, int z) {
        if (!free(x, 0, z)) return false;
        for (Way way : ways) for (int off = 0; off < 3; off++) for (int i = -2; i <= 2; i++) {
            int[] p = on(way.side, way.along + i, off);
            if (p[0] == x && p[1] == z) return false;
        }
        return true;
    }

    // ---- things. All of them face the way given
    static BlockState facing(Supplier<? extends Block> block, Direction facing) {
        return block.get().defaultBlockState().setValue(Prop.FACING, facing);
    }

    void prop(Supplier<? extends Block> block, int x, int y, int z, Direction facing) {
        if (free(x, y, z)) put(x, y, z, facing(block, facing));
    }

    void tall(Supplier<? extends Block> block, int x, int y, int z, Direction facing) {
        if (!free(x, y, z) || !free(x, y + 1, z)) return;
        for (int i = 0; i < 2; i++) put(x, y + i, z, facing(block, facing).setValue(Pair.CELL, i));
    }

    /** Lying down: its first half here, the second behind it. */
    void flat(Supplier<? extends Block> block, int x, int y, int z, Direction facing) {
        Direction back = facing.getOpposite();
        if (!free(x, y, z) || !free(x + back.getStepX(), y, z + back.getStepZ())) return;
        put(x, y, z, facing(block, facing).setValue(Pair.CELL, 0));
        put(x + back.getStepX(), y, z + back.getStepZ(), facing(block, facing).setValue(Pair.CELL, 1));
    }

    void on(Supplier<? extends Block> fixture, int x, int y, int z, AttachFace face, Direction facing) {
        put(x, y, z, fixture.get().defaultBlockState().setValue(Fixture.FACE, face).setValue(Fixture.FACING, facing));
    }

    void sign(int kind, int x, int y, int z, Direction facing) {
        put(x, y, z, ModBlocks.ANNEX_SIGN.get().defaultBlockState().setValue(AnnexSign.FACING, facing).setValue(AnnexSign.SIGN, kind));
    }

    /** By the middle of its lowest row, or for an even one the block left of the middle. */
    /** The blast door that stands in a doorway. */
    void lock(Way way, String needs) {
        for (int i = -1; i <= 1; i++) { // the end that keeps track of it is on the left, but some doors face in and some out
            int[] p = on(way.side, way.along + i, -1);
            if (at(p[0], 0, p[1]).getBlock() instanceof SlidingDoor door && door.newBlockEntity(BlockPos.ZERO, at(p[0], 0, p[1])) != null) data(p[0], 0, p[1]).putString("Needs", needs);
        }
    }

    void door(Supplier<SlidingDoor> block, int x, int y, int z, Direction facing) {
        SlidingDoor.Kind kind = block.get().kind;
        Direction right = facing.getClockWise();
        int left = -((kind.width - 1) / 2);
        for (int i = 0; i < kind.width * kind.height; i++) {
            int along = left + i % kind.width;
            put(x + right.getStepX() * along, y + i / kind.width, z + right.getStepZ() * along, block.get().defaultBlockState().setValue(Big.FACING, facing).setValue(kind.cell(), i));
        }
    }

    void stair(Supplier<? extends Block> block, int x, int y, int z, Direction up) {
        put(x, y, z, block.get().defaultBlockState().setValue(StairBlock.FACING, up));
    }

    void bars(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (free(x, y, z)) put(x, y, z, ModBlocks.CELL_BARS);
    }

    /** Lamps under the ceiling. One in six has died, one in six is about to. */
    void lamps(int y, int stepX, int stepZ, Direction along) {
        int fromX = Math.max(0, (w - 1) % stepX / 2), fromZ = Math.max(0, (d - 1) % stepZ / 2);
        for (int x = fromX; x < w; x += stepX) for (int z = fromZ; z < d; z += stepZ) lamp(x, y, z, along);
    }

    void lamp(int x, int y, int z, Direction along) {
        if (!free(x, y, z) || !solid(x, y + 1, z)) return;
        int k = random.nextInt(12);
        on(k < 1 ? ModBlocks.BROKEN_LIGHT : k < 3 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, y, z, AttachFace.CEILING, along);
    }

    void pipe(Supplier<? extends Block> pipe, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (free(x, y, z)) put(x, y, z, pipe);
    }

    /** Blood, flesh or Lacquer on whatever is next to it, most of it low down. */
    void grow(Supplier<? extends Block> growth, int tries, int x, int z, double spread) {
        for (int i = 0; i < tries; i++) {
            int gx = (int) Math.round(x + random.nextGaussian() * spread), gz = (int) Math.round(z + random.nextGaussian() * spread), gy = (int) (h * Math.pow(random.nextDouble(), 3));
            if (!free(gx, gy, gz)) continue;
            BlockState state = growth.get().defaultBlockState();
            boolean any = false;
            for (Direction side : Direction.values()) if (solid(gx + side.getStepX(), gy + side.getStepY(), gz + side.getStepZ()) && (side == Direction.DOWN || !any || chance(.5))) {
                state = state.setValue(MultifaceBlock.getFaceProperty(side), true);
                any = true;
            }
            if (any) put(gx, gy, gz, state);
        }
    }

    /** The same within a box, evenly up and down, for something too big to have one middle. */
    void growIn(Supplier<? extends Block> growth, int tries, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int i = 0; i < tries; i++) {
            int gx = between(x0, x1), gy = y0 + (int) ((y1 - y0 + 1) * Math.pow(random.nextDouble(), 1.6)), gz = between(z0, z1);
            if (!free(gx, gy, gz)) continue;
            BlockState state = growth.get().defaultBlockState();
            boolean any = false;
            for (Direction side : Direction.values()) if (solid(gx + side.getStepX(), gy + side.getStepY(), gz + side.getStepZ())) {
                state = state.setValue(MultifaceBlock.getFaceProperty(side), true);
                any = true;
            }
            if (any) put(gx, gy, gz, state);
        }
    }

    /** Something lying about where nobody has put anything. */
    void litter(int count, List<? extends Supplier<? extends Block>> things) {
        for (int i = 0, tries = 0; i < count && tries < 200; tries++) {
            int x = random.nextInt(w), z = random.nextInt(d);
            if (!clear(x, z) || !solid(x, -1, z)) continue;
            Supplier<? extends Block> thing = things.get(random.nextInt(things.size()));
            Direction facing = Direction.from2DDataValue(random.nextInt(4));
            if (thing.get() instanceof Pair) flat(thing, x, 0, z, facing);
            else put(x, 0, z, facing(thing, facing));
            i++;
        }
    }

    /** Lets fences, panes and pipes reach for what is next to them, before anything is in the world. */
    void join() {
        net.minecraft.world.level.BlockGetter view = new net.minecraft.world.level.BlockGetter() {
            @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) { return null; }
            @Override public BlockState getBlockState(BlockPos pos) { return at(pos.getX(), pos.getY(), pos.getZ()) instanceof BlockState s ? s : AIR; }
            @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
            @Override public int getHeight() { return h + deep + 1; }
            @Override public int getMinBuildHeight() { return -deep; }
        };
        for (int y = -deep; y <= h; y++) for (int z = -1; z <= d; z++) for (int x = -1; x <= w; x++) {
            BlockState state = at(x, y, z);
            if (state == null) continue;
            BlockPos pos = new BlockPos(x, y, z);
            if (state.getBlock() instanceof Pipe pipe) put(x, y, z, pipe.joined(state, view, pos));
            else if (state.getBlock() instanceof IronBarsBlock bars) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos next = pos.relative(side);
                    BlockState other = view.getBlockState(next);
                    state = state.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side), bars.attachsTo(other, other.isFaceSturdy(view, next, side.getOpposite())));
                }
                put(x, y, z, state);
            }
        }
    }

    // ---- into the world
    /** @param corner where the inside's 0, 0, 0 goes before it is turned about that corner */
    public void place(LevelAccessor level, BlockPos corner, Rotation turn, boolean lid) {
        List<BlockPos> joined = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (int y = -deep; y <= h; y++) for (int z = -1; z <= d; z++) for (int x = -1; x <= w; x++) {
            BlockState state = at(x, y, z);
            if (state == null) continue;
            boolean loose = !state.isAir() && !state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); // what hangs on walls goes up after the walls
            if (loose != (pass == 1) || !lid && y >= roof) continue;
            BlockPos pos = corner.offset(new BlockPos(x, y, z).rotate(turn));
            level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (state.getBlock() instanceof Pipe || state.getBlock() instanceof IronBarsBlock) joined.add(pos);
        }
        for (BlockPos pos : joined) level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
