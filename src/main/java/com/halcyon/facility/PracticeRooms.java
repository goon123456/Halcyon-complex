package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Lamp;
import com.halcyon.deco.Pair;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.SpecimenTank;
import com.halcyon.facility.TrialRooms.Box;
import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * The floor of whoever plays the surgeon, see lift/Practice. The canvas begins right in front of the lift's doors and runs south from them:
 * <pre>
 *              [ admissions ]
 *  [ ============ hallway ============ ]
 *  [watchers] [      theatre     ] [watchers]
 *  [ ============ hallway ============ ]
 *  [cell][cell][cell][cell]  [study] [cold store]
 * </pre>
 */
public final class PracticeRooms {
    /** Which column of the canvas is the middle of the lift's doors. */
    public static final int MIDDLE = 22;
    public static final int W = 45, D = 56;
    private static final int HIGH = 7;
    private static final Box ADMISSIONS = new Box(14, 0, 30, 9), FRONT = new Box(2, 12, 42, 14), THEATRE = new Box(12, 17, 32, 37), LEFT = new Box(6, 19, 10, 35), RIGHT = new Box(34, 19, 38, 35),
            BACK = new Box(2, 40, 42, 42), STUDY = new Box(25, 45, 35, 54), COLD = new Box(38, 45, 42, 54);
    /** The first column of each cell. They are four wide, and five deep. */
    private static final int[] CELLS = {2, 7, 12, 17};
    private static final int CELL_Z = 44, CELL_END = 48;
    /** In the study: the crate with what the surgeon needs, and where they stand when they come by themselves. */
    public static final BlockPos CRATE = new BlockPos(25, 0, 49), OWN = new BlockPos(30, 0, 48);

    /** The gate between the lift and everything else, as the first block of the middle of it, and how far the small room before the lift goes. */
    public static final int GATE = 3;

    private PracticeRooms() {}

    public static Canvas draw() {
        Canvas c = new Canvas(W, HIGH, D, 1, RandomSource.create(8271));
        TrialRooms.room(c, Looks.WARD, ADMISSIONS, 4);
        TrialRooms.room(c, Looks.SURGERY, FRONT, 4);
        TrialRooms.room(c, Looks.LAB, THEATRE, HIGH);
        TrialRooms.room(c, Looks.WORKS, LEFT, 4);
        TrialRooms.room(c, Looks.WORKS, RIGHT, 4);
        TrialRooms.room(c, Looks.SURGERY, BACK, 4);
        for (int x : CELLS) TrialRooms.room(c, Looks.CELL, new Box(x, CELL_Z, x + 3, CELL_END), 4);
        TrialRooms.room(c, Looks.ARCHIVE, STUDY, 4);
        TrialRooms.room(c, Looks.COLD, COLD, 4);
        for (Box way : new Box[] {new Box(21, 10, 23, 11), new Box(21, 15, 23, 16), new Box(21, 38, 23, 39), new Box(7, 15, 9, 18), new Box(7, 36, 9, 39), new Box(35, 15, 37, 18), new Box(35, 36, 37, 39), new Box(29, 43, 31, 44), new Box(39, 43, 41, 44)})
            TrialRooms.room(c, Looks.SURGERY, way, 3);
        for (int x = MIDDLE - 3; x <= MIDDLE + 3; x++) for (int y = -1; y <= 4; y++) c.put(x, y, -1, (BlockState) null); // here stands the front of the car
        admissions(c);
        hallways(c);
        theatre(c);
        watchers(c);
        cells(c);
        study(c);
        cold(c);
        return c;
    }

    private static void light(Canvas c, int x, int y, int z, Direction along) { TrialRooms.light(c, ModBlocks.FLUORESCENT_LIGHT, x, y, z, along); }
    private static void dying(Canvas c, int x, int y, int z, Direction along) { TrialRooms.light(c, ModBlocks.FLICKERING_LIGHT, x, y, z, along); }

    private static void tank(Canvas c, int x, int z, Direction facing, int content) {
        for (int i = 0; i < 2; i++) c.put(x, i, z, Canvas.facing(ModBlocks.SPECIMEN_TANK, facing).setValue(Pair.CELL, i).setValue(SpecimenTank.CONTENT, content));
    }

