package com.halcyon.facility;

import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * One storey laid out at random. Rooms go down first, turned any way and with space between them, and then hallways are run from door to door
 * until all of them hang together. No room ever opens straight into another one.
 * Everything keeps to points 8 blocks apart: the middles of rooms, and with them the middles of their doors, and the middles of hallways.
 */
final class Floor {
    static final int STEP = 8, REACH = 15, SIZE = REACH * 2 + 1;

    /** What a room is for in the layout. SHUT ones have a blast door, HIDDEN ones only a hole to crawl through. */
    enum Kind { OPEN, SHUT, HIDDEN, LANDING, GATE, STAIRS }

    static final class Room {
        final String name;
        final Kind kind;
        final Canvas.Look look;
        /** Null for the foot of the stairs, which are drawn with the floor above. */
        @Nullable final Canvas canvas;
        final List<Canvas.Way> ways;
        final int w, d;
        final List<Canvas.Way> used = new ArrayList<>();
        /** The middle, in blocks from the middle of the floor. */
        int x, z;
        Rotation turn = Rotation.NONE;

        Room(String name, Kind kind, Canvas.Look look, @Nullable Canvas canvas, int w, int d, List<Canvas.Way> ways) {
            this.name = name; this.kind = kind; this.look = look; this.canvas = canvas; this.w = w; this.d = d; this.ways = ways;
        }

        Room(String name, Kind kind, Canvas.Look look, Canvas canvas) {
            this(name, kind, look, canvas, canvas.w, canvas.d, canvas.ways);
        }

        private boolean sideways() { return turn == Rotation.CLOCKWISE_90 || turn == Rotation.COUNTERCLOCKWISE_90; }
        int halfX() { return (sideways() ? d : w) / 2; }
        int halfZ() { return (sideways() ? w : d) / 2; }
        Direction out(Canvas.Way way) { return turn.rotate(way.side()); }

        /** The first point of the grid in front of a door. */
        int[] door(Canvas.Way way) {
            Direction out = out(way);
            int half = out.getAxis() == Direction.Axis.X ? halfX() : halfZ(), far = (half + 5 + STEP - 1) / STEP * STEP;
            return new int[] {x + out.getStepX() * far, z + out.getStepZ() * far};
        }
    }

    /** A room with its corner, 0, 0, 0 of its canvas, in blocks from the middle of the lift's floor. */
    record Piece(String name, Canvas canvas, int x, int y, int z, Rotation turn, int floor, @Nullable Room room) {
        BlockPos at(BlockPos local) {
            return local.rotate(turn).offset(x, y, z);
        }
    }

    final int depth, y;
    /** Where the middle of this floor is. */
    final int baseX, baseZ;
    final List<Room> rooms = new ArrayList<>();
    Canvas halls;
    /** For the next floor. */
    Room stairs;
    private final RandomSource random;
    private final boolean[][] net = new boolean[SIZE][SIZE], taken = new boolean[SIZE][SIZE];
    private final boolean[][] east = new boolean[SIZE][SIZE], south = new boolean[SIZE][SIZE];
    private final List<int[]> rubble = new ArrayList<>();

    Floor(int depth, int y, int baseX, int baseZ, RandomSource random) {
        this.depth = depth; this.y = y; this.baseX = baseX; this.baseZ = baseZ; this.random = random;
    }

    // ---- rooms
    private boolean fits(Room room, List<Room> others) {
        if (Math.max(Math.abs(room.x) + room.halfX(), Math.abs(room.z) + room.halfZ()) > (REACH - 1) * STEP) return false;
        for (Room o : others) if (Math.abs(room.x - o.x) < room.halfX() + o.halfX() + 10 && Math.abs(room.z - o.z) < room.halfZ() + o.halfZ() + 10) return false;
        for (Room o : others) if (covers(o, room) || covers(room, o)) return false;
        return true;
    }

    /** Whether one room is in the way of the doors of another. */
    private static boolean covers(Room room, Room other) {
        for (Canvas.Way way : other.ways) {
            int[] p = other.door(way);
            if (Math.abs(p[0] - room.x) < room.halfX() + 5 && Math.abs(p[1] - room.z) < room.halfZ() + 5) return true;
        }
        return false;
    }

    private boolean place(Room room) {
        double best = Double.MAX_VALUE;
        int bx = 0, bz = 0;
        Rotation bt = null;
        for (int i = 0; i < 160; i++) {
            room.x = (random.nextInt(SIZE) - REACH) * STEP;
            room.z = (random.nextInt(SIZE) - REACH) * STEP;
            room.turn = Rotation.getRandom(random);
            if (!fits(room, rooms)) continue;
            double near = Double.MAX_VALUE;
            for (Room o : rooms) near = Math.min(near, Math.hypot(room.x - o.x, room.z - o.z));
            double score = near + Math.hypot(room.x, room.z) * .3 + random.nextInt(40); // close together, but not in any order
            if (score < best) { best = score; bx = room.x; bz = room.z; bt = room.turn; }
        }
        if (bt == null) return false;
        room.x = bx; room.z = bz; room.turn = bt;
        rooms.add(room);
        return true;
    }

