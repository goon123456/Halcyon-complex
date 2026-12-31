package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.Pipe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** The six floors under one lift, the same every time they are drawn from the same number. */
public final class Underground {
    /** How high the floors are. The stairs go 12 down for each time round, so these lie a multiple of that apart. */
    /** How many floors there are. */
    public static final int FLOORS = 6;
    /**
     * Where each floor is in the plan. In the world every floor is a dimension of its own and stands at {@link #LEVEL}:
     * the plan keeps them one under the other only so that every place in it has its own numbers.
     */
    public static final int[] HEIGHTS = new int[FLOORS];
    static { for (int i = 0; i < FLOORS; i++) HEIGHTS[i] = 1000 - 40 * i; }
    /** The height of every floor in its own dimension. */
    public static final int LEVEL = 100;
    /** The car that goes down from each floor, in the plan: its middle and the way its doors look. Null for the lowest. */
    final BlockPos[] cars = new BlockPos[FLOORS];
    final Direction[] carFacing = new Direction[FLOORS];

    @javax.annotation.Nullable public BlockPos car(int floor) { return cars[floor]; }
    public Direction carFacing(int floor) { return carFacing[floor]; }

    /** From the plan to the world, and back. */
    public static int realY(int planY, int floor) { return planY - HEIGHTS[floor] + LEVEL; }
    public static int planY(int realY, int floor) { return realY - LEVEL + HEIGHTS[floor]; }
    public static final String[] NAMES = {"Quarters", "Gardens", "Research", "Cells", "Works", "Core"};
    private static final Canvas.Look[] HALLS = {Looks.HALL, Looks.GARDEN_HALL, Looks.LAB_HALL, Looks.CELL_HALL, Looks.WORKS_HALL, Looks.FLESH};
    final List<Floor> floors = new ArrayList<>();
    final List<Floor.Piece> pieces = new ArrayList<>();
    final Furnishing things;

    public Underground(long seed) {
        RandomSource random = RandomSource.create(seed);
        for (int i = 0; i < HEIGHTS.length; i++) {
            Floor floor = null;
            for (int tries = 0; floor == null; tries++) {
                floor = new Floor(i, HEIGHTS[i], 0, 0, RandomSource.create(random.nextLong()));
                if (!lay(floor, i, RandomSource.create(random.nextLong()))) floor = null;
                if (tries > 200) throw new IllegalStateException("No layout for floor " + i + " of " + seed);
            }
            floor.paint(HALLS[i]);
            floors.add(floor);
            for (Floor.Piece p : floor.pieces()) {
                pieces.add(p);
                if (p.name().equals("elevator")) {
                    cars[i] = p.at(Quarters.CAR);
                    carFacing[i] = p.turn().rotate(Direction.NORTH);
                }
            }
        }
        things = new Furnishing(this, RandomSource.create(random.nextLong()));
    }

    private static Floor.Room room(String name, Floor.Kind kind, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) {
        return new Floor.Room(name, kind, look, painter.apply(RandomSource.create(r.nextLong())));
    }