    /** They were told to take a seat. */
    private static void admissions(Canvas c) {
        // the way out is shut behind whoever comes in, see lift/Practice
        for (int x = 14; x <= 30; x++) {
            boolean bars = x >= 15 && x <= 18 || x >= 26 && x <= 29;
            for (int y = 0; y < 4; y++) c.put(x, y, GATE, bars && y < 3 ? ModBlocks.CELL_BARS : ModBlocks.PLATING);
            c.put(x, -1, GATE, ModBlocks.PLATING);
        }
        TrialRooms.door(c, MIDDLE, GATE, NORTH, "exit");
        c.on(ModBlocks.DOOR_TERMINAL, 25, 1, GATE + 1, AttachFace.WALL, SOUTH);
        for (int x : new int[] {15, 16, 17}) for (int z : new int[] {5, 8}) c.prop(ModBlocks.LIFT_SEAT, x, 0, z, z == 5 ? SOUTH : NORTH);
        for (int z = 4; z <= 7; z++) c.prop(ModBlocks.LIFT_SEAT, 30, 0, z, WEST);
        for (int x = 25; x <= 28; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 8, NORTH); // the desk, and nobody at it
        c.prop(ModBlocks.LAB_MONITOR, 26, 1, 8, SOUTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 28, 1, 8, NORTH);
        c.prop(ModBlocks.FILING_CABINET, 26, 0, 9, NORTH);
        c.prop(ModBlocks.FILING_CABINET, 27, 0, 9, NORTH);
        c.flat(ModBlocks.GURNEY, 19, 0, 7, NORTH);
        c.tall(ModBlocks.IV_STAND, 18, 0, 9, NORTH);
        c.sign(2, 20, 2, 9, NORTH);
        c.sign(2, 24, 2, 9, NORTH);
        light(c, 22, 3, 1, EAST);
        light(c, 19, 3, 6, EAST);
        dying(c, 27, 3, 6, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 24, 20, 8, 1.6);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 22, 8, 1.2);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 26, 19, 0, 4, 26, 2, 4); // all of it where they wanted back in
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 30, 14, 0, 2, 17, 2, 8);
    }

    private static void hallways(Canvas c) {
        for (int x = 5; x <= 41; x += 6) {
            if (x % 4 == 1) light(c, x, 3, 13, EAST); else dying(c, x, 3, 13, EAST);
            if (x % 4 == 1) dying(c, x, 3, 41, EAST); else light(c, x, 3, 41, EAST);
        }
        for (int x : new int[] {12, 15, 29, 32}) c.flat(ModBlocks.GURNEY, x, 0, 12, WEST);
        for (int x : new int[] {17, 26}) c.tall(ModBlocks.IV_STAND, x, 0, 12, SOUTH);
        c.flat(ModBlocks.BODY_BAG, 3, 0, 12, WEST);
        c.flat(ModBlocks.BODY_BAG, 3, 0, 14, WEST);
        for (int z = 12; z <= 14; z++) c.prop(ModBlocks.TRASH_BAGS, 42, 0, z, WEST);
        for (int x : new int[] {13, 16, 28}) c.tall(ModBlocks.METAL_SHELF, x, 0, 40, SOUTH);
        for (int x : new int[] {12, 24, 33}) c.tall(ModBlocks.HANGING_BODY_BAG, x, 2, x == 24 ? 42 : 40, NORTH);
        c.sign(2, 20, 2, 14, NORTH);
        c.sign(2, 24, 2, 14, NORTH);
        for (int z = 12; z <= 42; z += 28) for (int x = 6; x <= 40; x += 8) c.grow(ModBlocks.BLOOD_SPLATTER, 14, x, z + 1, 2);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 40, 2, 0, 12, 42, 2, 14);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 40, 2, 0, 40, 42, 2, 42);
    }

    /** Somewhere to cut, with what is needed beside it: the table's head is to the north. */
    private static void table(Canvas c, int x, int z, int side) {
        c.flat(ModBlocks.OPERATING_TABLE, x, 0, z, NORTH);
        for (int i = 0; i < 2; i++) c.prop(ModBlocks.STEEL_TABLE, x + 2 * side, 0, z + i, side > 0 ? WEST : EAST);
        c.prop(ModBlocks.SURGICAL_TRAY, x + 2 * side, 1, z, side > 0 ? WEST : EAST);
        c.prop(ModBlocks.LAB_MONITOR, x + 2 * side, 1, z + 1, side > 0 ? WEST : EAST);
        c.tall(ModBlocks.IV_STAND, x - side, 0, z - 1, SOUTH);
        c.put(x, -1, z + 1, ModBlocks.BLOODY_DRAIN);
    }

    /** One table under all the light there is, and four in the corners for those who wait their turn. */
    private static void theatre(Canvas c) {
        for (int x = 19; x <= 25; x++) for (int z = 24; z <= 31; z++) c.put(x, -1, z, x == 19 || x == 25 || z == 24 || z == 31 ? ModBlocks.GRATE : ModBlocks.BLOODY_TILES);
        table(c, 22, 27, 1);
        // the lights over it hang low, so that it is the one bright place in there
        for (int x = 20; x <= 24; x++) for (int z = 25; z <= 30; z++) for (int y = 5; y <= 6; y++) c.put(x, y, z, ModBlocks.PLATING);
        for (int x : new int[] {21, 23}) for (int z : new int[] {26, 27, 28, 29}) light(c, x, 4, z, NORTH);
        for (int z : new int[] {23, 32}) light(c, 22, 6, z, EAST);
        table(c, 15, 20, 1);
        table(c, 29, 20, -1);
        table(c, 15, 32, 1);
        table(c, 29, 32, -1);
        for (int x : new int[] {15, 29}) { light(c, x, 6, 21, NORTH); dying(c, x, 6, 33, NORTH); }
        for (int x : new int[] {13, 15, 17, 27, 29, 31}) tank(c, x, 37, NORTH, x % 4 == 1 ? 0 : 1);
        for (int x : new int[] {13, 18, 26, 31}) c.tall(ModBlocks.METAL_SHELF, x, 0, 17, SOUTH);
        for (int[] at : new int[][] {{18, 25}, {26, 25}, {18, 31}, {26, 31}}) c.tall(ModBlocks.HANGING_BODY_BAG, at[0], 5, at[1], NORTH);
        c.prop(ModBlocks.GUT_PILE, 20, 0, 30, SOUTH);
        c.prop(ModBlocks.BONE_PILE, 31, 0, 27, WEST);
        c.prop(ModBlocks.WASTE_DRUM, 12, 0, 28, EAST);
        c.prop(ModBlocks.WASTE_DRUM, 12, 0, 29, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 90, 22, 28, 2.6);
        for (int x : new int[] {15, 29}) for (int z : new int[] {21, 33}) c.grow(ModBlocks.BLOOD_SPLATTER, 30, x, z, 1.5);
        c.grow(ModBlocks.FLESH_GROWTH, 24, 22, 31, 1.6);
    }

    /** Behind glass, in rows, for friends and for those who are next. */
    private static void watchers(Canvas c) {
        for (int side = 0; side < 2; side++) {
            int pane = side == 0 ? 11 : 33;
            Direction to = side == 0 ? EAST : WEST;
            for (int z = 21; z <= 33; z++) for (int y = 1; y <= 2; y++) c.put(pane, y, z, z % 4 == 0 ? ModBlocks.PLATING.get().defaultBlockState() : Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState());
            for (int z = 21; z <= 33; z++) if (z % 4 != 0) for (int x : side == 0 ? new int[] {9, 7} : new int[] {35, 37}) c.prop(ModBlocks.LIFT_SEAT, x, 0, z, to);
            for (int z : new int[] {22, 32}) dying(c, side == 0 ? 8 : 36, 3, z, NORTH);
            c.growIn(ModBlocks.BLOODY_HANDPRINTS, 26, side == 0 ? 10 : 34, 0, 20, side == 0 ? 10 : 34, 2, 34);
        }
    }

    /** For those who do not want to wait. The surgeon has the key. */
    private static void cells(Canvas c) {
        for (int x0 : CELLS) {
            for (int x = x0; x <= x0 + 3; x++) for (int y = 0; y < 3; y++) c.put(x, y, 43, ModBlocks.CELL_BARS);
            for (int x = x0; x <= x0 + 3; x++) c.put(x, -1, 43, ModBlocks.PLATING);
            for (int y = 0; y < 2; y++) c.put(x0 + 2, y, 43, Canvas.AIR);
            c.door(ModBlocks.CELL_DOOR, x0 + 2, 0, 43, NORTH);
            if (c.at(x0 + 2, 0, 43).getBlock() instanceof SlidingDoor) c.data(x0 + 2, 0, 43).putString("Needs", "surgeon");
            c.put(x0 + 4, 1, 43, ModBlocks.PLATING);
            c.on(ModBlocks.DOOR_TERMINAL, x0 + 4, 1, 42, AttachFace.WALL, NORTH);
            c.flat(ModBlocks.PRISON_BUNK, x0, 0, CELL_END - 1, NORTH);
            c.prop(ModBlocks.PRISON_TOILET, x0 + 3, 0, CELL_END, WEST);
            c.prop(ModBlocks.SHACKLES, x0 + 2, 2, CELL_END, NORTH);
            dying(c, x0 + 1, 3, 46, NORTH);
            c.grow(ModBlocks.SCRATCHED_TALLIES, 20, x0 + 2, 46, 1.4);
            c.grow(ModBlocks.BLOOD_SPLATTER, 12, x0 + 2, 46, 1.2);
        }
    }

    /** What is in these boxes stays there from one time to the next. */
    private static void study(Canvas c) {
        TrialRooms.door(c, 30, 44, NORTH, "surgeon");
        c.on(ModBlocks.DOOR_TERMINAL, 32, 1, 42, AttachFace.WALL, NORTH);
        c.on(ModBlocks.DOOR_TERMINAL, 32, 1, 45, AttachFace.WALL, SOUTH);
        c.data(32, 1, 45).putBoolean("Free", true); // nobody is ever shut in there
        for (int x = 29; x <= 31; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 51, NORTH);
        c.prop(ModBlocks.LAB_MONITOR, 29, 1, 51, SOUTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 31, 1, 51, NORTH);
        c.stair(Looks.named("annex_plating_stairs"), 30, 0, 52, SOUTH);
        for (int x = 27; x <= 33; x++) c.tall(ModBlocks.METAL_SHELF, x, 0, 54, NORTH);
        c.put(CRATE.getX(), CRATE.getY(), CRATE.getZ(), Canvas.facing(ModBlocks.SUPPLY_CRATE, EAST));
        for (int z : new int[] {46, 47}) c.tall(ModBlocks.LOCKER, 25, 0, z, EAST);
        for (int z : new int[] {51, 52}) c.prop(ModBlocks.FILING_CABINET, 25, 0, z, EAST);
        for (int z : new int[] {48, 50, 52}) tank(c, 35, z, WEST, z == 50 ? 0 : 1);
        for (int x : new int[] {28, 32}) light(c, x, 3, 49, NORTH);
        dying(c, 30, 3, 53, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 30, 50, 1.8);
    }

    private static void cold(Canvas c) {
        for (int z = 47; z <= 53; z += 2) {
            c.flat(ModBlocks.BODY_BAG, 38, 0, z, WEST);
            c.tall(ModBlocks.HANGING_BODY_BAG, 42, 2, z, WEST);
        }
        for (int z = 46; z <= 52; z += 2) c.prop(ModBlocks.SPECIMEN_CRATE, 42, 0, z, WEST);
        c.tall(ModBlocks.GAS_CYLINDERS, 41, 0, 54, NORTH);
        light(c, 40, 3, 48, NORTH);
        dying(c, 40, 3, 52, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 24, 40, 50, 2);
    }

    /** Every lamp of it, the one farthest from the lift first. */
    public static List<BlockPos> lamps(Canvas c) {
        List<BlockPos> all = new ArrayList<>();
        for (int y = 0; y < HIGH; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) if (c.at(x, y, z) instanceof BlockState s && s.getBlock() instanceof Lamp) all.add(new BlockPos(x, y, z));
        all.sort(Comparator.comparingInt((BlockPos at) -> at.getZ()).reversed());
        return all;
    }

    /** Into the world, and what its doors and terminals have to know with it. */
    public static void build(Canvas c, ServerLevel level, BlockPos corner, Rotation turn) {
        c.place(level, corner, turn, true);
        c.data.forEach((at, tag) -> {
            BlockPos pos = corner.offset(at.rotate(turn));
            if (!(level.getBlockEntity(pos) instanceof BlockEntity it)) return;
            it.loadCustomOnly(tag, level.registryAccess());
            it.setChanged();
        });
    }
}