    /** Puts what has to be passed to get further down straight in front of the stairs, so that there is no way round it. */
    private boolean placeGate(Room gate, Room stairs) {
        for (int i = 0; i < 400; i++) {
            gate.x = (random.nextInt(SIZE) - REACH) * STEP;
            gate.z = (random.nextInt(SIZE) - REACH) * STEP;
            gate.turn = Rotation.getRandom(random);
            Canvas.Way far = gate.ways.getFirst(), in = stairs.ways.getFirst();
            Direction out = gate.out(far);
            stairs.turn = Arrays.stream(Rotation.values()).filter(t -> t.rotate(in.side()) == out.getOpposite()).findFirst().orElseThrow();
            int[] p = gate.door(far);
            int back = (stairs.w / 2 + 5 + STEP - 1) / STEP * STEP;
            stairs.x = p[0] + out.getStepX() * back;
            stairs.z = p[1] + out.getStepZ() * back;
            if (Math.hypot(stairs.x, stairs.z) < 48 || !fits(gate, rooms) || !fits(stairs, rooms)) continue;
            gate.used.add(far);
            stairs.used.add(in);
            rooms.add(gate);
            rooms.add(stairs);
            take(p); // nobody else's hallway may cross in between
            return true;
        }
        return false;
    }

    // ---- hallways
    private static int cell(int block) { return block / STEP + REACH; }
    private void take(int[] p) { taken[cell(p[0])][cell(p[1])] = true; }
    private boolean open(int i, int j) { return i >= 0 && j >= 0 && i < SIZE && j < SIZE && !taken[i][j]; }

    /** From a door to the nearest hallway, or to every point there is if there is none yet. */
    private boolean run(int[] from, double[] rows, double[] columns) {
        int si = cell(from[0]), sj = cell(from[1]);
        if (!open(si, sj)) return false;
        if (net[si][sj]) return true;
        double[][] cost = new double[SIZE][SIZE];
        for (double[] c : cost) Arrays.fill(c, Double.MAX_VALUE);
        int[][] back = new int[SIZE][SIZE];
        record At(int i, int j, double cost) {}
        PriorityQueue<At> queue = new PriorityQueue<>((a, b) -> Double.compare(a.cost, b.cost));
        cost[si][sj] = 0;
        queue.add(new At(si, sj, 0));
        while (!queue.isEmpty()) {
            At at = queue.poll();
            if (at.cost > cost[at.i][at.j]) continue;
            if (net[at.i][at.j]) {
                int i = at.i, j = at.j;
                while (i != si || j != sj) {
                    Direction d = Direction.from2DDataValue(back[i][j]);
                    join(i, j, d.getOpposite());
                    net[i][j] = true;
                    i -= d.getStepX();
                    j -= d.getStepZ();
                }
                net[si][sj] = true;
                return true;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int i = at.i + d.getStepX(), j = at.j + d.getStepZ();
                if (!open(i, j)) continue;
                double c = at.cost + (d.getAxis() == Direction.Axis.X ? rows[j] : columns[i]);
                if (c >= cost[i][j]) continue;
                cost[i][j] = c;
                back[i][j] = d.get2DDataValue();
                queue.add(new At(i, j, c));
            }
        }
        return false;
    }

    private void join(int i, int j, Direction d) {
        switch (d) {
            case EAST -> east[i][j] = true;
            case WEST -> east[i - 1][j] = true;
            case SOUTH -> south[i][j] = true;
            default -> south[i][j - 1] = true;
        }
    }

    private int joins(int i, int j) {
        return (east[i][j] ? 1 : 0) + (i > 0 && east[i - 1][j] ? 1 : 0) + (south[i][j] ? 1 : 0) + (j > 0 && south[i][j - 1] ? 1 : 0);
    }

    /** @return false if this one did not work out, and another has to be tried */
    boolean lay(Room first, @Nullable Room gate, @Nullable Room last, List<Room> others) {
        rooms.add(first);
        stairs = last;
        if (gate != null && !placeGate(gate, last)) return false;
        if (gate == null && last != null) {
            boolean ok = false;
            for (int i = 0; i < 40 && !ok; i++) {
                if (!place(last)) return false;
                ok = Math.hypot(last.x, last.z) >= 48;
                if (!ok) rooms.remove(last);
            }
            if (!ok) return false;
        }
        for (Room room : others) if (!place(room)) return false;
        for (Room room : rooms) for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++)
            if (Math.abs((i - REACH) * STEP - room.x) < room.halfX() + 5 && Math.abs((j - REACH) * STEP - room.z) < room.halfZ() + 5) taken[i][j] = true;