    private static boolean lay(Floor floor, int i, RandomSource r) {
        Floor.Room first = room("arrival", Floor.Kind.LANDING, Looks.LIVING, Quarters::landing, r), gate = null, last = null;
        if (i < HEIGHTS.length - 1) last = room("elevator", Floor.Kind.STAIRS, Looks.PLANT, Quarters::elevator, r);
        if (i == 0) gate = room("decontamination", Floor.Kind.GATE, Looks.LAB, Research::decontamination, r);
        List<Floor.Room> others = new ArrayList<>();
        Floor.Kind open = Floor.Kind.OPEN, shut = Floor.Kind.SHUT, hidden = Floor.Kind.HIDDEN;
        switch (i) { // the big ones first, while there is room
            case 0 -> {
                others.add(room("atrium", open, Looks.LIVING, Quarters::atrium, r));
                others.add(room("cafeteria", open, Looks.LIVING, Quarters::cafeteria, r));
                others.add(room("generators", open, Looks.PLANT, Quarters::generators, r));
                for (int k = 0; k < 2; k++) others.add(room("dorms", open, Looks.LIVING, Quarters::dorms, r));
                others.add(room("freezer", open, Looks.COLD, Quarters::freezer, r));
                others.add(room("pumps", open, Looks.PLANT, Quarters::pumps, r));
                others.add(room("kitchen", open, Looks.WET, Quarters::kitchen, r));
                for (int k = 0; k < 2; k++) others.add(room("washroom", open, Looks.WET, Quarters::washroom, r));
                for (int k = 0; k < 2; k++) others.add(room("store", k == 0 ? open : hidden, Looks.PLANT, Quarters::store, r)); // the second one's door is long gone: only a duct leads in
                others.add(room("safe_room", open, Looks.SAFE, Quarters::safe, r));
                others.add(room("nursery", hidden, Looks.PADDED, Quarters::nursery, r));
                others.add(room("hideout", hidden, Looks.PLANT, Quarters::hideout, r));
            }
            case 1 -> {
                others.add(room("greenhouse", open, Looks.GARDEN, Tasks.with("valve", Gardens::greenhouse), r));
                others.add(room("orchard", open, Looks.GARDEN, Tasks.with("valve", Gardens::orchard), r));
                for (int k = 0; k < 2; k++) others.add(room("racks", open, Looks.GARDEN, Tasks.with("valve", Gardens::racks), r));
                others.add(room("fishery", open, Looks.WET, Tasks.with("valve", Gardens::fishery), r));
                others.add(room("cellar", open, Looks.PLANT, Tasks.with("valve", Gardens::cellar), r));
                others.add(room("compost", open, Looks.PLANT, Tasks.with("valve", Gardens::compost), r));
                others.add(room("switchroom", open, Looks.PLANT, Gardens::switchroom, r));
                others.add(room("pumps", open, Looks.PLANT, Tasks.with("valve", Quarters::pumps), r));
                for (int k = 0; k < 2; k++) others.add(room("store", k == 0 ? open : hidden, Looks.PLANT, Quarters::store, r)); // the second one's door is long gone: only a duct leads in
                others.add(room("safe_room", open, Looks.SAFE, Quarters::safe, r));
                others.add(room("bower", hidden, Looks.GARDEN, Gardens::bower, r));
            }
            case 2 -> {
                others.add(room("specimens", open, Looks.LAB, Tasks.with("tank", Research::specimens), r));
                others.add(room("containment", open, Looks.PLANT, Tasks.with("tank", Research::containment), r));
                others.add(room("library", open, Looks.LIVING, Tasks.with("analyser", Research::library), r));
                for (int k = 0; k < 2; k++) others.add(room("medbay", open, Looks.LAB, Tasks.with("analyser", Research::medbay), r));
                others.add(room("servers", open, Looks.COLD, Research::servers, r));
                others.add(room("theatre", open, Looks.LAB, Tasks.with("analyser", Research::theatre), r));
                others.add(room("security", open, Looks.HALL, Research::security, r));
                others.add(room("washroom", open, Looks.WET, Quarters::washroom, r));
                for (int k = 0; k < 2; k++) others.add(room("store", k == 0 ? open : hidden, Looks.PLANT, Quarters::store, r)); // the second one's door is long gone: only a duct leads in
                others.add(room("safe_room", open, Looks.SAFE, Quarters::safe, r));
                others.add(room("study", hidden, Looks.SAFE, Research::study, r));
                others.add(room("listening", hidden, Looks.PADDED, Research::listening, r));
            }
            case 3 -> {
                others.add(room("cellblock", open, Looks.CELL, Tasks.with("lever", Cells::cellblock), r));
                others.add(room("exercise", open, Looks.CELL, Tasks.with("lever", Cells::exercise), r));
                others.add(room("chapel", open, Looks.CELL, Tasks.with("lever", Cells::chapel), r));
                for (int k = 0; k < 2; k++) others.add(room("padded", open, Looks.CELL, Tasks.with("lever", Cells::padded), r));
                others.add(room("morgue", open, Looks.LAB, Tasks.with("lever", Cells::morgue), r));
                others.add(room("showers", open, Looks.WET, Tasks.with("lever", Cells::showers), r));
                others.add(room("interrogation", open, Looks.CELL, Tasks.with("lever", Cells::interrogation), r));
                others.add(room("guardroom", open, Looks.HALL, Cells::guardroom, r));
                others.add(room("store", open, Looks.PLANT, Quarters::store, r));
                others.add(room("safe_room", open, Looks.SAFE, Quarters::safe, r));
                others.add(room("burrow", hidden, Looks.CELL, Cells::burrow, r));
            }
            case 4 -> {
                others.add(room("turbines", open, Looks.PLANT, Works::turbines, r));
                for (int k = 0; k < 2; k++) others.add(room("maze", open, Looks.WORKS, Tasks.with("pump", Works::maze), r));
                for (int k = 0; k < 2; k++) others.add(room("tunnel", open, Looks.WORKS, Tasks.with("pump", Works::tunnel), r));
                for (int k = 0; k < 2; k++) others.add(room("valves", open, Looks.PLANT, Tasks.with("pump", Works::valves), r));
                others.add(room("pumps", open, Looks.PLANT, Tasks.with("pump", Quarters::pumps), r));
                others.add(room("store", open, Looks.PLANT, Quarters::store, r));
                others.add(room("shelter", open, Looks.SAFE, Works::shelter, r));
                others.add(room("vault", shut, Looks.COLD, Works::vault, r));
                others.add(room("shrine", hidden, Looks.WET, Works::shrine, r));
            }
            default -> {
                others.add(room("cavern", open, Looks.FLESH, Core::cavern, r));
                others.add(room("reactor", open, Looks.PLANT, Works::reactor, r));
                others.add(room("pool", open, Looks.FLESH, Core::pool, r));
                for (int k = 0; k < 3; k++) others.add(room("hoard", shut, Looks.FLESH, Core::hoard, r));
                others.add(room("shelter", open, Looks.SAFE, Works::shelter, r));
            }
        }
        return floor.lay(first, gate, last, others);
    }

