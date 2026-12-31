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

/** The twenty-five floors under one lift, the same every time they are drawn from the same number. */
public final class Underground {
    /** How high the floors are. The stairs go 12 down for each time round, so these lie a multiple of that apart. */
    /** How many floors there are. */
    public static final int FLOORS = 25;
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
    /** Which way the car that arrives on a floor opens, where the floor's own room says so. Null where it opens as the lift above does. */
    final Direction[] arrives = new Direction[FLOORS];
    /** Which way a floor's car down opens if its room is the floor's own, cut out of solid wall. Null otherwise. */
    final Direction[] carOuts = new Direction[FLOORS];
    @javax.annotation.Nullable Direction carOut(int floor) { return carOuts[floor]; }
    @javax.annotation.Nullable public Direction arrives(int floor) { return arrives[floor]; }

    @javax.annotation.Nullable public BlockPos car(int floor) { return cars[floor]; }
    public Direction carFacing(int floor) { return carFacing[floor]; }

    /** From the plan to the world, and back. */
    public static int realY(int planY, int floor) { return planY - HEIGHTS[floor] + LEVEL; }
    public static int planY(int realY, int floor) { return realY - LEVEL + HEIGHTS[floor]; }
    /** What a floor is called, on the lift's panel. */
    public static String name(int floor) { return Theme.of(floor).name; }
    final List<Floor> floors = new ArrayList<>();
    final List<Floor.Piece> pieces = new ArrayList<>();
    final Furnishing things;

    public Underground(long seed) {
        RandomSource random = RandomSource.create(seed);
        for (int i = 0; i < HEIGHTS.length; i++) {
            Floor floor = null;
            for (int tries = 0; floor == null; tries++) {
                floor = new Floor(i, HEIGHTS[i] - Guests.SUNK.getOrDefault(Theme.of(i).name, 0), 0, 0, RandomSource.create(random.nextLong()));
                if (!lay(floor, i, RandomSource.create(random.nextLong())) || !offers(floor, Theme.of(i))) floor = null;
                if (tries > 200) throw new IllegalStateException("No layout for floor " + i + " of " + seed);
            }
            floor.paint(Theme.of(i).hall);
            floors.add(floor);
            for (Floor.Piece p : floor.pieces()) {
                pieces.add(p);
                if (p.name().equals("arrival") && car(p.canvas()) != null) arrives[i] = p.turn().rotate(Direction.SOUTH);
                if (p.name().equals("elevator")) {
                    BlockPos own = car(p.canvas());
                    cars[i] = p.at(own == null ? Quarters.CAR : own);
                    carFacing[i] = p.turn().rotate(own == null ? Direction.NORTH : Direction.SOUTH);
                    if (own != null) carOuts[i] = carFacing[i];
                }
            }
        }
        things = new Furnishing(this, RandomSource.create(random.nextLong()));
        for (int i = 0; i < floors.size(); i++) { // last of all, so that water and webs come over what the floor's things put in
            java.util.function.BiConsumer<String, Canvas> dress = Guests.DRESS.get(Theme.of(i).name);
            if (dress != null) for (Floor.Piece p : floors.get(i).pieces()) dress.accept(p.name(), p.canvas());
        }
        Writings.put(this, seed);
        Grown.put(this, seed);
        for (Floor floor : floors) floor.hang();
    }

    /** The middle of the car in a room that says where its elevator is: four behind the mark, which is in front of its doorway to the south. */
    @javax.annotation.Nullable
    private static BlockPos car(Canvas c) {
        for (Canvas.Mark mark : c.marks) if (mark.kind().equals("elevator")) return mark.at().north(4);
        return null;
    }

    private static Floor.Room room(String name, Floor.Kind kind, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) {
        return new Floor.Room(name, kind, look, painter.apply(RandomSource.create(r.nextLong())));
    }

