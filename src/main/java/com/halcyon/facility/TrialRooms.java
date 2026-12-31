package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.SlidingDoor;
import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * Where the elevator arrives on the floor of the trials, and everything that has to be gone through before anybody gets any further: one piece, with
 * rock between its rooms. North is up:
 * <pre>
 *        [ car ]
 *  glass|chamber|--------.
 *  [ washroom ]          |
 *  [ the toll ]  [ hall ] [lockers]--> the rest of the floor
 * </pre>
 * It is never turned, so a place in it is always as far from its corner. The rules are in Trials.
 */
final class TrialRooms {
    private TrialRooms() {}

    /** A room by its corners, both inside. */
    record Box(int x0, int z0, int x1, int z1) {
        boolean holds(double x, double z) { return x >= x0 && x < x1 + 1 && z >= z0 && z < z1 + 1; }
    }

    static final Box CHAMBER = new Box(18, 12, 30, 21), BOOTH = new Box(12, 14, 16, 19), CORRIDOR = new Box(32, 16, 43, 18), DOWN = new Box(41, 19, 43, 23),
            WAKE = new Box(2, 24, 14, 37), TOLL = new Box(2, 41, 14, 49), WARD = new Box(18, 27, 33, 42), HALL = new Box(18, 43, 47, 63), LOCKERS = new Box(37, 25, 48, 39);
    /** The passages between them, which count for the room behind. */
    static final Box TO_TOLL = new Box(7, 38, 9, 40), TO_HALL = new Box(15, 45, 17, 47), TO_LOCKERS = new Box(41, 40, 43, 42);
    static final int W = 49, D = 65, CAR_X = 24, CAR_Z = 8;