    /** The name of the room that holds a point of the plan, or null in a hallway and in rock. */
    @javax.annotation.Nullable
    String room(BlockPos at) {
        for (Floor.Piece p : pieces) {
            if (p.room() == null || Math.abs(at.getY() - p.y()) > 20) continue;
            BlockPos far = new BlockPos(p.canvas().w - 1, 0, p.canvas().d - 1).rotate(p.turn());
            if (at.getX() >= Math.min(p.x(), p.x() + far.getX()) - 1 && at.getX() <= Math.max(p.x(), p.x() + far.getX()) + 1 && at.getZ() >= Math.min(p.z(), p.z() + far.getZ()) - 1 && at.getZ() <= Math.max(p.z(), p.z() + far.getZ()) + 1) return p.name();
        }
        return null;
    }

    /** What stands there, in blocks from the middle of the lift's floor. Null for rock. */
    BlockState at(int x, int y, int z) {
        BlockState found = null;
        for (Floor.Piece p : pieces) {
            BlockState state = at(p, x, y, z);
            if (state != null) found = state;
        }
        return found;
    }

    static BlockState at(Floor.Piece p, int x, int y, int z) {
        int dx = x - p.x(), dz = z - p.z();
        int lx = switch (p.turn()) { case NONE -> dx; case CLOCKWISE_90 -> dz; case CLOCKWISE_180 -> -dx; case COUNTERCLOCKWISE_90 -> -dz; };
        int lz = switch (p.turn()) { case NONE -> dz; case CLOCKWISE_90 -> -dx; case CLOCKWISE_180 -> -dz; case COUNTERCLOCKWISE_90 -> dx; };
        BlockState state = p.canvas().at(lx, y - p.y(), lz);
        return state == null || p.turn() == Rotation.NONE ? state : state.rotate(p.turn());
    }

    /** Everything in a box 16 wide, in order. The later of two wins. */
    void paint(int x0, int z0, BiConsumer<BlockPos, BlockState> put) {
        paint(-1, x0, z0, put);
    }

    /** Only one floor of it, or all of them for -1. Still in the plan's own heights. */
    void paint(int floor, int x0, int z0, BiConsumer<BlockPos, BlockState> put) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Floor.Piece p : pieces) {
            if (floor >= 0 && p.floor() != floor) continue;
            Canvas c = p.canvas();
            BlockPos far = new BlockPos(c.w - 1, 0, c.d - 1).rotate(p.turn());
            int ax = Math.max(x0, p.x() + Math.min(0, far.getX()) - 1), bx = Math.min(x0 + 15, p.x() + Math.max(0, far.getX()) + 1);
            int az = Math.max(z0, p.z() + Math.min(0, far.getZ()) - 1), bz = Math.min(z0 + 15, p.z() + Math.max(0, far.getZ()) + 1);
            for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) for (int y = p.y() - c.deep; y <= p.y() + c.h; y++) {
                BlockState state = at(p, x, y, z);
                if (state != null) put.accept(pos.set(x, y, z), state);
            }
        }
    }

    /** What has to know its neighbours before it looks right. */
    static boolean joined(BlockState state) {
        return state.getBlock() instanceof Pipe || state.getBlock() instanceof IronBarsBlock;
    }

    // ---- where they are: every lift has its own strip of the dimension, and every new layout is further along it
    private static final int APART = 4096, NEXT = 2048;

    public static int middleX(int id) { return id * APART + 8; }
    public static int middleZ(int epoch) { return epoch * NEXT + 8; }
    public static int id(double x) { return Math.floorDiv((int) Math.floor(x) + APART / 2, APART); }
    public static int epoch(double z) { return Math.floorDiv((int) Math.floor(z) + NEXT / 2, NEXT); }

    private record Key(long seed, int id, int epoch) {}
    private static final java.util.LinkedHashMap<Key, Underground> DRAWN = new java.util.LinkedHashMap<>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Key, Underground> eldest) { return size() > 4; }
    };

    public static Underground of(long worldSeed, int id, int epoch) {
        synchronized (DRAWN) {
            return DRAWN.computeIfAbsent(new Key(worldSeed, id, epoch), k -> {
                long t = System.nanoTime();
                Underground u = new Underground(net.minecraft.util.Mth.getSeed(id, epoch, 77) ^ worldSeed * 0x9E3779B97F4A7C15L);
                Halcyon.LOGGER.info("Drew the underground of lift {}, layout {}, in {} ms", id, epoch, (System.nanoTime() - t) / 1000000);
                return u;
            });
        }
    }
}
