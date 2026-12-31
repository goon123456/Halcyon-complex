package com.halcyon.facility;

import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The floor that is on no panel: a landing, one hallway far too clean and far too long, one door, and behind that a room which looks like the inside
 * of the lift, with seats for those who are still waiting in it. The canvas begins right in front of the lift's doors and runs south from them.
 */
public final class StrayRooms {
    /** Which column of the canvas is the middle of the lift's doors. */
    public static final int MIDDLE = 6;
    private static final int LANDING = 4, HALL = 52, ROOM = 9;
    private static final int DOOR = LANDING + HALL, BACK = DOOR + ROOM;
    private static final Canvas.Look CLEAN = new Canvas.Look(ModBlocks.TILES, ModBlocks.TILES, null, ModBlocks.TILES, ModBlocks.TILES, ModBlocks.CEILING, 0);

    /** Where the case stands, and the lower half of the door. */
    public static final BlockPos CASE = new BlockPos(MIDDLE, 1, DOOR + 5), WAY = new BlockPos(MIDDLE, 0, DOOR);

    private StrayRooms() {}

    /** Its lamps, the one farthest from the lift first. */
    public static List<BlockPos> lamps() {
        List<BlockPos> all = new ArrayList<>(List.of(new BlockPos(MIDDLE, 3, DOOR + 3), new BlockPos(MIDDLE, 3, 1)));
        for (int z = LANDING + 2; z < DOOR; z += 5) all.add(new BlockPos(MIDDLE, 2, z));
        all.sort(Comparator.comparingInt((BlockPos at) -> at.getZ()).reversed());
        return all;
    }

    public static Canvas draw(long seed) {
        RandomSource r = RandomSource.create(seed);
        Canvas c = new Canvas(13, 5, BACK + 2, 1, r);
        hollow(c, CLEAN, 2, 0, 10, LANDING - 1, 4);
        hollow(c, CLEAN, MIDDLE - 1, LANDING, MIDDLE + 1, DOOR - 1, 3);
        hollow(c, Looks.FLESH, 2, DOOR + 1, 10, BACK, 4);
        for (int x = MIDDLE - 1; x <= MIDDLE + 1; x++) for (int y = 0; y <= 2; y++) c.put(x, y, DOOR, ModBlocks.PLATING);
        c.put(MIDDLE, -1, DOOR, ModBlocks.PLATING);
        for (int half = 0; half < 2; half++) c.put(MIDDLE, half, DOOR, ModBlocks.ANNEX_DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, half == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));

        // those who were too late once: all of it is on the inside of the lift's doors, and low down
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 30, 2, 0, 0, 10, 2, 0);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 40, 2, 0, 0, 2, 2, LANDING - 1);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 40, 10, 0, 0, 10, 2, LANDING - 1);

        for (int x = MIDDLE - 3; x <= MIDDLE + 3; x++) for (int y = -1; y <= 4; y++) c.put(x, y, -1, (BlockState) null); // here stands the front of the car

        // and the room: they sit round the walls, as in the car, what is left of them
        int mid = CASE.getZ();
        c.put(MIDDLE, 0, mid, Canvas.facing(ModBlocks.STEEL_TABLE, Direction.NORTH));
        c.put(MIDDLE, 1, mid, Canvas.facing(ModBlocks.SPECIMEN_CRATE, Direction.NORTH));
        for (int z = DOOR + 3; z <= BACK - 2; z++) {
            seat(c, 2, z, Direction.EAST);
            seat(c, 10, z, Direction.WEST);
        }
        for (int x = 4; x <= 8; x++) seat(c, x, BACK, Direction.NORTH);
        for (int[] at : new int[][] {{3, BACK - 1}, {9, BACK - 1}, {3, DOOR + 2}, {9, DOOR + 2}}) c.tall(ModBlocks.HANGING_BODY_BAG, at[0], 2, at[1], Direction.NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, MIDDLE, mid, 2);
        c.grow(ModBlocks.FLESH_GROWTH, 90, MIDDLE, mid, 3.2);

        // nothing grows in front of what has to be clicked
        for (Direction side : Direction.values()) if (side != Direction.DOWN) c.put(CASE.getX() + side.getStepX(), CASE.getY() + side.getStepY(), CASE.getZ() + side.getStepZ(), Canvas.AIR);
        for (int y = 0; y <= 1; y++) c.put(MIDDLE, y, DOOR + 1, Canvas.AIR);

        List<BlockPos> lamps = lamps();
        for (BlockPos at : lamps) c.on(at.equals(lamps.getFirst()) ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, at.getX(), at.getY(), at.getZ(), AttachFace.CEILING, Direction.SOUTH);
        return c;
    }

    private static void seat(Canvas c, int x, int z, Direction facing) {
        c.put(x, 0, z, Canvas.facing(ModBlocks.LIFT_SEAT, facing));
        int fx = x + facing.getStepX(), fz = z + facing.getStepZ();
        if (c.chance(.55)) c.prop(c.chance(.5) ? ModBlocks.GUT_PILE : ModBlocks.BONE_PILE, fx, 0, fz, facing);
    }

    /** Walls, floor and ceiling round a box of air. */
    private static void hollow(Canvas c, Canvas.Look look, int x0, int z0, int x1, int z1, int high) {
        for (int y = -1; y <= high; y++) for (int z = z0 - 1; z <= z1 + 1; z++) for (int x = x0 - 1; x <= x1 + 1; x++) {
            if (x < x0 || x > x1 || z < z0 || z > z1) { if (c.at(x, y, z) == null || !c.at(x, y, z).isAir()) c.wall(look, x, y, z); }
            else if (y == -1) c.floor(look, x, z);
            else if (y == high) c.put(x, y, z, look.ceiling());
            else c.put(x, y, z, Canvas.AIR);
        }
    }
}
