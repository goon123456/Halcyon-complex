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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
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
        /** Whether its doorways are grown shut, see Grown. */
        boolean grown;
        /** Ways that are no door but the mouth of a duct. */
        final List<Canvas.Way> vents = new ArrayList<>();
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

        /** A point of a side, so far in from its wall (or out, below nothing), in blocks from the middle of the floor. */
        int[] spot(Canvas.Way way, int off) {
            int[] p = canvas.on(way.side(), way.along(), off);
            BlockPos turned = new BlockPos(p[0] - w / 2, 0, p[1] - d / 2).rotate(turn);
            return new int[] {x + turned.getX(), z + turned.getZ()};
        }

        /** How far out from the wall the grid's first point in front of a side is. */
        int reach(Canvas.Way way) {
            int[] in = spot(way, 0), to = door(way);
            return Math.abs(to[0] - in[0]) + Math.abs(to[1] - in[1]) - lateral(way);
        }

        private int lateral(Canvas.Way way) {
            return Math.abs(way.along() - (way.side().getAxis() == Direction.Axis.Z ? w : d) / 2);
        }

        /** Where on its walls a duct could come out: level with the grid, clear inside, and away from the doors. */
        List<Canvas.Way> mouths() {
            List<Canvas.Way> all = new ArrayList<>();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int length = side.getAxis() == Direction.Axis.Z ? w : d;
                for (int along = length / 2 % STEP; along < length - 2; along += STEP) {
                    int at = along;
                    if (at < 2 || ways.stream().anyMatch(w -> w.side() == side && Math.abs(w.along() - at) < 5) || vents.stream().anyMatch(w -> w.side() == side && w.along() == at)) continue;
                    int[] p = canvas.on(side, at, 0);
                    if (canvas.free(p[0], 0, p[1]) && canvas.free(p[0], 1, p[1])) all.add(new Canvas.Way(side, at));
                }
            }
            return all;
        }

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
    /** Whether the hallways are a maze: narrow, with a hallway wherever there is room for one, and holes through the walls between them. */
    private boolean maze;
    /** Half as wide as that is, in points of the grid, and how far out of the middle of a hallway its walls are. */
    private static final int MAZE = 9;
    private int half() { return maze ? 1 : 2; }
    /** The holes: from which point, and which way. And the ends of hallways that lead nowhere, and which way they came. */
    private final List<int[]> holes = new ArrayList<>(), ends = new ArrayList<>();
    /** Ducts through the rock, from room to room: where they run, and where one goes on to the east or the south. */
    private final boolean[][] duct = new boolean[SIZE][SIZE], ductEast = new boolean[SIZE][SIZE], ductSouth = new boolean[SIZE][SIZE];

    Floor(int depth, int y, int baseX, int baseZ, RandomSource random) {
        this.depth = depth; this.y = y; this.baseX = baseX; this.baseZ = baseZ; this.random = random;
    }

    // ---- rooms
    private boolean fits(Room room, List<Room> others) {
        if (Math.max(Math.abs(room.x) + room.halfX(), Math.abs(room.z) + room.halfZ()) > ((maze ? MAZE : REACH) - 1) * STEP) return false;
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
    boolean lay(Room first, @Nullable Room gate, @Nullable Room last, List<Room> others, boolean maze) {
        this.maze = maze;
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

        if (maze) return carve();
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
        for (int i = 0, made = 0; i < 120 && made < 6; i++) if (duct(false)) made++;
        for (Room room : rooms) if (room.name.equals("safe_room") && room.vents.isEmpty()) for (int i = 0; i < 20 && !duct(room, true); i++); // a back way out of there
        return true;
    }

    /** Fills everything between the rooms with one maze that has loops in it, so that there is always another way round, and not always a way out. */
    private boolean carve() {
        java.util.Set<Integer> doors = new java.util.HashSet<>();
        for (Room room : rooms) {
            boolean one = false;
            for (Canvas.Way way : room.ways) {
                int[] p = room.door(way);
                int i = cell(p[0]), j = cell(p[1]);
                if (one && room.kind != Kind.OPEN && room.kind != Kind.LANDING || !inMaze(i, j)) continue;
                room.used.add(way);
                doors.add(i * SIZE + j);
                one = true;
            }
            if (!one) return false;
        }
        int[] order = {0, 1, 2, 3};
        java.util.ArrayDeque<int[]> trail = new java.util.ArrayDeque<>();
        int start = doors.stream().min(Integer::compare).orElseThrow();
        trail.push(new int[] {start / SIZE, start % SIZE});
        net[start / SIZE][start % SIZE] = true;
        while (!trail.isEmpty()) {
            int[] at = trail.peek();
            shuffle(order);
            boolean on = false;
            for (int k : order) {
                Direction d = Direction.from2DDataValue(k);
                int i = at[0] + d.getStepX(), j = at[1] + d.getStepZ();
                if (!inMaze(i, j) || net[i][j]) continue;
                join(at[0], at[1], d);
                net[i][j] = true;
                trail.push(new int[] {i, j});
                on = true;
                break;
            }
            if (!on) trail.pop();
        }
        for (int door : doors) if (!net[door / SIZE][door % SIZE]) return false;
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) { // most dead ends go on after all
            if (!net[i][j] || joins(i, j) != 1 || doors.contains(i * SIZE + j)) continue;
            if (random.nextInt(10) < 7) {
                shuffle(order);
                Direction best = null;
                for (int k : order) {
                    Direction d = Direction.from2DDataValue(k);
                    int x = i + d.getStepX(), z = j + d.getStepZ();
                    if (inMaze(x, z) && net[x][z] && !leads(i, j, d) && (best == null || joins(x, z) == 1)) best = d;
                }
                if (best != null) { join(i, j, best); continue; }
            }
            for (Direction d : Direction.Plane.HORIZONTAL) if (leads(i, j, d)) ends.add(new int[] {i, j, d.get2DDataValue()});
        }
        ends.removeIf(e -> joins(e[0], e[1]) != 1); // another one was let through to it
        List<int[]> walls = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) for (Direction d : new Direction[] {Direction.EAST, Direction.SOUTH})
            if (net[i][j] && inMaze(i + d.getStepX(), j + d.getStepZ()) && net[i + d.getStepX()][j + d.getStepZ()] && !leads(i, j, d)) {
                int round = steps(i * SIZE + j, (i + d.getStepX()) * SIZE + j + d.getStepZ());
                if (round >= 5) walls.add(new int[] {i, j, d.get2DDataValue(), round});
            }
        java.util.Collections.shuffle(walls, new java.util.Random(random.nextLong()));
        for (int[] w : walls) { // those that save the most come first, but no two side by side
            if (holes.size() >= 26) break;
            if (holes.stream().noneMatch(h -> Math.abs(h[0] - w[0]) + Math.abs(h[1] - w[1]) < 2)) holes.add(w);
        }
        return net[cell(0)][cell(0)] || holes.size() >= 12;
    }

    private void shuffle(int[] all) {
        for (int i = all.length - 1; i > 0; i--) { int j = random.nextInt(i + 1), t = all[i]; all[i] = all[j]; all[j] = t; }
    }

    private boolean inMaze(int i, int j) { return Math.abs(i - REACH) <= MAZE && Math.abs(j - REACH) <= MAZE && open(i, j); }

    /** How many points of the grid it is from one to another on foot. */
    private int steps(int from, int to) {
        int[] far = new int[SIZE * SIZE];
        Arrays.fill(far, -1);
        far[from] = 0;
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>(List.of(from));
        while (!queue.isEmpty()) {
            int at = queue.poll();
            if (at == to) return far[at];
            for (Direction d : Direction.Plane.HORIZONTAL) if (leads(at / SIZE, at % SIZE, d)) {
                int next = at + d.getStepX() * SIZE + d.getStepZ();
                if (far[next] < 0) { far[next] = far[at] + 1; queue.add(next); }
            }
        }
        return 999;
    }

    /** What finds its way through here by heart: the points between two places of the plan, the nearest first, and the last of them right by the second. Empty if either is nowhere in particular. */
    List<BlockPos> route(BlockPos from, BlockPos to) {
        return route(from, to, List.of());
    }

    /** The same, by another way than past those places, if there is one that is not much longer. */
    List<BlockPos> route(BlockPos from, BlockPos to, List<BlockPos> not) {
        java.util.Set<Integer> dear = new java.util.HashSet<>();
        for (BlockPos at : not) dear.add(node(at));
        int a = node(from), b = node(to);
        if (a < 0 || b < 0) return List.of();
        int rock = SIZE * SIZE;
        int[] cost = new int[rock + rooms.size()], back = new int[cost.length];
        Arrays.fill(cost, Integer.MAX_VALUE);
        cost[b] = 0;
        back[b] = b;
        PriorityQueue<int[]> queue = new PriorityQueue<>((x, y) -> x[1] - y[1]);
        queue.add(new int[] {b, 0});
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            if (at[0] == a) break;
            if (at[1] > cost[at[0]]) continue;
            for (int[] next : next(at[0])) {
                int then = at[1] + next[1] + (dear.contains(next[0]) ? 3 * STEP : 0);
                if (then >= cost[next[0]]) continue;
                cost[next[0]] = then;
                back[next[0]] = at[0];
                queue.add(new int[] {next[0], then});
            }
        }
        if (cost[a] == Integer.MAX_VALUE) return List.of();
        List<BlockPos> all = new ArrayList<>();
        for (int at = a; ; at = back[at]) {
            all.add(at < rock ? new BlockPos(baseX + (at / SIZE - REACH) * STEP, y, baseZ + (at % SIZE - REACH) * STEP) : new BlockPos(baseX + rooms.get(at - rock).x, y, baseZ + rooms.get(at - rock).z));
            if (at == b) return all;
        }
    }

    /** The room or the point of the hallways that a place belongs to, or -1. */
    private int node(BlockPos at) {
        int x = at.getX() - baseX, z = at.getZ() - baseZ;
        for (int i = 0; i < rooms.size(); i++) if (Math.abs(x - rooms.get(i).x) <= rooms.get(i).halfX() + 2 && Math.abs(z - rooms.get(i).z) <= rooms.get(i).halfZ() + 2) return SIZE * SIZE + i;
        int i = Math.round(x / (float) STEP) + REACH, j = Math.round(z / (float) STEP) + REACH;
        return i >= 0 && j >= 0 && i < SIZE && j < SIZE && net[i][j] ? i * SIZE + j : -1;
    }

    /** The point in front of the door of the room with the elevator down. */
    @Nullable
    BlockPos wayDown() {
        for (Room room : rooms) if (room.kind == Kind.STAIRS && !room.used.isEmpty()) { int[] p = room.door(room.used.getFirst()); return new BlockPos(baseX + p[0], y, baseZ + p[1]); }
        return null;
    }

    /** The klaxons between two places, the nearest first, and how far it is from each to the second. */
    List<Horn> horns(BlockPos from, BlockPos to) {
        List<BlockPos> way = route(from, to);
        List<Horn> all = new ArrayList<>();
        for (int k = 0; k < way.size(); k++) {
            int node = node(way.get(k));
            Horn horn = node < 0 ? null : horns[node];
            if (horn != null) all.add(new Horn(horn.at(), horn.face(), horn.facing(), (way.size() - 1 - k) * STEP, Math.max(1.6f, horn.volume())));
        }
        return all;
    }

    /** A duct from a room that has a side to spare to another such room, for whoever would rather not use the hallway. */
    private boolean duct(boolean toHall) {
        return duct(rooms.get(random.nextInt(rooms.size())), toHall);
    }

    private boolean duct(Room from, boolean toHall) {
        if (from.kind != Kind.OPEN || from.canvas == null) return false;
        List<Canvas.Way> spare = from.mouths();
        if (spare.isEmpty()) return false;
        Canvas.Way way = spare.get(random.nextInt(spare.size()));
        int[] p = from.spot(way, -from.reach(way));
        if (Math.abs(p[0]) > REACH * STEP || Math.abs(p[1]) > REACH * STEP || p[0] % STEP != 0 || p[1] % STEP != 0) return false;
        int si = cell(p[0]), sj = cell(p[1]);
        if (!open(si, sj) || net[si][sj] || duct[si][sj]) return false;
        java.util.Map<Integer, Object[]> ends = new java.util.HashMap<>(); // where another room's spare side is
        for (Room room : rooms) if (room != from && room.kind == Kind.OPEN && room.canvas != null) for (Canvas.Way w : room.mouths()) {
            int[] q = room.spot(w, -room.reach(w));
            if (Math.abs(q[0]) > REACH * STEP || Math.abs(q[1]) > REACH * STEP || q[0] % STEP != 0 || q[1] % STEP != 0) continue;
            if (open(cell(q[0]), cell(q[1])) && !net[cell(q[0])][cell(q[1])]) ends.putIfAbsent(cell(q[0]) * SIZE + cell(q[1]), new Object[] {room, w});
        }
        int[] back = new int[SIZE * SIZE], far = new int[SIZE * SIZE];
        Arrays.fill(back, -1);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(si * SIZE + sj);
        back[si * SIZE + sj] = 4;
        while (!queue.isEmpty()) {
            int at = queue.poll(), i = at / SIZE, j = at % SIZE;
            Object[] end = at == si * SIZE + sj ? null : ends.get(at);
            boolean hall = toHall && net[i][j];
            if (end != null || hall) {
                if (end != null) ((Room) end[0]).vents.add((Canvas.Way) end[1]);
                from.vents.add(way);
                if (hall) ductEnds.add(new int[] {i, j, back[at]});
                while (back[at] != 4) {
                    Direction d = Direction.from2DDataValue(back[at]);
                    if (!net[i][j]) duct[i][j] = true;
                    i -= d.getStepX(); j -= d.getStepZ();
                    switch (d) {
                        case EAST -> ductEast[i][j] = true;
                        case WEST -> ductEast[i - 1][j] = true;
                        case SOUTH -> ductSouth[i][j] = true;
                        default -> ductSouth[i][j - 1] = true;
                    }
                    at = i * SIZE + j;
                }
                duct[si][sj] = true;
                return true;
            }
            if (far[at] >= (toHall ? 16 : 9)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int i2 = i + d.getStepX(), j2 = j + d.getStepZ(), to = i2 * SIZE + j2;
                if (!open(i2, j2) || duct[i2][j2] || back[to] >= 0 || net[i2][j2] && !toHall) continue;
                back[to] = d.get2DDataValue();
                far[to] = far[at] + 1;
                queue.add(to);
            }
        }
        return false;
    }

    /** Where a duct comes out into a hallway: the hallway's point, and which way the duct came. */
    private final List<int[]> ductEnds = new ArrayList<>();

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
            int h = half();
            mark(in, x - h, z - h, x + h, z + h, 1);
            if (east[i][j]) mark(in, x, z - h, x + STEP, z + h, 1);
            if (south[i][j]) mark(in, x - h, z, x + h, z + STEP, 1);
        }
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) { // no wider than whoever crawls through them
            int x = (i - REACH) * STEP, z = (j - REACH) * STEP;
            if (ductEast[i][j]) mark(in, x, z, x + STEP, z, 3);
            if (ductSouth[i][j]) mark(in, x, z, x, z + STEP, 3);
        }
        for (int[] h : holes) {
            Direction d = Direction.from2DDataValue(h[2]);
            int x = (h[0] - REACH) * STEP, z = (h[1] - REACH) * STEP;
            mark(in, x + d.getStepX() * 2, z + d.getStepZ() * 2, x + d.getStepX() * 6, z + d.getStepZ() * 6, 3);
        }
        for (Room room : rooms) for (Canvas.Way way : room.vents) {
            for (int off = 2; off <= room.reach(way); off++) {
                int[] p = room.spot(way, -off);
                mark(in, p[0], p[1], p[0], p[1], 3);
            }
        }
        for (Room room : rooms) for (Canvas.Way way : room.used) {
            Direction out = room.out(way), side = out.getClockWise();
            int half = out.getAxis() == Direction.Axis.X ? room.halfX() : room.halfZ();
            int[] p = room.door(way);
            int far = Math.abs(p[0] - room.x) + Math.abs(p[1] - room.z);
            for (int off = half + 2; off <= far; off++) for (int i = -half(); i <= half(); i++) {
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
            if (east[i][j] && !maze) c.lamp(x + STEP / 2, 3, z, Direction.EAST);
            if (south[i][j] && !maze) c.lamp(x, 3, z + STEP / 2, Direction.NORTH);
            if (!maze && joins(i, j) > 2 && random.nextInt(3) == 0) c.sign(random.nextInt(8), x, 2, z, Direction.NORTH);
        }
        for (Room room : rooms) for (Canvas.Way way : room.used) {
            Direction out = room.out(way), side = out.getClockWise();
            int half = out.getAxis() == Direction.Axis.X ? room.halfX() : room.halfZ(), off = half + 3;
            int x = room.x + MIDDLE + out.getStepX() * off, z = room.z + MIDDLE + out.getStepZ() * off;
            if (room.kind == Kind.HIDDEN) c.on(ModBlocks.VENT_COVER, x, 0, z, AttachFace.WALL, out);
            boolean behind = room.kind == Kind.GATE && way == room.ways.getFirst();
            if (maze && room.kind != Kind.HIDDEN && (room.kind == Kind.SHUT || room.kind == Kind.STAIRS)) { // no room beside the door for it: over in the wall of the hallway
                int px = x + out.getStepX() + side.getStepX(), pz = z + out.getStepZ() + side.getStepZ();
                c.on(ModBlocks.DOOR_TERMINAL, px, 1, pz, AttachFace.WALL, side.getOpposite());
                continue;
            }
            if (behind) c.data(x + side.getStepX() * 2, 1, z + side.getStepZ() * 2).putBoolean("Free", true);
            if (behind || room.kind == Kind.SHUT || room.kind == Kind.STAIRS) c.on(ModBlocks.DOOR_TERMINAL, x + side.getStepX() * 2, 1, z + side.getStepZ() * 2, AttachFace.WALL, out);
        }
        for (int[] at : ductEnds) { // a cover where a duct meets a hallway
            Direction came = Direction.from2DDataValue(at[2]);
            int x = at[0] * STEP + 4 - came.getStepX() * 2, z = at[1] * STEP + 4 - came.getStepZ() * 2;
            c.put(x, 0, z, Canvas.AIR);
            c.on(ModBlocks.VENT_COVER, x, 0, z, AttachFace.WALL, came);
        }
        for (int[] at : rubble) Halls.rubble(c, at[0] * STEP + 4, at[1] * STEP + 4, Direction.from2DDataValue(at[2]));
        if (maze) for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) if (net[i][j]) Halls.maze(c, i * STEP + 4, j * STEP + 4);
        for (int[] e : ends) Halls.end(c, e[0] * STEP + 4, e[1] * STEP + 4, Direction.from2DDataValue(e[2]));
        for (int i = 0; i < SIZE && !maze; i++) for (int j = 0; j < SIZE; j++) {
            if (east[i][j] && random.nextInt(5) > 0) Halls.dress(c, i * STEP + 8, j * STEP + 4, true, depth * 3 / (Underground.FLOORS - 1));
            if (south[i][j] && random.nextInt(5) > 0) Halls.dress(c, i * STEP + 4, j * STEP + 8, false, depth * 3 / (Underground.FLOORS - 1));
        }
        for (Room room : rooms) if (room.canvas != null) for (Canvas.Way way : java.util.stream.Stream.concat(room.ways.stream(), room.vents.stream()).toList()) {
            if (room.kind == Kind.GATE && way == room.ways.getFirst()) room.canvas.lock(way, "power+id_tag");
            if (room.vents.contains(way)) {
                int[] p = room.canvas.on(way.side(), way.along(), -1);
                room.canvas.put(p[0], 0, p[1], ModBlocks.VENT_DUCT);
                p = room.canvas.on(way.side(), way.along(), 0);
                if (room.canvas.free(p[0], 0, p[1])) room.canvas.on(ModBlocks.VENT_COVER, p[0], 0, p[1], AttachFace.WALL, way.side().getOpposite());
            } else if (!room.used.contains(way)) room.canvas.seal(room.look, way);
            else if (room.kind == Kind.HIDDEN) room.canvas.crawl(room.look, way);
            else if (room.kind == Kind.SHUT || room.kind == Kind.STAIRS) {
                int[] p = room.canvas.on(way.side(), way.along(), -1);
                room.canvas.door(ModBlocks.BLAST_DOOR, p[0], 0, p[1], way.side());
                room.canvas.terminal(way);
                String needs = room.kind == Kind.STAIRS ? Theme.of(depth).door : Theme.of(depth).vault;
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

    // ---- lockdowns
    /** Where a shutter may come down: the middle of its lowest row, in one of a few places, and which way out it is. */
    record Gate(List<BlockPos> middles, Direction out, int half, int high) {}
    /** The part of a floor round some place, all the ways out of it, and where in it the hallways meet. */
    record Section(List<Gate> gates, List<BlockPos> inside) {}

    /** What lies within so many blocks on foot. Null if there is nothing to seal there: on the stairs, in a vault, or in a hole that is only crawled into. */
    @Nullable
    Section section(BlockPos from, int reach) {
        int x = from.getX() - baseX, z = from.getZ() - baseZ, rock = SIZE * SIZE;
        int[] cost = new int[rock + rooms.size()];
        Arrays.fill(cost, Integer.MAX_VALUE);
        record At(int node, int cost) {}
        PriorityQueue<At> queue = new PriorityQueue<>((a, b) -> a.cost - b.cost);
        for (int i = 0; i < rooms.size(); i++) {
            Room room = rooms.get(i);
            if (Math.abs(x - room.x) > room.halfX() + 2 || Math.abs(z - room.z) > room.halfZ() + 2) continue;
            if (!walkIn(room)) return null;
            queue.add(new At(rock + i, 0));
        }
        if (queue.isEmpty()) {
            int i = Math.round(x / (float) STEP) + REACH, j = Math.round(z / (float) STEP) + REACH;
            if (i < 0 || j < 0 || i >= SIZE || j >= SIZE || !net[i][j]) return null;
            queue.add(new At(i * SIZE + j, 0));
        }
        cost[queue.peek().node] = 0;
        while (!queue.isEmpty()) {
            At at = queue.poll();
            if (at.cost > cost[at.node]) continue;
            for (int[] next : next(at.node)) {
                int c = at.cost + next[1];
                if (c > reach || c >= cost[next[0]]) continue;
                cost[next[0]] = c;
                queue.add(new At(next[0], c));
            }
        }
        List<Gate> gates = new ArrayList<>();
        List<BlockPos> inside = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) if (net[i][j] && cost[i * SIZE + j] < Integer.MAX_VALUE) {
            BlockPos middle = new BlockPos(baseX + (i - REACH) * STEP, y, baseZ + (j - REACH) * STEP);
            inside.add(middle);
            for (Direction d : Direction.Plane.HORIZONTAL) if (leads(i, j, d) && cost[(i + d.getStepX()) * SIZE + j + d.getStepZ()] == Integer.MAX_VALUE)
                gates.add(new Gate(List.of(middle.relative(d, 3), middle.relative(d, 5)), d, Halls.WIDE / 2, Halls.HIGH));
        }
        for (int i = 0; i < rooms.size(); i++) for (Canvas.Way way : ways(rooms.get(i))) {
            Room room = rooms.get(i);
            int[] p = room.door(way);
            boolean in = cost[rock + i] < Integer.MAX_VALUE;
            if (in == cost[cell(p[0]) * SIZE + cell(p[1])] < Integer.MAX_VALUE) continue;
            Direction out = room.out(way);
            BlockPos middle = new BlockPos(baseX + room.x, y, baseZ + room.z).relative(out, (out.getAxis() == Direction.Axis.X ? room.halfX() : room.halfZ()) + 2);
            gates.add(new Gate(List.of(middle), in ? out : out.getOpposite(), 1, 3));
        }
        return new Section(gates, inside);
    }

    /** Not those with a blast door, nor those that are crawled into. */
    private static boolean walkIn(Room room) {
        return room.kind == Kind.OPEN || room.kind == Kind.LANDING || room.kind == Kind.GATE;
    }

    /** The doors of a room that lead into the hallways without anything in them. */
    private List<Canvas.Way> ways(Room room) {
        return walkIn(room) ? room.used.stream().filter(way -> room.kind != Kind.GATE || way != room.ways.getFirst()).toList() : List.of();
    }

    /** Where someone gets to from a crossing or a room, and how far it is. */
    private List<int[]> next(int node) {
        List<int[]> all = new ArrayList<>();
        int rock = SIZE * SIZE;
        if (node >= rock) {
            Room room = rooms.get(node - rock);
            for (Canvas.Way way : ways(room)) { int[] p = room.door(way); all.add(new int[] {cell(p[0]) * SIZE + cell(p[1]), Math.max(room.halfX(), room.halfZ()) + 4}); }
            return all;
        }
        int i = node / SIZE, j = node % SIZE;
        for (Direction d : Direction.Plane.HORIZONTAL) if (leads(i, j, d)) all.add(new int[] {(i + d.getStepX()) * SIZE + j + d.getStepZ(), STEP});
        for (int r = 0; r < rooms.size(); r++) for (Canvas.Way way : ways(rooms.get(r))) { int[] p = rooms.get(r).door(way); if (cell(p[0]) == i && cell(p[1]) == j) all.add(new int[] {rock + r, Math.max(rooms.get(r).halfX(), rooms.get(r).halfZ()) + 4}); }
        return all;
    }

    // ---- the way out
    /** A klaxon: where it hangs in the plan, which way it looks, how far it is from there to the lift on foot, and how loud it is, 0 for one that only flashes. */
    record Horn(BlockPos at, AttachFace face, Direction facing, int far, float volume) {}
    /** For every crossing, and after those for every room: how far it is to the lift, where they go next, and what hangs there. */
    private int[] far, after;
    private Horn[] horns;

    private void lead() {
        int rock = SIZE * SIZE, many = rock + rooms.size();
        int[] cost = new int[many], then = new int[many];
        Arrays.fill(cost, Integer.MAX_VALUE);
        Arrays.fill(then, -1);
        record At(int node, int cost) {}
        PriorityQueue<At> queue = new PriorityQueue<>((a, b) -> a.cost != b.cost ? a.cost - b.cost : a.node - b.node);
        for (int i = 0; i < rooms.size(); i++) if (rooms.get(i).kind == Kind.LANDING) { cost[rock + i] = 0; queue.add(new At(rock + i, 0)); }
        while (!queue.isEmpty()) {
            At at = queue.poll();
            if (at.cost > cost[at.node]) continue;
            for (int[] next : next(at.node)) {
                int c = at.cost + next[1];
                if (c >= cost[next[0]]) continue;
                cost[next[0]] = c;
                then[next[0]] = at.node;
                queue.add(new At(next[0], c));
            }
        }
        far = cost;
        after = then;
        horns = new Horn[many];
    }

    /** Hangs the klaxons, once everything else is in its place: one at every point of the hallways and one over every door. On a straight stretch only every second one sounds. */
    void hang() {
        lead();
        int rock = SIZE * SIZE;
        for (int node = 0; node < rock; node++) if (after[node] >= 0) {
            int i = node / SIZE, j = node % SIZE;
            Direction way = null;
            if (after[node] < rock) way = Direction.fromDelta(after[node] / SIZE - i, 0, after[node] % SIZE - j);
            else for (Canvas.Way w : ways(rooms.get(after[node] - rock))) {
                int[] p = rooms.get(after[node] - rock).door(w);
                if (cell(p[0]) == i && cell(p[1]) == j) way = rooms.get(after[node] - rock).out(w).getOpposite();
            }
            if (way == null) continue;
            boolean straight = after[node] < rock && joins(i, j) == 2 && leads(i, j, way) && leads(i, j, way.getOpposite());
            int x = i * STEP + 4, z = j * STEP + 4;
            for (int off : new int[] {2, 1, 3}) if (hang(halls, x + way.getStepX() * off, z + way.getStepZ() * off, AttachFace.CEILING, way.getOpposite())) {
                horns[node] = new Horn(new BlockPos(baseX - MIDDLE + x + way.getStepX() * off, y + 3, baseZ - MIDDLE + z + way.getStepZ() * off), AttachFace.CEILING, way.getOpposite(), far[node], !straight || (i + j) % 2 == 0 ? 2.2f : 0);
                break;
            }
        }
        for (Piece piece : pieces()) {
            Room room = piece.room();
            if (room == null || after[rock + rooms.indexOf(room)] < 0) continue;
            int node = rock + rooms.indexOf(room);
            for (Canvas.Way w : ways(room)) {
                int[] p = room.door(w);
                if (cell(p[0]) * SIZE + cell(p[1]) != after[node]) continue;
                for (int off = 0; off < 3 && horns[node] == null; off++) { // over the door, or where a lamp is in the way there, under the ceiling in front of it
                    int[] in = room.canvas.on(w.side(), w.along(), off);
                    AttachFace face = off == 0 ? AttachFace.WALL : AttachFace.CEILING;
                    if (off > 0 && (room.canvas.at(in[0], 4, in[1]) == null || room.canvas.at(in[0], 4, in[1]).isAir()) || !hang(room.canvas, in[0], in[1], face, w.side().getOpposite())) continue;
                    horns[node] = new Horn(piece.at(new BlockPos(in[0], 3, in[1])), face, room.out(w).getOpposite(), far[node], Math.max(2.2f, Math.max(room.halfX(), room.halfZ()) / 9f));
                }
                break;
            }
        }
    }

    private static boolean hang(Canvas c, int x, int z, AttachFace face, Direction facing) {
        BlockState there = c.at(x, 3, z);
        if (there == null || !Klaxons.gives(there)) return false;
        boolean water = there.is(Blocks.WATER);
        c.put(x, 3, z, Klaxons.state(face, facing).setValue(com.halcyon.deco.Wet.IN, water));
        return true;
    }

    int horns() {
        return (int) Arrays.stream(horns).filter(java.util.Objects::nonNull).count();
    }

    /** How many places there are where one belongs and none fits. */
    int bare() {
        int n = 0;
        for (int i = 0; i < horns.length; i++) if (after[i] >= 0 && horns[i] == null) n++;
        return n;
    }

    /** The klaxons between some place and the lift, the nearest first. */
    List<Horn> wayOut(BlockPos from) {
        int x = from.getX() - baseX, z = from.getZ() - baseZ, rock = SIZE * SIZE, node = -1;
        for (int i = 0; i < rooms.size(); i++) {
            Room room = rooms.get(i);
            if (Math.abs(x - room.x) <= room.halfX() + 2 && Math.abs(z - room.z) <= room.halfZ() + 2 && far[rock + i] < Integer.MAX_VALUE) node = rock + i;
        }
        if (node < 0) { // in a hallway, or behind a door that is not simply walked through
            double best = Double.MAX_VALUE;
            for (int i = 0; i < rock; i++) if (far[i] < Integer.MAX_VALUE) {
                double d = Math.hypot((i / SIZE - REACH) * STEP - x, (i % SIZE - REACH) * STEP - z);
                if (d < best) { best = d; node = i; }
            }
        }
        List<Horn> all = new ArrayList<>();
        for (; node >= 0; node = after[node]) if (horns[node] != null) all.add(horns[node]);
        return all;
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

    /** The middle of a piece of hallway between two crossings, on its floor, and which way it runs. */
    record Stretch(BlockPos middle, boolean alongX) {}

    List<Stretch> stretches() {
        List<Stretch> all = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) for (int j = 0; j < SIZE; j++) {
            if (east[i][j]) all.add(new Stretch(new BlockPos(baseX + (i - REACH) * STEP + STEP / 2, y, baseZ + (j - REACH) * STEP), true));
            if (south[i][j]) all.add(new Stretch(new BlockPos(baseX + (i - REACH) * STEP, y, baseZ + (j - REACH) * STEP + STEP / 2), false));
        }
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