    private static final Canvas.Look TILED = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, null, ModBlocks.TILES, ModBlocks.GRIMY_TILES, ModBlocks.CEILING, .22f),
            FOUL = new Canvas.Look(ModBlocks.GRIMY_TILES, ModBlocks.TILES, null, ModBlocks.GRIMY_TILES, ModBlocks.BLOODY_TILES, ModBlocks.STAINED_CONCRETE, .5f),
            DARK = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.RUSTED_PLATING, null, ModBlocks.STAINED_CONCRETE, ModBlocks.BLOODY_FLOOR, ModBlocks.STAINED_CONCRETE, .5f),
            STORE = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.HAZARD_CONCRETE, ModBlocks.FLOOR, ModBlocks.BLOODY_FLOOR, ModBlocks.CEILING, .15f);

    /** Cut out of the rock: walls only where there is nothing yet, so that what touches runs into each other. */
    private static void room(Canvas c, Canvas.Look look, Box b, int high) {
        for (int x = b.x0 - 1; x <= b.x1 + 1; x++) for (int z = b.z0 - 1; z <= b.z1 + 1; z++) for (int y = -1; y <= high; y++) {
            boolean in = x >= b.x0 && x <= b.x1 && z >= b.z0 && z <= b.z1 && y >= 0 && y < high;
            if (in) c.put(x, y, z, Canvas.AIR);
            else if (c.at(x, y, z) != null && !(y == -1 || y == high)) continue;
            else if (y == -1) { if (c.at(x, y, z) == null || x >= b.x0 && x <= b.x1 && z >= b.z0 && z <= b.z1) c.floor(look, x, z); }
            else if (y == high) { if (c.at(x, y, z) == null || x >= b.x0 && x <= b.x1 && z >= b.z0 && z <= b.z1) c.put(x, y, z, look.ceiling()); }
            else c.wall(look, x, y, z);
        }
    }

    /** A blast door by its middle, that somebody has to do something for. */
    private static void door(Canvas c, int x, int z, Direction facing, String needs) {
        for (int i = -2; i <= 2; i++) for (int y = 0; y <= 3; y++) {
            int px = x + facing.getClockWise().getStepX() * i, pz = z + facing.getClockWise().getStepZ() * i;
            c.put(px, y, pz, Math.abs(i) == 2 || y == 3 ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
            if (y == 0) c.put(px, -1, pz, ModBlocks.PLATING);
        }
        c.door(ModBlocks.BLAST_DOOR, x, 0, z, facing);
        for (int i = -1; i <= 1; i++) {
            int px = x + facing.getClockWise().getStepX() * i, pz = z + facing.getClockWise().getStepZ() * i;
            if (c.at(px, 0, pz).getBlock() instanceof SlidingDoor d && d.newBlockEntity(BlockPos.ZERO, c.at(px, 0, pz)) != null) c.data(px, 0, pz).putString("Needs", needs);
        }
    }

    private static void light(Canvas c, java.util.function.Supplier<? extends Block> lamp, int x, int y, int z, Direction along) {
        if (c.free(x, y, z)) c.on(lamp, x, y, z, AttachFace.CEILING, along);
    }

    private static void mark(Canvas c, String kind, int x, int y, int z) {
        c.marks.add(new Canvas.Mark(kind, new BlockPos(x, y, z)));
    }

    static Canvas all(RandomSource r) {
        Canvas c = new Canvas(W, 7, D, 1, r);
        c.ways.add(new Canvas.Way(EAST, D / 2));
        room(c, TILED, CHAMBER, 5);
        car(c);
        room(c, DARK, BOOTH, 4);
        room(c, STORE, CORRIDOR, 4);
        room(c, STORE, DOWN, 4);
        room(c, FOUL, WAKE, 4);
        room(c, FOUL, TOLL, 4);
        room(c, DARK, HALL, 5);
        room(c, DARK, WARD, 5);
        room(c, STORE, LOCKERS, 4);
        room(c, DARK, TO_TOLL, 3);
        room(c, DARK, TO_HALL, 3);
        room(c, DARK, TO_LOCKERS, 3);
        for (int x = 41; x <= 43; x++) for (int y = 0; y < 3; y++) c.put(x, y, 24, Canvas.AIR);
        door(c, 31, 17, EAST, "task");
        door(c, 8, 39, SOUTH, "trial1");
        door(c, 16, 46, EAST, "trial2");
        door(c, 42, 41, NORTH, "trial3");
        door(c, W, D / 2, EAST, "task");
        chamber(c);
        wake(c, r);
        toll(c);
        hall(c, r);
        lockers(c, r);
        for (int x = 33; x < 41; x += 3) light(c, ModBlocks.FLUORESCENT_LIGHT, x, 3, 17, EAST);
        light(c, ModBlocks.FLICKERING_LIGHT, 42, 3, 19, NORTH);
        return c;
    }

    /** The shaft: lift/Lifts hangs the car and its doors in it, to the south. */
    private static void car(Canvas c) {
        for (int x = CAR_X - 3; x <= CAR_X + 3; x++) for (int z = CAR_Z - 3; z <= CAR_Z + 3; z++) {
            boolean shell = Math.abs(x - CAR_X) == 3 || Math.abs(z - CAR_Z) == 3;
            for (int y = 0; y < 7; y++) c.put(x, y, z, shell || y >= 4 ? y == 1 && shell ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
            c.floor(Looks.LIVING, x, z);
            c.put(x, 7, z, ModBlocks.PLATING);
        }
        c.on(ModBlocks.FLUORESCENT_LIGHT, CAR_X, 3, CAR_Z + 4, AttachFace.WALL, SOUTH);
        mark(c, "elevator", CAR_X, 0, CAR_Z + 4);
    }

    /** White tiles, chairs, and a pane. */
    private static void chamber(Canvas c) {
        for (int z = BOOTH.z0; z <= BOOTH.z1; z++) for (int y = 0; y < 4; y++) c.put(17, y, z, y == 1 || y == 2 ? Blocks.GRAY_STAINED_GLASS.defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState());
        mark(c, "glass", 14, 0, 16);
        c.prop(ModBlocks.CONTROL_CONSOLE, 12, 0, 14, EAST);
        c.prop(ModBlocks.LAB_MONITOR, 12, 0, 19, EAST);
        light(c, ModBlocks.FLICKERING_LIGHT, 15, 3, 18, NORTH);
        for (int x = 19; x <= 29; x += 2) if (Math.abs(x - 24) > 1) c.put(x, 0, 21, Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState());
        for (int[] at : VENTS) c.on(ModBlocks.VENT_COVER, at[0], 3, at[1], AttachFace.WALL, at[1] == 21 ? NORTH : SOUTH);
        for (int x : new int[] {20, 24, 28}) light(c, ModBlocks.FLUORESCENT_LIGHT, x, 4, 17, EAST);
        for (int x = 18; x <= 30; x++) if (c.free(x, 4, 20)) c.put(x, 4, 20, ModBlocks.STEEL_PIPE);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 14, 18, 0, 13, 30, 2, 21);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 16, 28, 0, 14, 30, 2, 20);
    }

    /** Where the gas comes out, as x and z. */
    static final int[][] VENTS = {{19, 21}, {23, 21}, {27, 21}, {19, 12}, {29, 12}};

    /** Where people wake up, and which way they look: against the two long walls of the washroom. */
    static final int[][] BEDS = {{2, 26, 1}, {14, 34, -1}, {2, 35, 1}, {14, 26, -1}, {2, 31, 1}, {14, 30, -1}};

    /** A washroom nobody has cleaned, and those who were here before. */
    private static void wake(Canvas c, RandomSource r) {
        for (int x : new int[] {4, 6, 10, 12}) c.put(x, 0, 24, Blocks.CAULDRON.defaultBlockState());
        for (int[] bed : BEDS) c.prop(ModBlocks.SHACKLES, bed[0], 1, bed[1], bed[2] > 0 ? EAST : WEST);
        c.pipe(ModBlocks.RUSTED_PIPE, 2, 3, 24, 14, 3, 24);
        int[][] at = {{5, 28}, {8, 32}, {11, 28}, {5, 33}, {11, 35}, {8, 26}};
        for (int[] p : at) {
            mark(c, "cadaver", p[0], 0, p[1]);
            c.grow(ModBlocks.BLOOD_SPLATTER, 12, p[0], p[1], 1.2);
        }
        light(c, ModBlocks.FLUORESCENT_LIGHT, 8, 3, 29, NORTH);
        light(c, ModBlocks.FLICKERING_LIGHT, 5, 3, 34, NORTH);
        light(c, ModBlocks.FLICKERING_LIGHT, 11, 3, 25, NORTH);
        c.on(ModBlocks.ALARM_LIGHT, 11, 2, 37, AttachFace.WALL, NORTH);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 30, 2, 0, 24, 14, 2, 37);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 24, 2, 0, 24, 14, 2, 37);
    }

    /** One thing on the wall, and a door that waits for it. */
    private static void toll(Canvas c) {
        mark(c, "tithe", 8, 0, 49);
        for (int x : new int[] {7, 8, 9}) c.put(x, -1, 48, ModBlocks.BLOODY_DRAIN);
        for (int x : new int[] {3, 13}) c.tall(ModBlocks.HANGING_BODY_BAG, x, 2, 48, NORTH);
        c.pipe(ModBlocks.RUSTED_PIPE, 10, 3, 49, 14, 3, 49);
        c.prop(ModBlocks.GUT_PILE, 11, 0, 49, NORTH);
        c.prop(ModBlocks.BONE_PILE, 4, 0, 49, NORTH);
        c.prop(ModBlocks.GAS_CYLINDERS, 2, 0, 41, SOUTH);
        light(c, ModBlocks.FLUORESCENT_LIGHT, 8, 3, 46, EAST);
        light(c, ModBlocks.FLICKERING_LIGHT, 13, 3, 43, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 8, 48, 2);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 18, 6, 0, 48, 10, 2, 49);
    }

    /** A ward in the dark, cut up by low walls, with somewhere to hide at every turn. */
    private static void hall(Canvas c, RandomSource r) {
        int[][] walls = {{18, 52, 22, 52}, {23, 43, 23, 48}, {26, 47, 32, 47}, {27, 52, 27, 59}, {22, 56, 24, 56}, {32, 51, 32, 57}, {35, 43, 35, 50}, {36, 54, 42, 54}, {33, 60, 38, 60}, {43, 57, 43, 63},
                {21, 36, 28, 36}, {28, 30, 28, 36}, {22, 31, 22, 36}, {31, 39, 33, 39}, {21, 40, 25, 40}};
        for (int[] w : walls) for (int x = w[0]; x <= w[2]; x++) for (int z = w[1]; z <= w[3]; z++) for (int y = 0; y < 5; y++)
            c.put(x, y, z, y > 2 ? r.nextInt(4) == 0 ? Canvas.AIR : ModBlocks.CELL_BARS.get().defaultBlockState() : (r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.STAINED_CONCRETE).get().defaultBlockState());
        Object[][] boxes = {{18, 51, EAST}, {24, 43, SOUTH}, {28, 55, EAST}, {31, 53, WEST}, {36, 55, SOUTH}, {47, 52, WEST}, {42, 62, WEST}, {34, 48, WEST}, {22, 37, SOUTH}, {27, 33, WEST}, {33, 29, WEST}, {18, 38, EAST}, {18, 60, EAST}, {29, 63, NORTH}};
        for (Object[] b : boxes) c.tall(ModBlocks.LOCKER, (int) b[0], 0, (int) b[1], (Direction) b[2]);
        int[][] tables = {{20, 45}, {29, 50}, {25, 62}, {40, 57}, {45, 60}, {25, 33}, {30, 41}, {20, 29}, {39, 51}, {35, 62}};
        for (int[] t : tables) {
            c.flat(ModBlocks.OPERATING_TABLE, t[0], 0, t[1], WEST);
            mark(c, "patient", t[0], 0, t[1]);
            c.grow(ModBlocks.BLOOD_SPLATTER, 14, t[0], t[1], 1.4);
        }
        mark(c, "scale", 38, 0, 43);
        mark(c, "proctor", 25, 0, 30);
        mark(c, "proctor", 45, 0, 58);
        mark(c, "proctor", 20, 0, 61);
        for (int[] at : new int[][] {{29, 45}, {21, 58}, {37, 52}, {46, 55}, {31, 33}, {26, 39}, {40, 61}}) if (c.free(at[0], 3, at[1])) c.tall(ModBlocks.HANGING_BODY_BAG, at[0], 3, at[1], NORTH);
        for (int[] at : new int[][] {{19, 47}, {30, 57}, {45, 47}, {24, 28}}) c.tall(ModBlocks.IV_STAND, at[0], 0, at[1], SOUTH);
        for (int[] at : new int[][] {{25, 49}, {41, 63}, {19, 34}, {47, 61}, {34, 53}}) c.prop(r.nextBoolean() ? ModBlocks.GUT_PILE : ModBlocks.BONE_PILE, at[0], 0, at[1], SOUTH);
        for (int[] at : new int[][] {{20, 49}, {30, 45}, {24, 59}, {37, 57}, {45, 50}, {30, 32}, {20, 38}, {36, 62}}) light(c, r.nextInt(4) == 0 ? ModBlocks.BROKEN_LIGHT : ModBlocks.FLICKERING_LIGHT, at[0], 4, at[1], EAST);
        for (int[] t : tables) light(c, r.nextInt(3) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, t[0] + 1, 4, t[1], EAST); // they have nothing to see by any more, and it works here
        c.on(ModBlocks.ALARM_LIGHT, 40, 2, 43, AttachFace.WALL, SOUTH);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 50, 18, 0, 27, 47, 2, 63);
    }

    /** What was taken off people, each in a locker of its own. */
    private static void lockers(Canvas c, RandomSource r) {
        for (int z = 26; z <= 38; z++) c.tall(ModBlocks.LOCKER, 37, 0, z, EAST);
        for (int x = 45; x <= 47; x++) c.tall(ModBlocks.LOCKER, x, 0, 39, NORTH);
        c.prop(ModBlocks.CARDBOARD_BOXES, 47, 0, 26, WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 48, 0, 36, WEST);
        c.prop(ModBlocks.TRASH_BAGS, 48, 0, 27, WEST);
        c.prop(ModBlocks.FILING_CABINET, 48, 0, 37, WEST);
        for (int z : new int[] {28, 32, 36}) light(c, ModBlocks.FLUORESCENT_LIGHT, 42, 3, z, NORTH);
    }
}