        double[] rows = new double[SIZE], columns = new double[SIZE]; // some lines are liked better than others, which makes long halls
        for (int i = 0; i < SIZE; i++) { rows[i] = 1 + random.nextDouble() * 1.3; columns[i] = 1 + random.nextDouble() * 1.3; }
        boolean started = false;
        for (Room room : rooms) {
            boolean one = false;
            List<Canvas.Way> ways = new ArrayList<>(room.ways);
            if (room.kind != Kind.GATE) java.util.Collections.shuffle(ways, new java.util.Random(random.nextLong()));
            if (room.kind == Kind.STAIRS && gate != null) continue;
            for (Canvas.Way way : ways) {
                if (room.used.contains(way) || room.kind == Kind.SHUT && one || room.kind == Kind.STAIRS && one || one && room.kind == Kind.OPEN && random.nextInt(6) == 0) continue;
                int[] p = room.door(way);
                if (!started) {
                    if (!open(cell(p[0]), cell(p[1]))) continue;
                    net[cell(p[0])][cell(p[1])] = true;
                    started = true;
                } else if (!run(p, rows, columns)) continue;
                room.used.add(way);
                one = true;
            }
            if (!one) return false;
        }
        for (int i = 0, made = 0; i < 200 && made < 5; i++) if (deadEnd()) made++;
        return true;
    }

    /** A hallway that only leads to where the roof came down. */
    private boolean deadEnd() {
        int i = random.nextInt(SIZE), j = random.nextInt(SIZE);
        Direction d = Direction.from2DDataValue(random.nextInt(4));
        if (!net[i][j]) return false;
        for (int k = 1; k <= 2; k++) if (!open(i + d.getStepX() * k, j + d.getStepZ() * k) || net[i + d.getStepX() * k][j + d.getStepZ() * k]) return false;
        for (int k = 0; k < 2; k++) join(i + d.getStepX() * k, j + d.getStepZ() * k, d);
        for (int k = 1; k <= 2; k++) net[i + d.getStepX() * k][j + d.getStepZ() * k] = true;
        rubble.add(new int[] {i + d.getStepX() * 2, j + d.getStepZ() * 2, d.get2DDataValue()});
        return true;
    }

    // ---- painting
    private static final int MIDDLE = REACH * STEP + 4;

    void paint(Canvas.Look look) {
        int size = MIDDLE * 2 + 1;
        byte[][] in = new byte[size + 2][size + 2];
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) if (net[i][j]) {
            int x = (i - REACH) * STEP, z = (j - REACH) * STEP;
            mark(in, x - 2, z - 2, x + 2, z + 2, 1);
            if (east[i][j]) mark(in, x, z - 2, x + STEP, z + 2, 1);
            if (south[i][j]) mark(in, x - 2, z, x + 2, z + STEP, 1);
        }
        for (Room room : rooms) for (Canvas.Way way : room.used) {
            Direction out = room.out(way), side = out.getClockWise();
            int half = out.getAxis() == Direction.Axis.X ? room.halfX() : room.halfZ();
            int[] p = room.door(way);
            int far = Math.abs(p[0] - room.x) + Math.abs(p[1] - room.z);
            for (int off = half + 2; off <= far; off++) for (int i = -2; i <= 2; i++) {
                int x = room.x + out.getStepX() * off + side.getStepX() * i, z = room.z + out.getStepZ() * off + side.getStepZ() * i;
                if (off > half + 2) mark(in, x, z, x, z, 1);
                else if (room.kind == Kind.HIDDEN ? i == 0 : Math.abs(i) < 2) mark(in, x, z, x, z, room.kind == Kind.HIDDEN ? 3 : 2);
            }
        }
        Canvas c = halls = Halls.net(look, in, random);
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) if (net[i][j]) {
            int x = i * STEP + 4, z = j * STEP + 4;
            boolean along = i > 0 && east[i - 1][j] || east[i][j];
            c.lamp(x, 3, z, along ? Direction.EAST : Direction.NORTH);
            if (east[i][j]) c.lamp(x + STEP / 2, 3, z, Direction.EAST);
            if (south[i][j]) c.lamp(x, 3, z + STEP / 2, Direction.NORTH);
            if (joins(i, j) > 2 && random.nextInt(3) == 0) c.sign(random.nextInt(8), x, 2, z, Direction.NORTH);
        }
        for (Room room : rooms) for (Canvas.Way way : room.used) {
            Direction out = room.out(way), side = out.getClockWise();
            int half = out.getAxis() == Direction.Axis.X ? room.halfX() : room.halfZ(), off = half + 3;
            int x = room.x + MIDDLE + out.getStepX() * off, z = room.z + MIDDLE + out.getStepZ() * off;
            if (room.kind == Kind.HIDDEN) c.on(ModBlocks.VENT_COVER, x, 0, z, AttachFace.WALL, out);
            boolean behind = room.kind == Kind.GATE && way == room.ways.getFirst();
            if (behind) c.data(x + side.getStepX() * 2, 1, z + side.getStepZ() * 2).putBoolean("Free", true);
            if (behind || room.kind == Kind.SHUT || room.kind == Kind.STAIRS) c.on(ModBlocks.DOOR_TERMINAL, x + side.getStepX() * 2, 1, z + side.getStepZ() * 2, AttachFace.WALL, out);
        }
        for (int[] at : rubble) Halls.rubble(c, at[0] * STEP + 4, at[1] * STEP + 4, Direction.from2DDataValue(at[2]));
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) {
            if (east[i][j] && random.nextInt(5) > 0) Halls.dress(c, i * STEP + 8, j * STEP + 4, true, depth * 3 / 5);
            if (south[i][j] && random.nextInt(5) > 0) Halls.dress(c, i * STEP + 4, j * STEP + 8, false, depth * 3 / 5);
        }
        for (Room room : rooms) if (room.canvas != null) for (Canvas.Way way : room.ways) {
            if (room.kind == Kind.GATE && way == room.ways.getFirst()) room.canvas.lock(way, "power+id_tag");
            if (!room.used.contains(way)) room.canvas.seal(room.look, way);
            else if (room.kind == Kind.HIDDEN) room.canvas.crawl(room.look, way);
            else if (room.kind == Kind.SHUT || room.kind == Kind.STAIRS) {
                int[] p = room.canvas.on(way.side(), way.along(), -1);
                room.canvas.door(ModBlocks.BLAST_DOOR, p[0], 0, p[1], way.side());
                room.canvas.terminal(way);
                String needs = room.kind == Kind.STAIRS ? depth == 2 ? "red_keycard+task" : depth > 0 ? "power+task" : "" : depth == 4 ? "blue_keycard" : "black_keycard";
                if (!needs.isEmpty()) room.canvas.lock(way, needs);
            }
        }
    }

    private static void mark(byte[][] in, int x0, int z0, int x1, int z1, int use) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (in[x + MIDDLE + 1][z + MIDDLE + 1] != 1) in[x + MIDDLE + 1][z + MIDDLE + 1] = (byte) use;
    }

    List<Piece> pieces() {
        List<Piece> all = new ArrayList<>();
        all.add(new Piece("halls", halls, baseX - MIDDLE, y, baseZ - MIDDLE, Rotation.NONE, depth, null));
        for (Room room : rooms) if (room.canvas != null) {
            BlockPos middle = new BlockPos(room.w / 2, 0, room.d / 2).rotate(room.turn);
            all.add(new Piece(room.name, room.canvas, baseX + room.x - middle.getX(), y, baseZ + room.z - middle.getZ(), room.turn, depth, room));
        }
        return all;
    }

    /** A place at the end of one of the longest straight hallways, and which way it goes. */
    int[] view(int which) {
        List<int[]> all = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) for (Direction d : Direction.Plane.HORIZONTAL) if (net[i][j]) {
            int n = 0;
            for (int x = i, z = j; leads(x, z, d); x += d.getStepX(), z += d.getStepZ()) n++;
            if (n > 1 && !leads(i, j, d.getOpposite())) all.add(new int[] {baseX + (i - REACH) * STEP, y, baseZ + (j - REACH) * STEP, d.get2DDataValue(), n});
        }
        all.sort((a, b) -> b[4] - a[4]);
        return all.isEmpty() ? null : all.get(which % all.size());
    }

    /** Whether something in a hallway may lie behind where the roof came down. */
    boolean buried(BlockPos at) {
        for (int[] r : rubble) if (Math.max(Math.abs(baseX + (r[0] - REACH) * STEP - at.getX()), Math.abs(baseZ + (r[1] - REACH) * STEP - at.getZ())) < STEP) return true;
        return false;
    }

    /** Everywhere that hallways meet, turn or go on, in blocks from the middle of the lift's floor. */
    List<BlockPos> crossings() {
        List<BlockPos> all = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) if (net[i][j]) all.add(new BlockPos(baseX + (i - REACH) * STEP, y, baseZ + (j - REACH) * STEP));
        return all;
    }

    private boolean leads(int i, int j, Direction d) {
        return switch (d) {
            case EAST -> east[i][j];
            case WEST -> i > 0 && east[i - 1][j];
            case SOUTH -> south[i][j];
            default -> j > 0 && south[i][j - 1];
        };
    }
}