    /** Whether the rooms that came of it have enough places for what the floor wants done. */
    private static boolean offers(Floor floor, Theme theme) {
        java.util.Map<String, Integer> found = new java.util.HashMap<>();
        for (Floor.Room room : floor.rooms) if (room.kind == Floor.Kind.OPEN && room.canvas != null) for (Canvas.Mark mark : room.canvas.marks) found.merge(mark.kind(), 1, Integer::sum);
        return switch (theme.mode) {
            case NONE, TRIALS -> true;
            case SAMPLE -> found.containsKey("tank") && found.containsKey("analyser");
            case KEYS -> found.containsKey("reactor");
            case CODE -> found.getOrDefault(theme.kind, 0) >= theme.many && found.getOrDefault("clue", 0) >= theme.many;
            case POWER -> java.util.Arrays.stream(theme.kinds()).allMatch(found::containsKey);
            default -> found.getOrDefault(theme.kind, 0) >= theme.many;
        };
    }

    private static boolean lay(Floor floor, int i, RandomSource r) {
        String name = Theme.of(i).name; // a floor may bring its own rooms for the two cars
        Floor.Room first = room("arrival", Floor.Kind.LANDING, Looks.LIVING, Guests.room("arrival@" + name, Quarters::landing), r), last = null;
        BlockPos own = car(first.canvas);
        if (own != null) { first.x = first.canvas.w / 2 - own.getX(); first.z = first.canvas.d / 2 - own.getZ(); }
        if (i < HEIGHTS.length - 1) last = room("elevator", Floor.Kind.STAIRS, Looks.PLANT, Guests.room("elevator@" + name, Quarters::elevator), r);
        Theme.Plan plan = new Theme.Plan(Theme.of(i));
        plan.theme.rooms.add(plan, r);
        Floor.Room gate = plan.gate;
        List<Floor.Room> others = plan.rooms;
        return floor.lay(first, gate, last, others, plan.theme.maze());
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
    private static final class Drawn {
        final java.util.concurrent.CompletableFuture<Underground> plan = new java.util.concurrent.CompletableFuture<>();
        volatile long asked = System.nanoTime();
    }
    private static final java.util.concurrent.ConcurrentHashMap<Key, Drawn> DRAWN = new java.util.concurrent.ConcurrentHashMap<>();
    /** So many are kept, however long nobody asks for them, and those of the last minutes besides. */
    private static final int KEPT = 4;
    private static final long RECENT = 300_000_000_000L;

    /** Waits for it if it is still being drawn, and draws it here if nobody has begun to. */
    public static Underground of(long worldSeed, int id, int epoch) {
        Key key = new Key(worldSeed, id, epoch);
        Drawn known = DRAWN.get(key);
        if (known == null) {
            Drawn mine = new Drawn();
            known = DRAWN.putIfAbsent(key, mine);
            if (known == null) draw(key, known = mine);
        }
        known.asked = System.nanoTime();
        return known.plan.join();
    }

    /** Has it drawn beside the game, so that nobody has to wait when it is needed. That takes a second or two. */
    public static void ready(long worldSeed, int id, int epoch) {
        Key key = new Key(worldSeed, id, epoch);
        Drawn known = DRAWN.get(key), mine = new Drawn();
        if (known != null) known.asked = System.nanoTime();
        else if (DRAWN.putIfAbsent(key, mine) == null) { // not one of the game's own workers: those may all be waiting for it
            Thread thread = new Thread(() -> draw(key, mine), "Halcyon floor plans");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            thread.start();
        }
    }

    private static void draw(Key key, Drawn into) {
        long t = System.nanoTime();
        try {
            into.plan.complete(new Underground(net.minecraft.util.Mth.getSeed(key.id, key.epoch, 77) ^ key.seed * 0x9E3779B97F4A7C15L));
        } catch (Throwable e) {
            DRAWN.remove(key, into);
            into.plan.completeExceptionally(e);
            Halcyon.LOGGER.error("Could not draw the underground of lift {}, layout {}", key.id, key.epoch, e);
            return;
        }
        long now = System.nanoTime();
        Halcyon.LOGGER.info("Drew the underground of lift {}, layout {}, in {} ms", key.id, key.epoch, (now - t) / 1000000);
        if (DRAWN.size() <= KEPT) return;
        DRAWN.entrySet().stream().filter(e -> e.getValue() != into && e.getValue().plan.isDone() && now - e.getValue().asked > RECENT)
                .sorted(java.util.Comparator.comparingLong(e -> e.getValue().asked)).limit(DRAWN.size() - KEPT).toList().forEach(e -> DRAWN.remove(e.getKey(), e.getValue()));
    }

    /** Nothing of a world is kept once it is closed. */
    public static void forget() { DRAWN.clear(); }
}
