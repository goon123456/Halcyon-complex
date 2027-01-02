package com.halcyon.facility;

import static com.halcyon.facility.Quarters.RUBBISH;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Fan;
import com.halcyon.deco.SpecimenTank;
import com.halcyon.registry.ModBlocks;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * What stands above ground: a fenced yard, and in it a building of two storeys with the lift in the middle of it.
 * The gate is to the north. It is quiet outside, and worse the nearer one comes to the lift. Always the same plan, dressed anew every time.
 */
public final class Surface {
    static final int W = 121, D = 111, H = 58, MID = 60;
    /** Where the middle of the lift's car goes. Its doors look north. */
    public static final BlockPos LIFT = new BlockPos(MID, 0, 87);

    private static final Canvas.Look OFFICE = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, null, ModBlocks.FLOOR, ModBlocks.BLOODY_FLOOR, ModBlocks.CEILING, .1f),
            FOYER = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.PLATING, ModBlocks.FLOOR, ModBlocks.BLOODY_FLOOR, ModBlocks.CEILING, .12f),
            SHED = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.HAZARD_CONCRETE, ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.CONCRETE, .25f);
    private static final BlockState PANE = Blocks.GLASS_PANE.defaultBlockState(), BARS = Blocks.IRON_BARS.defaultBlockState();

    private final Canvas c;
    private final RandomSource r;

    private Surface(RandomSource r) {
        this.r = r;
        c = new Canvas(W, H, D, 4, r);
    }

    public static Canvas make(RandomSource r) {
        Surface s = new Surface(r);
        s.ground();
        s.fence();
        s.gate();
        s.shell();
        s.foyer();
        s.corridors();
        s.offices();
        s.ward();
        s.security();
        s.loading();
        s.upstairs();
        s.liftHall();
        s.tower();
        s.roof();
        s.generators();
        s.helipad();
        s.mast();
        s.vehicles();
        s.yard();
        s.rubbish.forEach(Runnable::run);
        return s.c;
    }

    // ---- helpers
    /** Hollows a room out of whatever is there and papers it. */
    private void room(Canvas.Look look, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0 - 1; y <= y1 + 1; y++) for (int z = z0 - 1; z <= z1 + 1; z++) for (int x = x0 - 1; x <= x1 + 1; x++) {
            boolean side = x < x0 || x > x1 || z < z0 || z > z1;
            if (side && (y < y0 || y > y1)) continue;
            if (side) c.wall(look, x, y, z, y - y0);
            else if (y < y0) c.floor(look, x, y, z);
            else if (y > y1) c.put(x, y, z, look.ceiling());
            else c.put(x, y, z, Canvas.AIR);
        }
    }

    /** A framed hole in a wall that runs east to west (or north to south), so wide to either side of its middle. */
    private void hole(int x, int y, int z, boolean eastWest, int wide, int high) {
        doorways.add(new BlockPos(x, y, z));
        for (int i = -wide - 1; i <= wide + 1; i++) for (int u = 0; u <= high; u++) {
            int px = eastWest ? x + i : x, pz = eastWest ? z : z + i;
            c.put(px, y + u, pz, Math.abs(i) > wide || u == high ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
            if (u == 0) c.put(px, y - 1, pz, ModBlocks.PLATING);
        }
    }

    private void steelDoor(int x, int y, int z, Direction facing) {
        boolean ew = facing.getAxis() == Direction.Axis.Z;
        hole(x, y, z, ew, 0, 2);
        BlockState door = ModBlocks.ANNEX_DOOR.get().defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, facing).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, r.nextInt(3) == 0);
        c.put(x, y, z, door);
        c.put(x, y + 1, z, door.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    private void light(int x, int y, int z, Direction along) {
        c.lamp(x, y, z, along);
    }

    private void seat(int x, int y, int z, Direction back) {
        if (c.free(x, y, z)) c.stair(Looks.named("annex_plating_stairs"), x, y, z, back);
    }

    private void desk(int x, int y, int z, Direction sits) { // whoever works there sits on that side of it
        c.prop(ModBlocks.STEEL_TABLE, x, y, z, sits);
        c.prop(ModBlocks.STEEL_TABLE, x + 1, y, z, sits);
        if (r.nextInt(5) > 0) c.prop(ModBlocks.LAB_MONITOR, x + r.nextInt(2), y + 1, z, sits);
        seat(x, y, z + sits.getStepZ(), sits);
    }

    /** Kept until everything stands, so that none of it ends up in a doorway. */
    private final List<Runnable> rubbish = new java.util.ArrayList<>();
    private final List<BlockPos> doorways = new java.util.ArrayList<>();

    private void litter(int count, int x0, int y, int z0, int x1, int z1, List<? extends Supplier<? extends Block>> things) {
        rubbish.add(() -> strew(count, x0, y, z0, x1, z1, things));
    }

    private void strew(int count, int x0, int y, int z0, int x1, int z1, List<? extends Supplier<? extends Block>> things) {
        for (int i = 0, tries = 0; i < count && tries < 300; tries++) {
            int x = c.between(x0, x1), z = c.between(z0, z1);
            BlockState under = c.at(x, y - 1, z);
            if (!c.free(x, y, z) || under == null || under.isAir() || doorways.stream().anyMatch(p -> p.getY() == y && Math.abs(p.getX() - x) + Math.abs(p.getZ() - z) < 4)) continue;
            Supplier<? extends Block> thing = things.get(r.nextInt(things.size()));
            Direction facing = Direction.from2DDataValue(r.nextInt(4));
            if (thing.get() instanceof com.halcyon.deco.Pair) c.flat(thing, x, y, z, facing);
            else c.prop(thing, x, y, z, facing);
            i++;
        }
    }

    private void body(int x, int y, int z, Direction facing) {
        c.flat(ModBlocks.BODY_BAG, x, y, z, facing);
    }

    // ---- outside
    private void ground() {
        c.fill(0, 0, 0, W - 1, 14, D - 1, Canvas.AIR);
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean paved = z >= 33 && z <= 106 && x >= 4 && x <= 116 || Math.abs(x - MID) <= 5;
            double patch = Math.sin(x * .31 + 1) + Math.sin(z * .27 + x * .09) + r.nextDouble() * .8;
            BlockState top = paved ? patch < -1.2 ? Blocks.GRAVEL.defaultBlockState() : patch > 1.9 ? Blocks.TUFF.defaultBlockState() : Blocks.GRAY_CONCRETE_POWDER.defaultBlockState()
                    : patch > 1.75 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            if (paved && Math.abs(x - MID) <= 5 && z < 40) top = (patch > 1.6 ? Blocks.TUFF : Blocks.GRAY_CONCRETE).defaultBlockState();
            if (x == MID && z < 38 && z % 6 < 3) top = Blocks.YELLOW_CONCRETE.defaultBlockState();
            c.put(x, -1, z, top);
            c.fill(x, -4, z, x, -2, z, paved ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
            if (!paved) {
                int g = r.nextInt(22);
                if (g < 6 && top.is(Blocks.GRASS_BLOCK)) c.put(x, 0, z, Blocks.SHORT_GRASS.defaultBlockState());
                else if (g == 6 && top.is(Blocks.GRASS_BLOCK)) c.put(x, 0, z, Blocks.FERN.defaultBlockState());
                else if (g == 7) c.put(x, 0, z, Blocks.DEAD_BUSH.defaultBlockState());
            }
        }
    }

    private void fencePost(int x, int z) {
        c.fill(x, 0, z, x, 4, z, ModBlocks.STAINED_CONCRETE);
        c.on(ModBlocks.BROKEN_LIGHT, x, 5, z, AttachFace.FLOOR, NORTH);
        c.put(x, 5, z, r.nextInt(3) == 0 ? c.at(x, 5, z) : Canvas.AIR);
    }

    private void fence() {
        int x0 = 2, x1 = W - 3, z0 = 8, z1 = D - 3;
        for (int x = x0; x <= x1; x++) for (int z : new int[] {z0, z1}) fenced(x, z);
        for (int z = z0; z <= z1; z++) for (int x : new int[] {x0, x1}) fenced(x, z);
        for (int x = x0; x <= x1; x += 9) for (int z : new int[] {z0, z1}) if (z != z0 || Math.abs(x - MID) > 8) fencePost(x, z);
        for (int z = z0; z <= z1; z += 10) for (int x : new int[] {x0, x1}) fencePost(x, z);
        for (int x : new int[] {x0, x1}) for (int z : new int[] {z0, z1}) fencePost(x, z);
        // something came through here
        for (int x = 88; x <= 91; x++) for (int y = 0; y < 5; y++) c.put(x, y, z0, y == 0 && x != 89 && x != 90 ? ModBlocks.STAINED_CONCRETE.get().defaultBlockState() : Canvas.AIR);
        for (int[] at : new int[][] {{88, 10}, {90, 11}, {91, 10}, {89, 12}}) c.put(at[0], 0, at[1], BARS);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 40, 86, 0, 6, 93, 1, 18);
    }

    private void fenced(int x, int z) {
        c.put(x, 0, z, r.nextInt(5) == 0 ? ModBlocks.STAINED_CONCRETE : ModBlocks.CONCRETE);
        c.fill(x, 1, z, x, 3, z, BARS);
        if (r.nextInt(3) > 0) c.put(x, 4, z, BARS);
    }

    private void gate() {
        c.fill(MID - 6, 0, 8, MID + 6, 4, 8, Canvas.AIR);
        for (int x : new int[] {MID - 7, MID + 7}) {
            for (int y = 0; y < 8; y++) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) c.put(x + i, y, 8 + k, y < 2 ? ModBlocks.HAZARD_CONCRETE : y == 7 ? ModBlocks.PLATING : ModBlocks.CONCRETE);
            c.on(ModBlocks.ALARM_LIGHT, x, 6, 6, AttachFace.WALL, NORTH);
            c.sign(x < MID ? 2 : 0, x, 3, 6, NORTH);
        }
        c.fill(MID - 5, 7, 8, MID + 5, 7, 8, ModBlocks.RUSTED_PLATING);
        c.fill(MID - 5, 6, 8, MID + 5, 6, 8, ModBlocks.PLATING);
        for (int x : new int[] {MID - 3, MID + 3}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 5, 8, AttachFace.CEILING, EAST);
        // one leaf of the gate still stands, the other lies in the road
        for (int i = 0; i < 5; i++) { c.fill(MID - 5 + i, 0, 9, MID - 5 + i, 3, 9, i == 0 || i == 4 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : BARS); }
        for (int x = MID + 1; x <= MID + 5; x++) for (int z = 11; z <= 14; z++) if (r.nextInt(6) > 0) c.put(x, 0, z, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
        for (int[] at : new int[][] {{-4, 3}, {-3, 3}, {2, 2}, {3, 2}, {-2, 19}, {-1, 19}, {4, 21}}) c.prop(ModBlocks.CONCRETE_BARRIER, MID + at[0], 0, at[1], NORTH);
        // guard post
        int x0 = 70, z0 = 11;
        c.fill(x0 - 1, 0, z0 - 1, x0 + 6, 4, z0 + 6, ModBlocks.CONCRETE);
        room(OFFICE, x0, 0, z0, x0 + 5, 2, z0 + 5);
        c.fill(x0 - 2, 4, z0 - 2, x0 + 7, 4, z0 + 7, ModBlocks.PLATING);
        for (int z = z0 + 1; z <= z0 + 4; z++) c.put(x0 - 1, 1, z, r.nextInt(3) == 0 ? Canvas.AIR : PANE);
        for (int x = x0 + 1; x <= x0 + 4; x++) c.put(x, 1, z0 - 1, r.nextInt(3) == 0 ? Canvas.AIR : PANE);
        steelDoor(x0 + 3, 0, z0 + 6, SOUTH);
        for (int z = z0 + 1; z <= z0 + 3; z++) c.prop(ModBlocks.STEEL_TABLE, x0, 0, z, EAST);
        c.prop(ModBlocks.LAB_MONITOR, x0, 1, z0 + 2, EAST);
        seat(x0 + 1, 0, z0 + 2, EAST);
        c.tall(ModBlocks.LOCKER, x0 + 5, 0, z0, WEST);
        c.tall(ModBlocks.LOCKER, x0 + 5, 0, z0 + 1, WEST);
        c.prop(ModBlocks.FILING_CABINET, x0 + 5, 0, z0 + 3, WEST);
        light(x0 + 2, 2, z0 + 3, EAST);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 26, x0, 0, z0, x0 + 3, 2, z0 + 5);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 8, x0, 0, z0, x0 + 5, 2, z0 + 5);
    }

    /** The outer walls, two thick so that windows sit back in them, and everything inside solid for now. */
    private void shell() {
        for (int x = 26; x <= 94; x++) for (int z = 45; z <= 93; z++) for (int y = -1; y <= 13; y++) {
            boolean skin = x == 26 || x == 94 || z == 45 || z == 93;
            c.put(x, y, z, !skin ? ModBlocks.CONCRETE : y == 0 || y < 13 && r.nextInt(y < 3 ? 6 : 16) == 0 ? ModBlocks.STAINED_CONCRETE : ModBlocks.CONCRETE);
        }
        for (int x = 25; x <= 95; x++) for (int z = 44; z <= 94; z++) if (x == 25 || x == 95 || z == 44 || z == 94) {
            c.put(x, 13, z, ModBlocks.PLATING);
            c.put(x, 14, z, r.nextInt(40) == 0 ? Canvas.AIR : ModBlocks.CONCRETE.get().defaultBlockState());
            c.put(x, 6, z, r.nextInt(7) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
        }
        for (int x = 26; x <= 94; x += 4) for (int z : new int[] {44, 94}) if (Math.abs(x - MID) > 6 || z == 94) c.fill(x, 0, z, x, 12, z, ModBlocks.STAINED_CONCRETE);
        for (int z = 45; z <= 93; z += 4) for (int x : new int[] {25, 95}) c.fill(x, 0, z, x, 12, z, ModBlocks.STAINED_CONCRETE);
    }

    /** Between the pillars of the outer walls. Cut after the rooms, so that they look into them. */
    private void window(int x, int y, int z, Direction out) {
        boolean ew = out.getAxis() == Direction.Axis.Z;
        for (int i = 0; i < 3; i++) for (int u = 0; u < 3; u++) {
            int px = ew ? x + i : x, pz = ew ? z : z + i;
            c.put(px, y + u, pz, Canvas.AIR);
            int k = r.nextInt(14);
            c.put(px - out.getStepX(), y + u, pz - out.getStepZ(), k == 0 ? Canvas.AIR : k == 1 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : PANE);
        }
    }

    // ---- ground floor
    private void foyer() {
        room(FOYER, 50, 0, 47, 70, 11, 60);
        // the porch, and the door that was meant to keep it all in
        c.fill(53, 0, 39, 67, 8, 44, ModBlocks.CONCRETE);
        c.fill(53, 4, 39, 67, 4, 39, ModBlocks.HAZARD_CONCRETE);
        room(FOYER, 55, 0, 41, 65, 5, 45);
        hole(MID, 0, 46, true, 2, 4);
        c.fill(54, -1, 40, 66, -1, 40, ModBlocks.CONCRETE);
        for (int x = 55; x <= 65; x++) for (int y = 0; y < 6; y++) c.put(x, y, 40, y == 1 ? ModBlocks.PLATING : ModBlocks.CONCRETE);
        for (int z : new int[] {39, 40}) hole(MID, 0, z, true, 1, 3);
        c.door(ModBlocks.BLAST_DOOR, MID, 0, 39, NORTH);
        c.on(ModBlocks.DOOR_TERMINAL, MID + 3, 1, 38, AttachFace.WALL, NORTH);
        c.on(ModBlocks.DOOR_TERMINAL, MID - 3, 1, 41, AttachFace.WALL, SOUTH);
        c.sign(6, MID - 3, 1, 38, NORTH);
        for (int x : new int[] {MID - 5, MID + 5}) c.on(ModBlocks.ALARM_LIGHT, x, 3, 38, AttachFace.WALL, NORTH);
        for (int x : new int[] {51, 69}) { c.fill(x, 0, 34, x, 8, 34, ModBlocks.STAINED_CONCRETE); c.fill(x, 8, 34, x, 8, 44, ModBlocks.STAINED_CONCRETE); }
        c.fill(50, 9, 33, 70, 9, 44, ModBlocks.RUSTED_PLATING);
        for (int x : new int[] {54, 60, 66}) light(x, 8, 36, EAST);
        for (int x : new int[] {57, 63}) light(x, 5, 43, EAST);
        for (int z : new int[] {41, 42}) for (int x : new int[] {55, 65}) c.prop(ModBlocks.TRASH_BAGS, x, 0, z, SOUTH);
        // tall panes either side of the porch
        for (int x : new int[] {51, 68}) for (int i = 0; i < 2; i++) for (int y = 1; y < 11; y++) { c.put(x + i, y, 45, Canvas.AIR); c.put(x + i, y, 46, y == 6 ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(9) == 0 ? Canvas.AIR : PANE); }
        // stairs up both sides to a gallery
        c.fill(50, 6, 56, 70, 6, 60, ModBlocks.PLATING);
        for (int x : new int[] {50, 69}) for (int i = 0; i < 7; i++) for (int k = 0; k < 2; k++) {
            c.stair(Looks.named("annex_concrete_stairs"), x + k, i, 49 + i, SOUTH);
            for (int y = 0; y < i; y++) c.put(x + k, y, 49 + i, ModBlocks.CONCRETE);
        }
        c.bars(52, 7, 56, 68, 7, 56);
        for (int x : new int[] {54, 66}) { c.fill(x, 0, 57, x, 5, 57, ModBlocks.STAINED_CONCRETE); }
        // reception
        for (int x = 56; x <= 64; x++) c.put(x, 0, 53, ModBlocks.PLATING);
        for (int z = 54; z <= 55; z++) for (int x : new int[] {56, 64}) c.put(x, 0, z, ModBlocks.PLATING);
        c.prop(ModBlocks.LAB_MONITOR, 58, 1, 53, SOUTH);
        c.prop(ModBlocks.LAB_MONITOR, 62, 1, 53, SOUTH);
        c.prop(ModBlocks.CARDBOARD_BOXES, 60, 1, 53, NORTH);
        seat(58, 0, 54, SOUTH);
        c.prop(ModBlocks.FILING_CABINET, 57, 0, 57, NORTH);
        c.prop(ModBlocks.FILING_CABINET, 63, 0, 57, NORTH);
        c.sign(5, MID, 4, 60, NORTH);
        for (int x : new int[] {53, 54, 55}) seat(x, 0, 48, NORTH);
        for (int x : new int[] {65, 66, 67}) seat(x, 0, 48, NORTH);
        c.put(68, 0, 48, Blocks.POTTED_DEAD_BUSH.defaultBlockState());
        c.put(52, 0, 48, Blocks.POTTED_DEAD_BUSH.defaultBlockState());
        for (int x : new int[] {54, 60, 66}) { light(x, 11, 50, EAST); light(x, 11, 54, EAST); light(x, 5, 58, EAST); light(x, 11, 58, EAST); }
        // somebody was dragged in from the yard, past the desk and on towards the lift
        body(61, 0, 50, NORTH);
        c.flat(ModBlocks.GURNEY, 66, 0, 52, NORTH);
        for (int z = 41; z < 61; z++) for (int x = 66; x <= 67; x++) if (z > 46 && r.nextInt(3) > 0) splat(x, 0, z);
        litter(5, 52, 0, 48, 68, 56, RUBBISH);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 60, 50, 0, 47, 70, 3, 60);
    }

    private void splat(int x, int y, int z) {
        if (c.free(x, y, z)) c.put(x, y, z, ModBlocks.BLOOD_SPLATTER.get().defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(Direction.DOWN), true));
    }

    private void corridors() {
        room(Looks.HALL, 28, 0, 62, 92, 5, 66);
        c.fill(28, 4, 62, 92, 5, 66, ModBlocks.CEILING);
        room(Looks.LIVING, 28, 7, 62, 92, 11, 66);
        c.fill(28, 11, 62, 92, 11, 66, ModBlocks.CEILING);
        for (int x = 31; x < 92; x += 5) { light(x, 3, 64, EAST); light(x, 10, 64, EAST); }
        for (int x = 36; x < 92; x += 14) { c.pipe(ModBlocks.STEEL_PIPE, x, 3, 62, x + 6, 3, 62); }
        hole(MID, 0, 61, true, 2, 3);
        hole(67, 0, 61, true, 1, 3);
        hole(MID, 7, 61, true, 1, 3);
        for (int x : new int[] {26, 27, 93, 94}) hole(x, 0, 64, false, 0, 2);
        steelDoor(27, 0, 64, WEST);
        steelDoor(93, 0, 64, EAST);
        for (int x : new int[] {26, 27}) hole(x, 7, 64, false, 0, 2);
        steelDoor(27, 7, 64, WEST);
        // the fire stairs outside
        c.fill(22, 6, 62, 25, 6, 66, ModBlocks.GRATE);
        for (int i = 0; i < 6; i++) for (int x = 22; x <= 23; x++) c.stair(Looks.named("annex_plating_stairs"), x, 5 - i, 61 - i, SOUTH);
        for (int x : new int[] {22, 25}) c.fill(x, 0, 66, x, 5, 66, ModBlocks.STEEL_PIPE);
        c.fill(24, 7, 62, 25, 7, 62, ModBlocks.CELL_BARS);
        for (int z = 62; z <= 66; z++) c.put(22, 7, z, ModBlocks.CELL_BARS);
        c.fill(23, 7, 66, 25, 7, 66, ModBlocks.CELL_BARS);
        for (int[] at : new int[][] {{40, 0}, {76, 1}, {84, 0}}) { body(at[0], 0, 62 + at[1] * 3, EAST); }
        c.flat(ModBlocks.GURNEY, 78, 0, 63, WEST);
        c.flat(ModBlocks.GURNEY, 82, 0, 65, EAST);
        c.tall(ModBlocks.IV_STAND, 80, 0, 62, SOUTH);
        for (int x : new int[] {46, 47}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 65, WEST);
        c.prop(ModBlocks.CONCRETE_BARRIER, 46, 0, 62, WEST);
        litter(8, 28, 0, 62, 92, 66, RUBBISH);
        litter(6, 28, 7, 62, 92, 66, RUBBISH);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 220, 40, 0, 62, 92, 2, 66);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 160, 62, 0, 62, 92, 2, 66);
    }

    private void offices() {
        room(OFFICE, 28, 0, 47, 48, 4, 60);
        hole(40, 0, 61, true, 1, 3);
        hole(49, 0, 58, false, 1, 3);
        for (int x : new int[] {30, 36, 42}) for (int z : new int[] {49, 54}) { // stalls with a wall as high as someone sitting
            for (int i = 0; i < 5; i++) c.put(x + i, 0, z + 2, ModBlocks.PLATING);
            for (int k = 0; k < 3; k++) c.put(x + 4, 0, z + k, ModBlocks.PLATING);
            for (int i = 0; i < 5; i++) c.put(x + i, 1, z + 2, r.nextInt(7) == 0 ? Canvas.AIR : Looks.named("annex_plating_slab").get().defaultBlockState());
            if (r.nextInt(6) > 0) desk(x + 1, 0, z + 1, NORTH);
            if (r.nextBoolean()) c.prop(ModBlocks.CARDBOARD_BOXES, x + 3, 0, z + 1, NORTH);
        }
        for (int z = 50; z < 60; z += 1) if (r.nextInt(3) > 0) c.prop(ModBlocks.FILING_CABINET, 28, 0, z, EAST);
        for (int x : new int[] {31, 38, 45}) for (int z : new int[] {49, 53, 58}) light(x, 4, z, EAST);
        for (int x : new int[] {45, 46}) c.prop(ModBlocks.CARDBOARD_BOXES, x, 0, 60, NORTH);
        litter(6, 28, 0, 47, 48, 60, RUBBISH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 40, 40, 0, 47, 48, 2, 56);
        for (int x = 27; x <= 47; x += 4) window(x, 1, 45, NORTH);
        for (int z = 46; z <= 58; z += 4) window(26, 1, z, WEST);
    }

    /** Where they put the first people who fell ill, until there were too many. */
    private void ward() {
        room(Looks.LAB, 72, 0, 47, 92, 4, 60);
        hole(80, 0, 61, true, 1, 3);
        hole(71, 0, 58, false, 1, 3);
        for (int x = 74; x <= 90; x += 4) {
            for (int z : new int[] {47, 55}) {
                c.flat(ModBlocks.GURNEY, x, 0, z == 47 ? 48 : 56, z == 47 ? SOUTH : NORTH);
                if (r.nextInt(3) > 0) c.tall(ModBlocks.IV_STAND, x + 1, 0, z == 47 ? 47 : 57, z == 47 ? SOUTH : NORTH);
                if (r.nextInt(3) == 0) c.put(x, 1, z == 47 ? 48 : 56, Canvas.AIR);
            }
            for (int y = 0; y < 2; y++) for (int z = 47; z <= 48; z++) if (x < 90) c.put(x + 2, y, z, r.nextInt(4) == 0 ? ModBlocks.CLAWED_PADDED_WALL : ModBlocks.PADDED_WALL);
        }
        for (int x = 73; x < 92; x += 6) for (int z : new int[] {49, 53, 58}) light(x, 4, z, EAST);
        for (int x : new int[] {84, 85, 86}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 60, NORTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 85, 1, 60, NORTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 84, 1, 60, NORTH);
        for (int x : new int[] {88, 89, 90}) body(x, 0, 60, SOUTH);
        for (int z = 57; z <= 59; z++) body(91, z == 58 ? 0 : 0, z, WEST);
        body(75, 0, 52, EAST);
        c.sign(1, 82, 2, 60, NORTH);
        c.growIn(ModBlocks.FLESH_GROWTH, 150, 86, 0, 47, 92, 4, 54);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 150, 72, 0, 47, 92, 2, 60);
        c.prop(ModBlocks.GUT_PILE, 87, 0, 52, NORTH);
        for (int x = 71; x <= 91; x += 4) window(x, 1, 45, NORTH);
        for (int z = 46; z <= 58; z += 4) window(94, 1, z, EAST);
    }

    private void security() {
        room(FOYER, 28, 0, 68, 37, 4, 78);
        hole(33, 0, 67, true, 1, 3);
        for (int x = 29; x <= 35; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 71, SOUTH);
        for (int x : new int[] {29, 31, 33, 35}) c.prop(ModBlocks.LAB_MONITOR, x, 1, 71, SOUTH);
        for (int x : new int[] {30, 33}) seat(x, 0, 72, SOUTH);
        for (int z = 74; z <= 78; z++) c.tall(ModBlocks.LOCKER, 28, 0, z, EAST);
        c.bars(33, 0, 74, 37, 4, 74); // two hours at most, it says on the wall
        c.bars(33, 0, 75, 33, 4, 78);
        c.fill(35, 0, 74, 35, 1, 74, Canvas.AIR);
        c.door(ModBlocks.CELL_DOOR, 35, 0, 74, NORTH);
        c.flat(ModBlocks.PRISON_BUNK, 37, 0, 77, EAST);
        c.prop(ModBlocks.PRISON_TOILET, 34, 0, 78, NORTH);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 40, 36, 0, 75, 37, 2, 78);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 20, 34, 0, 74, 37, 2, 78);
        light(32, 4, 70, EAST); light(30, 4, 75, EAST); light(36, 4, 76, NORTH);
        // lockers
        room(Looks.WET, 39, 0, 68, 48, 4, 78);
        hole(44, 0, 67, true, 1, 3);
        for (int z = 70; z <= 77; z++) { c.tall(ModBlocks.LOCKER, 39, 0, z, EAST); if (z != 73 && z < 76) { c.tall(ModBlocks.LOCKER, 43, 0, z, WEST); c.tall(ModBlocks.LOCKER, 44, 0, z, EAST); } }
        for (int z = 71; z <= 74; z++) seat(41, 0, z, WEST);
        for (int z : new int[] {70, 72, 74}) { c.pipe(ModBlocks.RUSTED_PIPE, 48, 2, z, 48, 4, z); c.put(48, -1, z, ModBlocks.DRAIN); }
        light(41, 4, 71, NORTH); light(46, 4, 74, NORTH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 30, 45, 0, 69, 48, 2, 75);
        body(47, 0, 72, EAST);
        // records
        room(OFFICE, 28, 0, 80, 48, 4, 91);
        steelDoor(31, 0, 79, SOUTH);
        hole(45, 0, 79, true, 0, 2);
        for (int x : new int[] {31, 34, 37, 40, 43}) for (int z = 82; z <= 89; z++) if (r.nextInt(8) > 0) { if (r.nextInt(3) > 0) c.tall(ModBlocks.METAL_SHELF, x, 0, z, EAST); else { c.prop(ModBlocks.FILING_CABINET, x, 0, z, EAST); c.prop(ModBlocks.CARDBOARD_BOXES, x, 1, z, EAST); } }
        for (int z = 81; z <= 91; z += 1) if (r.nextInt(4) > 0) c.prop(ModBlocks.FILING_CABINET, 48, 0, z, WEST);
        for (int x : new int[] {32, 38, 45}) for (int z : new int[] {81, 86, 90}) light(x, 4, z, NORTH);
        litter(8, 28, 0, 80, 47, 91, List.of(ModBlocks.CARDBOARD_BOXES, ModBlocks.TRASH_BAGS));
        for (int z = 70; z <= 90; z += 4) window(26, 1, z, WEST);
    }

    private void loading() {
        room(SHED, 72, 0, 68, 92, 11, 91);
        hole(80, 0, 67, true, 1, 3);
        for (int x : new int[] {93, 94}) { hole(x, 0, 80, false, 4, 5); c.fill(x, -1, 76, x, -1, 84, ModBlocks.HAZARD_CONCRETE); }
        for (int z = 76; z <= 84; z++) { c.put(94, 4, z, z % 4 == 0 ? ModBlocks.DENTED_PLATING : ModBlocks.PLATING); if (z < 80) c.put(94, 3, z, ModBlocks.DENTED_PLATING); }
        for (int x : new int[] {74, 77, 80}) for (int z : new int[] {71, 74, 85, 88}) { // racks to the roof
            int high = 1 + r.nextInt(3);
            for (int y = 0; y < high; y++) c.prop(y == 0 || r.nextBoolean() ? ModBlocks.LOADED_PALLET : ModBlocks.PALLET_STACK, x, y, z, r.nextBoolean() ? EAST : NORTH);
            c.prop(r.nextBoolean() ? ModBlocks.SUPPLY_CRATE : ModBlocks.SPECIMEN_CRATE, x + 1, 0, z, EAST);
            if (r.nextInt(3) == 0) c.prop(ModBlocks.SUPPLY_CRATE, x + 1, 1, z, EAST);
        }
        truck(83, 78, true, 1, Blocks.GREEN_TERRACOTTA, Blocks.GRAY_WOOL);
        for (int z : new int[] {69, 70}) c.tall(ModBlocks.GAS_CYLINDERS, 92, 0, z, WEST);
        for (int z : new int[] {87, 88, 89}) c.prop(ModBlocks.WASTE_DRUM, 92, 0, z, WEST);
        c.prop(ModBlocks.CABLE_SPOOL, 90, 0, 72, NORTH);
        // the gallery above it
        c.fill(72, 6, 68, 92, 6, 70, ModBlocks.GRATE);
        c.bars(72, 7, 70, 88, 7, 70);
        c.fill(92, 0, 71, 92, 6, 71, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, WEST));
        c.fill(89, 6, 71, 91, 6, 71, ModBlocks.GRATE);
        c.bars(88, 7, 71, 88, 7, 71); c.bars(89, 7, 72, 91, 7, 72);
        hole(82, 7, 67, true, 1, 3);
        for (int x = 74; x < 92; x += 6) for (int z : new int[] {73, 80, 87}) light(x, 11, z, NORTH);
        for (int x = 75; x < 92; x += 6) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 5, 91, AttachFace.WALL, NORTH);
        for (int x = 74; x < 90; x += 5) light(x, 5, 69, EAST);
        c.sign(4, 86, 2, 91, NORTH);
        body(78, 0, 80, EAST);
        c.growIn(ModBlocks.LACQUER_GROWTH, 160, 72, 0, 82, 80, 5, 91);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 80, 74, 0, 76, 92, 1, 84);
        litter(7, 72, 0, 68, 92, 91, List.of(ModBlocks.WOODEN_PALLET, ModBlocks.WARNING_CONE, ModBlocks.CARDBOARD_BOXES, ModBlocks.WOODEN_PALLET));
        for (int z = 70; z <= 90; z += 4) window(94, 8, z, EAST);
    }

    // ---- the floor above
    private void upstairs() {
        // whoever ran the place
        room(OFFICE, 28, 7, 47, 37, 11, 60);
        steelDoor(33, 7, 61, SOUTH);
        c.fill(30, 7, 50, 34, 7, 50, ModBlocks.STEEL_TABLE.get().defaultBlockState());
        c.prop(ModBlocks.LAB_MONITOR, 31, 8, 50, NORTH);
        seat(32, 7, 49, NORTH);
        for (int x : new int[] {31, 33}) seat(x, 7, 53, SOUTH);
        c.fill(28, 7, 55, 28, 9, 59, Blocks.BOOKSHELF.defaultBlockState());
        for (int z : new int[] {55, 56, 57}) c.prop(ModBlocks.FILING_CABINET, 37, 7, z, WEST);
        for (int x = 30; x <= 35; x++) for (int z = 51; z <= 56; z++) if (c.free(x, 7, z)) c.put(x, 7, z, Blocks.RED_CARPET.defaultBlockState());
        c.growIn(ModBlocks.BLOOD_SPLATTER, 40, 30, 8, 47, 35, 10, 50);
        light(32, 11, 50, EAST); light(32, 11, 57, EAST);
        // where they argued about it
        room(OFFICE, 39, 7, 47, 48, 11, 60);
        hole(44, 7, 61, true, 0, 2);
        for (int z = 50; z <= 57; z++) { for (int x : new int[] {43, 44}) c.prop(ModBlocks.STEEL_TABLE, x, 7, z, EAST); if (r.nextInt(5) > 0) seat(42, 7, z, WEST); if (r.nextInt(5) > 0) seat(45, 7, z, EAST); }
        c.prop(ModBlocks.SURGICAL_TRAY, 43, 8, 53, EAST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 44, 8, 55, EAST);
        c.fill(41, 8, 46, 46, 9, 46, Blocks.WHITE_CONCRETE.defaultBlockState());
        light(43, 11, 50, NORTH); light(43, 11, 56, NORTH);
        // canteen
        room(Looks.LIVING, 28, 7, 68, 48, 11, 79);
        hole(38, 7, 67, true, 1, 3);
        for (int z : new int[] {70, 74}) for (int x : new int[] {31, 38}) for (int i = 0; i < 4; i++) if (r.nextInt(9) > 0) { c.prop(ModBlocks.STEEL_TABLE, x + i, 7, z, NORTH); seat(x + i, 7, z - 1, NORTH); seat(x + i, 7, z + 1, SOUTH); }
        for (int x = 30; x <= 44; x++) c.put(x, 7, 77, ModBlocks.PLATING);
        for (int x : new int[] {32, 36, 40}) c.prop(ModBlocks.SURGICAL_TRAY, x, 8, 77, NORTH);
        for (int x : new int[] {31, 35, 39}) c.tall(ModBlocks.METAL_SHELF, x, 7, 79, NORTH);
        for (int x : new int[] {32, 40, 46}) for (int z : new int[] {71, 76}) light(x, 11, z, EAST);
        c.prop(ModBlocks.GUT_PILE, 39, 8, 74, NORTH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 70, 36, 7, 68, 46, 9, 78);
        // bunks
        room(OFFICE, 28, 7, 81, 48, 11, 91);
        hole(46, 7, 80, true, 1, 3);
        for (int x = 29; x <= 45; x += 4) { c.flat(ModBlocks.PRISON_BUNK, x, 7, 90, SOUTH); c.tall(ModBlocks.LOCKER, x + 1, 7, 91, NORTH); if (r.nextInt(4) > 0 && x < 43) c.flat(ModBlocks.PRISON_BUNK, x, 7, 82, NORTH); }
        for (int x : new int[] {32, 38, 44}) for (int z : new int[] {83, 88}) light(x, 11, z, EAST);
        body(37, 7, 86, EAST);
        litter(5, 28, 7, 81, 48, 91, RUBBISH);
        // lab
        room(Looks.LAB, 72, 7, 47, 92, 11, 60);
        hole(80, 7, 61, true, 1, 3);
        for (int x : new int[] {75, 81, 87}) for (int i = 0; i < 4; i++) { c.prop(ModBlocks.STEEL_TABLE, x + i, 7, 53, NORTH); if (r.nextBoolean()) c.prop(r.nextInt(3) == 0 ? ModBlocks.LAB_MONITOR : ModBlocks.LAB_GLASSWARE, x + i, 8, 53, NORTH); }
        for (int x = 74; x <= 90; x += 4) tank(x, 7, 59);
        for (int z : new int[] {48, 50}) c.tall(ModBlocks.SERVER_RACK, 72, 7, z, EAST);
        for (int x = 74; x < 92; x += 6) for (int z : new int[] {49, 55}) light(x, 11, z, EAST);
        c.growIn(ModBlocks.LACQUER_GROWTH, 160, 80, 7, 54, 92, 11, 60);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 50, 76, 7, 50, 90, 8, 58);
        c.prop(ModBlocks.GUT_PILE, 84, 7, 57, NORTH);
        // the control room, above the hall in front of the lift
        room(FOYER, 50, 7, 68, 70, 11, 73);
        hole(MID, 7, 67, true, 1, 3);
        for (int x = 52; x <= 68; x++) if (Math.abs(x - MID) > 1) c.prop(ModBlocks.CONTROL_CONSOLE, x, 7, 72, NORTH);
        for (int x : new int[] {54, 57, 63, 66}) seat(x, 7, 71, NORTH);
        for (int x : new int[] {50, 70}) for (int z : new int[] {68, 69}) c.tall(ModBlocks.SERVER_RACK, x, 7, z, x == 50 ? EAST : WEST);
        for (int x : new int[] {54, 60, 66}) light(x, 11, 70, EAST);
        body(56, 7, 69, EAST);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 40, 50, 7, 68, 70, 10, 73);
        for (int x = 27; x <= 47; x += 4) if (x != 35 && x != 43 && x != 39) window(x, 8, 45, NORTH);
        for (int x = 71; x <= 91; x += 4) window(x, 8, 45, NORTH);
        for (int z = 46; z <= 90; z += 4) if (z != 62) window(26, 8, z, WEST);
        for (int z = 46; z <= 58; z += 4) window(94, 8, z, EAST);
        for (int x = 27; x <= 47; x += 4) window(x, 8, 93, SOUTH);
    }

    private void tank(int x, int y, int z) {
        int content = r.nextInt(3);
        for (int i = 0; i < 2; i++) c.put(x, y + i, z, Canvas.facing(ModBlocks.SPECIMEN_TANK, NORTH).setValue(com.halcyon.deco.Pair.CELL, i).setValue(SpecimenTank.CONTENT, content));
    }

    /** Everybody who went down passed through here. Not everybody who came up did. */
    private void liftHall() {
        Canvas.Look bad = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, ModBlocks.HAZARD_CONCRETE, ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.CONCRETE, .4f);
        room(bad, 50, 0, 68, 70, 4, 72);
        hole(MID, 0, 67, true, 2, 3);
        room(bad, 52, 0, 75, 68, 5, 83);
        for (int z : new int[] {73, 74}) hole(MID, 0, z, true, 1, 3);
        c.door(ModBlocks.BLAST_DOOR, MID, 0, 73, NORTH);
        c.on(ModBlocks.DOOR_TERMINAL, MID + 3, 1, 72, AttachFace.WALL, NORTH);
        c.on(ModBlocks.DOOR_TERMINAL, MID - 3, 1, 75, AttachFace.WALL, SOUTH);
        c.sign(6, MID - 3, 1, 72, NORTH);
        for (int x : new int[] {MID - 5, MID + 5}) c.on(ModBlocks.ALARM_LIGHT, x, 3, 72, AttachFace.WALL, NORTH);
        for (int x : new int[] {52, 56, 64, 68}) light(x, 4, 70, EAST);
        for (int x : new int[] {52, 53, 54}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 70, NORTH);
        for (int x : new int[] {66, 67, 68}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 70, NORTH);
        for (int x : new int[] {50, 51}) c.prop(ModBlocks.SUPPLY_CRATE, x, 0, 72, NORTH);
        body(56, 0, 69, EAST);
        body(63, 0, 71, WEST);
        c.prop(ModBlocks.GUT_PILE, 65, 0, 68, NORTH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 90, 54, 0, 68, 68, 2, 72);
        // in front of the lift. What came up has started on the walls
        for (int x : new int[] {54, 66}) c.fill(x, 0, 78, x, 5, 78, ModBlocks.STAINED_CONCRETE);
        for (int x : new int[] {56, 64}) for (int z : new int[] {77, 80}) light(x, 5, z, EAST);
        for (int[] at : new int[][] {{52, 82}, {53, 83}, {52, 83}, {52, 81}, {68, 83}, {68, 82}, {67, 83}}) for (int y = 0; y < 1 + r.nextInt(4); y++) c.put(at[0], y, at[1], ModBlocks.FLESH_BLOCK);
        for (int i = 0; i < 26; i++) { int x = r.nextBoolean() ? 51 : 69, y = r.nextInt(5), z = c.between(78, 84); c.put(x, y, z, ModBlocks.FLESH_BLOCK); }
        c.tall(ModBlocks.HANGING_BODY_BAG, 57, 4, 81, NORTH);
        c.tall(ModBlocks.HANGING_BODY_BAG, 65, 4, 76, EAST);
        for (int z = 75; z < 84; z++) for (int x = 59; x <= 61; x++) if (r.nextInt(3) > 0) splat(x, 0, z);
        c.prop(ModBlocks.BONE_PILE, 53, 0, 80, EAST);
        c.prop(ModBlocks.GUT_PILE, 67, 0, 81, WEST);
        c.growIn(ModBlocks.FLESH_GROWTH, 420, 52, 0, 77, 68, 5, 83);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 60, 56, 0, 75, 64, 2, 83);
    }

    /** The winding house on top of the shaft. */
    private void tower() {
        for (int x = 50; x <= 70; x++) for (int z = 74; z <= 94; z++) for (int y = 13; y <= 36; y++) if (x == 50 || x == 70 || z == 74 || z == 94) c.put(x, y, z, r.nextInt(12) == 0 ? ModBlocks.STAINED_CONCRETE : ModBlocks.CONCRETE);
        for (int z = 93; z <= 94; z++) for (int x = 50; x <= 70; x++) c.fill(x, 0, z, x, 13, z, ModBlocks.CONCRETE);
        room(SHED, 51, 7, 75, 69, 12, 92);
        c.fill(51, 11, 75, 69, 35, 92, Canvas.AIR);
        for (int x : new int[] {50, 70}) for (int z = 74; z <= 93; z++) for (int y = 13; y < 36; y++) if (c.at(x, y, z).isAir()) c.put(x, y, z, ModBlocks.CONCRETE);
        c.fill(50, 36, 74, 70, 36, 94, ModBlocks.CONCRETE);
        for (int y : new int[] {17, 34}) for (int x = 49; x <= 71; x++) for (int z = 73; z <= 95; z++) if (x == 49 || x == 71 || z == 73 || z == 95) c.put(x, y, z, r.nextInt(4) == 0 || y > 30 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
        for (int x = 50; x <= 70; x += 5) for (int z : new int[] {73, 95}) c.fill(x, 13, z, x, 37, z, ModBlocks.STAINED_CONCRETE);
        for (int z = 74; z <= 94; z += 5) for (int x : new int[] {49, 71}) c.fill(x, 13, z, x, 37, z, ModBlocks.STAINED_CONCRETE);
        for (int y = 20; y <= 31; y++) for (int i = 0; i < 4; i++) for (int k = 1; k <= 3; k++) { // tall windows all round, most of them broken higher up
            if (i == 0 && k == 0) continue;
            for (int[] at : new int[][] {{51 + i * 5 + k - 1, 74}, {51 + i * 5 + k - 1, 94}, {50, 75 + i * 5 + k - 1}, {70, 75 + i * 5 + k - 1}})
                c.put(at[0], y, at[1], y % 6 == 1 ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(y > 26 ? 3 : 8) == 0 ? Canvas.AIR : PANE);
        }
        hole(MID, 7, 74, true, 1, 3);
        // the winding gear: a drum on two frames, its cables going down through the floor
        for (int x : new int[] {55, 65}) { c.fill(x, 7, 84, x, 12, 90, ModBlocks.PLATING); c.fill(x, 8, 85, x, 11, 85, Canvas.AIR); c.fill(x, 8, 89, x, 11, 89, Canvas.AIR); }
        for (int x = 56; x <= 64; x++) for (int y = 9; y <= 13; y++) for (int z = 85; z <= 89; z++) {
            int a = Math.abs(y - 11), b = Math.abs(z - 87);
            if (a + b <= 3) c.put(x, y, z, x == 56 || x == 64 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : x % 2 == 0 ? Blocks.BLACK_CONCRETE.defaultBlockState() : ModBlocks.RUSTED_PLATING.get().defaultBlockState());
        }
        for (int x : new int[] {59, 61}) c.fill(x, 7, 87, x, 8, 87, Blocks.CHAIN.defaultBlockState());
        for (int x : new int[] {59, 61}) c.fill(x, 14, 87, x, 33, 87, Blocks.CHAIN.defaultBlockState());
        c.fill(56, 34, 86, 64, 34, 88, ModBlocks.RUSTED_PLATING);
        for (int x : new int[] {52, 53}) c.prop(ModBlocks.CONTROL_CONSOLE, x, 7, 80, NORTH);
        for (int z : new int[] {78, 79, 80}) c.prop(ModBlocks.FUSE_BOX, 69, 8, z, WEST);
        c.prop(ModBlocks.CABLE_SPOOL, 67, 7, 77, NORTH);
        c.prop(ModBlocks.WASTE_DRUM, 68, 7, 77, NORTH);
        // a ladder to a walkway under the roof, from which one can see everything and be seen
        c.fill(69, 7, 91, 69, 27, 91, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, WEST));
        for (int x = 51; x <= 69; x++) for (int z = 75; z <= 92; z++) if (x <= 53 || x >= 67 || z <= 77 || z >= 90) { if (!(x == 69 && z == 91) && r.nextInt(30) > 0) c.put(x, 27, z, ModBlocks.GRATE); }
        for (int x = 54; x <= 66; x++) for (int z : new int[] {77, 90}) c.bars(x, 28, z, x, 28, z);
        for (int z = 78; z <= 89; z++) for (int x : new int[] {53, 67}) c.bars(x, 28, z, x, 28, z);
        for (int x : new int[] {54, 66}) for (int z : new int[] {79, 88}) c.on(ModBlocks.FLUORESCENT_LIGHT, x < MID ? 51 : 69, 12, z, AttachFace.WALL, x < MID ? EAST : WEST);
        for (int z : new int[] {80, 86}) for (int x : new int[] {51, 69}) c.on(r.nextInt(3) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, 29, z, AttachFace.WALL, x < MID ? EAST : WEST);
        for (int x : new int[] {50, 70}) for (int z : new int[] {74, 94}) c.on(ModBlocks.ALARM_LIGHT, x, 37, z, AttachFace.FLOOR, NORTH);
        c.growIn(ModBlocks.FLESH_GROWTH, 160, 51, 7, 82, 69, 20, 92);
        c.growIn(ModBlocks.LACQUER_GROWTH, 140, 51, 7, 75, 69, 30, 92);
        c.prop(ModBlocks.BONE_PILE, 54, 28, 91, NORTH);
        body(60, 28, 76, EAST);
    }

    private void roof() {
        for (int[] at : new int[][] {{32, 50}, {40, 76}, {32, 86}, {80, 50}, {86, 74}, {78, 86}}) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 14; y < 17; y++) c.put(at[0] + x, y, at[1] + z, y == 14 ? ModBlocks.PLATING : r.nextInt(5) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
            c.put(at[0], 15, at[1] - 2, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(Fan.FACING, NORTH));
        }
        for (int z = 53; z <= 74; z++) c.put(80, 14, z, r.nextInt(6) == 0 ? ModBlocks.RUSTED_VENT_DUCT : ModBlocks.VENT_DUCT);
        for (int x = 42; x <= 49; x++) c.put(x, 14, 76, ModBlocks.VENT_DUCT);
        c.pipe(ModBlocks.RUSTED_PIPE, 30, 14, 60, 48, 14, 60);
        c.growIn(ModBlocks.LACQUER_GROWTH, 220, 82, 0, 40, 96, 12, 46); // and it has found its way out
        c.growIn(ModBlocks.LACQUER_GROWTH, 160, 95, 0, 44, 96, 12, 70);
        c.fill(25, 7, 92, 25, 14, 92, Canvas.AIR);
        c.put(94, 14, 44, ModBlocks.CONCRETE);
        // the way up from the fire stairs
        c.fill(25, 7, 65, 25, 14, 65, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, WEST));
        c.put(25, 13, 65, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, WEST));
    }

    // ---- around it
    /** Nothing runs until these do, the lift least of all. */
    private void generators() {
        c.fill(5, 0, 50, 19, 5, 62, ModBlocks.CONCRETE);
        room(SHED, 6, 0, 51, 18, 4, 61);
        c.fill(4, 5, 49, 20, 5, 63, ModBlocks.PLATING);
        c.fill(5, 6, 50, 19, 6, 62, ModBlocks.CONCRETE);
        hole(19, 0, 56, false, 1, 3);
        for (int z : new int[] {53, 58}) {
            for (int x = 8; x <= 13; x++) for (int k = 0; k < 2; k++) for (int y = 0; y < 2; y++) c.put(x, y, z + k, y == 0 ? ModBlocks.HAZARD_CONCRETE : x % 3 == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
            for (int k = 0; k < 2; k++) for (int y = 0; y < 2; y++) c.put(14, y, z + k, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(Fan.FACING, EAST));
            c.pipe(ModBlocks.RUSTED_PIPE, 9, 2, z, 9, 4, z);
            c.fill(9, 5, z, 9, 9, z, ModBlocks.RUSTED_PIPE);
        }
        c.prop(ModBlocks.CONTROL_CONSOLE, 17, 0, 51, SOUTH);
        for (int x : new int[] {11, 13, 15}) c.prop(ModBlocks.FUSE_BOX, x, 1, 51, SOUTH);
        for (int z : new int[] {54, 58}) light(16, 4, z, NORTH);
        light(10, 4, 56, NORTH);
        for (int z : new int[] {59, 60, 61}) c.prop(ModBlocks.WASTE_DRUM, 18, 0, z, WEST);
        c.sign(4, 20, 2, 58, EAST);
        c.on(ModBlocks.FLICKERING_LIGHT, 20, 3, 56, AttachFace.WALL, EAST);
        // fuel
        for (int z0 : new int[] {66, 71}) for (int x = 6; x <= 14; x++) for (int y = 0; y < 4; y++) for (int z = -1; z <= 2; z++) {
            boolean corner = (y == 0 || y == 3) && (z == -1 || z == 2);
            if (!corner) c.put(x, y, z0 + z, x == 6 || x == 14 || x == 10 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState());
        }
        c.pipe(ModBlocks.STEEL_PIPE, 12, 0, 63, 12, 0, 64);
        for (int x : new int[] {6, 9, 12, 15}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 75, NORTH);
    }

    private void helipad() {
        for (int x = 6; x <= 22; x++) for (int z = 82; z <= 98; z++) {
            double d = Math.hypot(x - 14, z - 90);
            boolean h = Math.abs(z - 90) <= 3 && (Math.abs(x - 14) == 2 || z == 90 && Math.abs(x - 14) < 2);
            c.put(x, -1, z, h || d > 6.4 && d < 7.6 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState());
        }
        // it came down hard, on its skids, and nobody got out on the near side
        BlockState hull = Blocks.GREEN_TERRACOTTA.defaultBlockState(), dark = Blocks.BLACK_CONCRETE.defaultBlockState(), glass = Blocks.BLACK_STAINED_GLASS.defaultBlockState();
        for (int z = 86; z <= 92; z++) for (int x = 13; x <= 15; x++) for (int y = 1; y <= 3; y++) {
            boolean rim = x != 14 || y != 2;
            if (z == 86 && (y == 3 || y == 1 && x != 14)) continue;
            c.put(x, y, z, !rim && z > 86 && z < 92 ? Canvas.AIR : z <= 87 && y > 1 ? glass : z == 89 && y == 2 && x == 15 ? Canvas.AIR : hull);
        }
        c.put(15, 2, 90, Canvas.AIR);
        for (int z = 93; z <= 98; z++) c.put(14, 3, z, hull);
        for (int y = 3; y <= 5; y++) c.put(14, y, 99, hull);
        c.put(13, 5, 99, ModBlocks.CELL_BARS);
        for (int z = 87; z <= 91; z++) for (int x : new int[] {12, 16}) c.put(x, 0, z, Looks.named("annex_plating_slab"));
        c.put(14, 4, 89, dark);
        for (int i = 1; i <= 6; i++) { c.put(14 - i, 5, 89, Looks.named("annex_plating_slab")); if (i < 3) c.put(14 + i, 5, 89, Looks.named("annex_plating_slab")); c.put(14, 5, 89 - i, Looks.named("annex_plating_slab")); if (i < 5) c.put(14, 5, 89 + i, Looks.named("annex_plating_slab")); }
        c.put(14, 5, 89, dark);
        for (int i = 0; i < 4; i++) c.put(18 + i, 0, 85 + i / 2, Looks.named("annex_plating_slab"));
        body(17, 0, 90, EAST);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 70, 12, 0, 86, 20, 2, 94);
        for (int x : new int[] {5, 23}) for (int z : new int[] {81, 99}) c.on(ModBlocks.ALARM_LIGHT, x, 0, z, AttachFace.FLOOR, NORTH);
    }

    private void mast() {
        int x0 = 106, z0 = 100;
        c.fill(x0 - 4, 0, z0 - 4, x0 + 4, 0, z0 + 4, ModBlocks.CONCRETE);
        for (int y = 1; y < 50; y++) {
            int w = y < 16 ? 3 : y < 33 ? 2 : 1;
            for (int dx : new int[] {-w, w}) for (int dz : new int[] {-w, w}) c.put(x0 + dx, y, z0 + dz, y % 6 == 0 || y == 16 || y == 33 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : BARS);
            if (y % 6 == 0 || y == 16 || y == 33) for (int i = -w; i <= w; i++) for (int k = -w; k <= w; k++) if ((Math.abs(i) == w || Math.abs(k) == w) && c.at(x0 + i, y, z0 + k) != null && !(Math.abs(i) == w && Math.abs(k) == w)) c.put(x0 + i, y, z0 + k, BARS);
        }
        c.fill(x0, 1, z0, x0, 55, z0, BARS);
        c.on(ModBlocks.ALARM_LIGHT, x0, 56, z0, AttachFace.FLOOR, NORTH);
        for (int[] at : new int[][] {{0, 38, -2}, {2, 30, 0}}) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) c.put(x0 + at[0] + (at[0] == 0 ? i : 1), at[1] + k, z0 + at[2] + (at[0] == 0 ? 0 : i), Blocks.WHITE_CONCRETE.defaultBlockState());
        c.fill(x0 - 9, 0, z0 - 3, x0 - 6, 2, z0 + 1, ModBlocks.PLATING);
        c.prop(ModBlocks.FUSE_BOX, x0 - 7, 1, z0 - 4, NORTH);
    }

    /** @param half how much of its load bed's cover is left */
    private void truck(int x0, int z0, boolean alongX, int half, Block paint, Block canvas) {
        for (int l = 0; l < 9; l++) for (int s = 0; s < 4; s++) for (int y = 0; y < 4; y++) {
            int x = alongX ? x0 + l : x0 + s, z = alongX ? z0 + s : z0 + l;
            boolean side = s == 0 || s == 3;
            BlockState b = null;
            if (y == 0) b = side ? l == 1 || l == 5 || l == 7 ? Blocks.BLACK_CONCRETE.defaultBlockState() : null : ModBlocks.RUSTED_PLATING.get().defaultBlockState();
            else if (l < 3) b = y == 3 ? l == 0 ? null : paint.defaultBlockState() : y == 2 ? l == 0 ? null : l == 1 && !side ? Blocks.BLACK_STAINED_GLASS.defaultBlockState() : side && l == 1 ? Blocks.BLACK_STAINED_GLASS.defaultBlockState() : paint.defaultBlockState() : paint.defaultBlockState();
            else if (l > 3) b = y == 1 ? side || l == 8 ? paint.defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState() : half == 0 ? null : y == 3 || side ? y == 2 && l > 4 && l < 8 && r.nextInt(5) == 0 ? null : canvas.defaultBlockState() : null;
            if (b != null) c.put(x, y, z, b);
        }
    }

    private void container(int x0, int y0, int z0, boolean alongX, Block colour, boolean open) {
        for (int l = 0; l < 9; l++) for (int s = 0; s < 4; s++) for (int y = 0; y < 3; y++) {
            boolean in = l > 0 && l < 8 && s > 0 && s < 3 && y > 0 && y < 2 || open && l == 0 && s > 0 && s < 3 && y > 0 && y < 2;
            c.put(alongX ? x0 + l : x0 + s, y0 + y, alongX ? z0 + s : z0 + l, in ? Canvas.AIR : r.nextInt(9) == 0 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : colour.defaultBlockState());
        }
    }

    private void vehicles() {
        truck(100, 50, false, 1, Blocks.GREEN_TERRACOTTA, Blocks.GRAY_WOOL);
        truck(106, 47, false, 0, Blocks.GREEN_TERRACOTTA, Blocks.GRAY_WOOL);
        truck(100, 79, true, 1, Blocks.CYAN_TERRACOTTA, Blocks.LIGHT_GRAY_WOOL);
        container(111, 0, 62, false, Blocks.RED_TERRACOTTA, true);
        container(107, 0, 62, false, Blocks.BLUE_TERRACOTTA, false);
        container(109, 3, 62, false, Blocks.BROWN_TERRACOTTA, false);
        container(98, 0, 88, true, Blocks.ORANGE_TERRACOTTA, true);
        for (int[] at : new int[][] {{98, 72}, {100, 73}, {98, 75}, {99, 72}}) c.prop(r.nextBoolean() ? ModBlocks.LOADED_PALLET : ModBlocks.PALLET_STACK, at[0], 0, at[1], EAST);
        c.prop(ModBlocks.SPECIMEN_CRATE, 97, 0, 86, WEST);
        c.prop(ModBlocks.CABLE_SPOOL, 104, 0, 74, NORTH);
        truck(66, 22, true, 1, Blocks.GREEN_TERRACOTTA, Blocks.GRAY_WOOL); // stopped on its way out
    }

    private void tent(int x0, int z0) {
        BlockState cloth = Blocks.WHITE_WOOL.defaultBlockState(), old = Blocks.LIGHT_GRAY_WOOL.defaultBlockState();
        for (int z = z0; z < z0 + 9; z++) for (int x = 0; x < 7; x++) {
            int top = 3 + Math.min(1, Math.min(x, 6 - x));
            c.put(x0 + x, top, z, r.nextInt(9) == 0 ? Canvas.AIR : r.nextInt(3) == 0 ? old : cloth);
            if (x == 0 || x == 6) for (int y = 0; y < 3; y++) c.put(x0 + x, y, z, r.nextInt(8) == 0 ? Canvas.AIR : r.nextInt(3) == 0 ? old : cloth);
            else if (z == z0) for (int y = 0; y <= 3; y++) c.put(x0 + x, y, z, r.nextInt(8) == 0 ? Canvas.AIR : cloth);
            c.put(x0 + x, -1, z, ModBlocks.TILES);
            if (x > 0 && x < 6 && z > z0) c.put(x0 + x, 0, z, Canvas.AIR);
        }
        for (int z = z0 + 2; z < z0 + 8; z += 3) for (int x : new int[] {1, 5}) { if (r.nextInt(3) > 0) c.flat(ModBlocks.GURNEY, x0 + x, 0, z, NORTH); else body(x0 + x, 0, z, NORTH); }
        c.tall(ModBlocks.IV_STAND, x0 + 3, 0, z0 + 1, SOUTH);
        light(x0 + 3, 3, z0 + 4, NORTH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 40, x0 + 1, 0, z0 + 1, x0 + 5, 1, z0 + 9);
    }

    private void yard() {
        tent(30, 24);
        tent(40, 24);
        for (int i = 0; i < 9; i++) body(29 + i * 2, 0, 36 + r.nextInt(2), NORTH); // laid out in rows, and then they stopped laying them out
        for (int i = 0; i < 6; i++) body(30 + i * 2, 0, 40, NORTH);
        litter(5, 26, 0, 34, 48, 43, List.of(ModBlocks.BODY_BAG));
        for (int[] at : new int[][] {{46, 14}, {74, 36}, {20, 38}, {100, 38}, {22, 78}, {98, 98}, {30, 100}, {84, 30}}) { // floodlights
            c.fill(at[0], 0, at[1], at[0], 6, at[1], BARS);
            c.put(at[0], 7, at[1], ModBlocks.PLATING);
            c.on(r.nextInt(4) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, at[0], 6, at[1] - 1, AttachFace.WALL, NORTH);
            c.put(at[0], 6, at[1], ModBlocks.PLATING);
        }
        for (int[] at : new int[][] {{-3, 28}, {4, 32}, {-6, 36}}) c.prop(ModBlocks.WARNING_CONE, MID + at[0], 0, at[1], NORTH);
        body(MID + 3, 0, 27, EAST);
        body(MID - 2, 0, 35, NORTH);
        for (int z = 24; z < 39; z++) for (int x = MID; x <= MID + 1; x++) if (r.nextInt(3) > 0) splat(x + (z > 32 ? 0 : 1), 0, z);
        litter(16, 4, 0, 34, 116, 106, List.of(ModBlocks.TRASH_BAGS, ModBlocks.CARDBOARD_BOXES, ModBlocks.WARNING_CONE, ModBlocks.WOODEN_PALLET));
        c.growIn(ModBlocks.BLOOD_SPLATTER, 300, 28, 0, 32, 80, 0, 44);
    }

    // ---- what is in it
    /** One of these as the world gets it: dressed, dark until the generators run, and with something in its lockers. */
    record Plan(Canvas canvas, List<BlockPos> lamps, List<Furnishing.Find> finds, int boxes) {}

    static final int FUSES = 2;
    private record Key(long seed, BlockPos corner) {}
    private static final java.util.LinkedHashMap<Key, Plan> DRAWN = new java.util.LinkedHashMap<>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Key, Plan> eldest) { return size() > 4; }
    };

    static Plan plan(long worldSeed, BlockPos corner) {
        synchronized (DRAWN) {
            return DRAWN.computeIfAbsent(new Key(worldSeed, corner), k -> furnish(RandomSource.create(net.minecraft.util.Mth.getSeed(corner) ^ worldSeed * 0x9E3779B97F4A7C15L)));
        }
    }

    /** The generator house with all that is in it, its roof and its walls. */
    static boolean generators(int x, int y, int z) { return x >= 4 && x <= 20 && y >= -1 && y <= 9 && z >= 49 && z <= 63; }

    private static boolean generatorHouse(int x, int z) { return x < 22 && z >= 48 && z <= 64; }

    static Plan furnish(RandomSource r) {
        Canvas c = make(r);
        List<BlockPos> lamps = new java.util.ArrayList<>(), boxes = new java.util.ArrayList<>();
        java.util.Set<BlockPos> reached = reach(c);
        for (int y = 0; y <= H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            BlockState state = c.at(x, y, z);
            if (state == null || state.isAir()) continue;
            if (state.getBlock() instanceof com.halcyon.deco.Lamp lamp && lamp.kind() != com.halcyon.deco.Lamp.Kind.ALARM && !(x == 20 && z == 56)) { // the one over that door shows where to go
                c.put(x, y, z, state.setValue(com.halcyon.deco.Lamp.DEAD, true).setValue(com.halcyon.deco.Lamp.LIT, false));
                lamps.add(new BlockPos(x, y, z));
            }
            if (state.getBlock() instanceof com.halcyon.deco.Storage store && store.newBlockEntity(BlockPos.ZERO, state) != null) {
                boxes.add(new BlockPos(x, y, z));
                net.minecraft.nbt.CompoundTag t = c.data(x, y, z);
                t.putString("id", "halcyon:storage");
                t.putString("LootTable", "halcyon:annex/surface");
                t.putLong("LootTableSeed", r.nextLong() | 1);
            }
        }
        net.minecraft.nbt.CompoundTag console = c.data(17, 0, 51), out = c.data(MID - 3, 1, 75), panel = c.data(MID + 3, 1, LIFT.getZ() - 4);
        console.putString("id", "halcyon:terminal");
        console.putBoolean("Breaker", true);
        out.putString("id", "halcyon:terminal");
        out.putBoolean("Free", true);
        for (int x = MID - 1; x <= MID + 1; x++) if (c.at(x, 0, 73).getBlock() instanceof com.halcyon.deco.SlidingDoor door && door.newBlockEntity(BlockPos.ZERO, c.at(x, 0, 73)) != null) {
            c.data(x, 0, 73).putString("id", "halcyon:sliding_door");
            c.data(x, 0, 73).putString("Needs", "power");
        }
        c.on(ModBlocks.LIFT_PANEL, MID + 3, 1, LIFT.getZ() - 4, AttachFace.WALL, NORTH);
        panel.putString("id", "halcyon:lift_panel");
        panel.putInt("Lift", -1);
        panel.putBoolean("Site", true);

        List<Furnishing.Find> finds = new java.util.ArrayList<>();
        List<BlockPos> near = new java.util.ArrayList<>(boxes);
        near.removeIf(at -> generatorHouse(at.getX(), at.getZ()) || at.getZ() >= 68 && at.getX() >= 49 && at.getX() <= 71 && at.getY() < 6 // behind the door they are for
                || BlockPos.betweenClosedStream(at.offset(-1, -1, -1), at.offset(1, 0, 1)).noneMatch(reached::contains));
        java.util.Collections.shuffle(near, new java.util.Random(r.nextLong()));
        for (BlockPos at : near) if (at.getX() > 66 && at.getZ() < 20) { hide(c, finds, "flashlight", at, "guard post"); break; }
        for (int apart = 34; finds.size() < 1 + FUSES && apart > 0; apart -= 8) for (BlockPos at : near) {
            int far = apart;
            if (finds.size() < 1 + FUSES && at.getZ() > 20 && finds.stream().noneMatch(f -> f.at().closerThan(at, far))) hide(c, finds, "fuse", at, "");
        }
        c.join();
        return new Plan(c, lamps, finds, boxes.size());
    }

    private static void hide(Canvas c, List<Furnishing.Find> finds, String item, BlockPos at, String room) {
        net.minecraft.nbt.CompoundTag t = c.data(at.getX(), at.getY(), at.getZ()), thing = new net.minecraft.nbt.CompoundTag();
        thing.putByte("Slot", (byte) (9 + c.random.nextInt(9)));
        thing.putString("id", "halcyon:" + item);
        thing.putInt("count", 1);
        net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
        items.add(thing);
        t.remove("LootTable");
        t.remove("LootTableSeed");
        t.put("Items", items);
        finds.add(new Furnishing.Find(item, at, -1, room));
    }

    /** Stands one in the world as it is. The corner is the north west one, one above the ground. The lift puts itself in, see {@link com.halcyon.lift.LiftPanelEntity}. */
    public static void stand(net.minecraft.server.level.ServerLevel level, BlockPos corner) {
        Canvas c = plan(level.getSeed(), corner).canvas;
        ready(level, corner, c);
        c.place(level, corner, net.minecraft.world.level.block.Rotation.NONE, true);
        c.data.forEach((at, tag) -> {
            net.minecraft.world.level.block.entity.BlockEntity e = level.getBlockEntity(corner.offset(at));
            if (e == null) return;
            e.loadWithComponents(tag, level.registryAccess());
            e.setChanged();
            if (tag.contains("Site")) e.onLoad();
        });
    }

    /** On land that is there already, such as a map somebody built: what grew or rose in it goes, and it does not stand on nothing. */
    private static void ready(net.minecraft.server.level.ServerLevel level, BlockPos corner, Canvas c) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            int top = Math.max(H, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, corner.getX() + x, corner.getZ() + z) - corner.getY());
            for (int y = -c.deep; y <= top; y++) if (c.at(x, y, z) == null && !level.isEmptyBlock(pos.setWithOffset(corner, x, y, z))) level.setBlock(pos, Canvas.AIR, quiet);
            for (int y = -c.deep - 1; y > -48; y--) {
                BlockState under = level.getBlockState(pos.setWithOffset(corner, x, y, z));
                if (level.isOutsideBuildHeight(pos) || !under.isAir() && under.getFluidState().isEmpty() && under.isFaceSturdy(level, pos, Direction.UP)) break;
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), quiet);
            }
        }
    }

    /** For commands: puts someone in front of one of the boxes that hold what is needed, or of the console, or into one of the rooms. */
    public static int visit(net.minecraft.server.level.ServerPlayer player, String name, int which) {
        Site[] near = new Site[1];
        com.halcyon.lift.Lifts.get(player.server).sites(player.level(), (id, lift) -> { if (lift.atY(0).closerThan(player.blockPosition().atY(0), 300)) near[0] = new Site(player.serverLevel(), id, lift.subtract(LIFT)); });
        Site site = near[0];
        if (site == null) return 0;
        if (name.equals("chase")) return Chase.start(player, site);
        if (name.equals("hold")) return Hold.start(player, site);
        if (name.equals("tamper")) return Tamper.start(player, site);
        Plan plan = site.plan();
        int[] room = PLACES.get(name.replace('_', ' '));
        BlockPos to = room != null ? new BlockPos(room[0], room[1], room[2]) : name.equals("console") ? new BlockPos(17, 0, 51) : name.equals("panel") ? new BlockPos(MID + 3, 1, LIFT.getZ() - 4) : name.equals("find") && which < plan.finds.size() ? plan.finds.get(which).at() : null;
        if (to == null) return 0;
        if (name.equals("find")) com.halcyon.Halcyon.LOGGER.info("CHECK find {} is {} at {}", which, plan.finds.get(which).item(), to.toShortString());
        BlockPos stand = room != null ? to : null;
        java.util.Set<BlockPos> reached = room != null ? java.util.Set.of() : reach(plan.canvas);
        for (Direction side : Direction.Plane.HORIZONTAL) for (int y = -1; y <= 0; y++) if (stand == null && reached.contains(to.relative(side).above(y))) stand = to.relative(side).above(y);
        if (stand == null) return 0;
        net.minecraft.world.phys.Vec3 feet = net.minecraft.world.phys.Vec3.atBottomCenterOf(site.corner().offset(stand)), look = net.minecraft.world.phys.Vec3.atCenterOf(site.corner().offset(to)).subtract(feet.add(0, 1.62, 0));
        player.teleportTo(player.serverLevel(), feet.x, feet.y, feet.z, room != null ? 0 : (float) Math.toDegrees(Math.atan2(-look.x, look.z)), room != null ? 0 : (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        return 1;
    }

    // ---- checks
    static final java.util.Map<String, int[]> PLACES = new java.util.LinkedHashMap<>();
    static {
        Object[] all = {"gate", 60, 0, 4, "guard post", 72, 0, 13, "foyer", 53, 0, 50, "gallery", 60, 7, 58, "offices", 40, 0, 52, "ward", 82, 0, 53, "security", 31, 0, 76, "lockers", 47, 0, 77, "records", 30, 0, 86, "loading bay", 90, 0, 75, "lift hall", 60, 0, 70,
                "lift", 60, 0, 81, "director", 32, 7, 58, "meeting", 41, 7, 55, "canteen", 46, 7, 74, "bunks", 34, 7, 86, "lab", 78, 7, 56, "control room", 60, 7, 70, "bay gallery", 80, 7, 69, "winding house", 60, 7, 80, "tower walk", 52, 28, 84, "roof", 60, 14, 60,
                "generators", 16, 0, 56, "helipad", 20, 0, 92, "mast", 100, 0, 104, "fire stairs", 24, 7, 64, "truck yard", 104, 0, 70};
        for (int i = 0; i < all.length; i += 4) PLACES.put((String) all[i], new int[] {(int) all[i + 1], (int) all[i + 2], (int) all[i + 3]});
    }

    private static boolean open(Canvas c, int x, int y, int z) {
        BlockState s = c.at(x, y, z);
        return s == null ? y > 14 && x >= 0 && x < W && z >= 0 && z < D : (s.getBlock() instanceof com.halcyon.deco.SlidingDoor || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() || s.is(Blocks.LADDER) || s.is(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE) || s.is(Blocks.RED_CARPET));
    }

    /** For commands: how far the nearest one is, from many places over the world. */
    public static int near(net.minecraft.server.level.ServerLevel level, int many) {
        var one = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getHolderOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, com.halcyon.Halcyon.id("annex")));
        int n = 0;
        double sum = 0;
        for (int i = 0; i < many; i++) {
            BlockPos from = new BlockPos((i % 5 - 2) * 5000, 80, (i / 5 % 5 - 2) * 5000);
            var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(one), from, 100, false);
            double far = found == null ? -1 : Math.sqrt(found.getFirst().atY(80).distSqr(from));
            com.halcyon.Halcyon.LOGGER.info("SURFACE from {} {} to {}: {}, {}", from.getX(), from.getZ(), found == null ? "none" : found.getFirst().toShortString(), Math.round(far), found == null ? "" : level.getBiome(found.getFirst().atY(80)).getRegisteredName());
            if (found != null) { n++; sum += far; }
        }
        com.halcyon.Halcyon.LOGGER.info("SURFACE {} of {} found, {} away on average", n, many, n == 0 ? 0 : Math.round(sum / n));
        return n;
    }

    /** For commands: how many of them ("annex" or "ruin") the world will have within a border this many blocks across, and how far each is from the next. */
    public static int count(net.minecraft.server.level.ServerLevel level, String name, int across) {
        var sets = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var set = sets.get(com.halcyon.Halcyon.id(name));
        if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) return 0;
        var structure = set.structures().getFirst().structure().value();
        var source = level.getChunkSource();
        int reach = across / 32, cells = Math.floorDiv(reach, spread.spacing()) + 1;
        java.util.List<BlockPos> all = new java.util.ArrayList<>();
        long start = System.nanoTime();
        for (int i = -cells; i <= cells; i++) for (int k = -cells; k <= cells; k++) {
            var chunk = spread.getPotentialStructureChunk(level.getSeed(), i * spread.spacing(), k * spread.spacing());
            if (Math.abs(chunk.x) > reach || Math.abs(chunk.z) > reach) continue;
            var context = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), source.getGenerator(), source.getGenerator().getBiomeSource(), source.randomState(), level.getStructureManager(), level.getSeed(), chunk, level, structure.biomes()::contains);
            structure.findValidGenerationPoint(context).ifPresent(stub -> all.add(stub.position()));
        }
        double sum = 0, least = Double.MAX_VALUE;
        for (BlockPos one : all) {
            double next = Double.MAX_VALUE;
            for (BlockPos other : all) if (other != one) next = Math.min(next, Math.sqrt(other.atY(0).distSqr(one.atY(0))));
            if (all.size() > 1) { sum += next; least = Math.min(least, next); }
        }
        com.halcyon.Halcyon.LOGGER.info("SURFACE count {}: {} within {} across, spacing {} separation {}, next one {} away on average, at least {}, in {} ms: {}", name, all.size(), across, spread.spacing(), spread.separation(),
            all.size() > 1 ? Math.round(sum / all.size()) : -1, all.size() > 1 ? Math.round(least) : -1, (System.nanoTime() - start) / 1000000, all.stream().map(BlockPos::toShortString).toList());
        return all.size();
    }

    /** For commands: takes someone high above the nearest one the world has. */
    public static int to(net.minecraft.server.level.ServerPlayer player) {
        var level = player.serverLevel();
        var one = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getHolderOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, com.halcyon.Halcyon.id("annex")));
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(one), player.blockPosition(), 100, false);
        if (found == null) return 0;
        com.halcyon.Halcyon.LOGGER.info("SURFACE nearest at {}", found.getFirst().toShortString());
        player.teleportTo(level, found.getFirst().getX() + 8.5, 200, found.getFirst().getZ() + 8.5, 0, 60);
        return 1;
    }

    /** Everywhere someone can walk or climb to from the gate, with every door open. */
    private static java.util.Set<BlockPos> reach(Canvas c) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
        next.add(new BlockPos(MID, 0, 4));
        seen.add(next.peek());
        while (!next.isEmpty()) {
            BlockPos at = next.poll();
            boolean ladder = c.at(at.getX(), at.getY(), at.getZ()) instanceof BlockState on && on.is(Blocks.LADDER);
            List<BlockPos> to = new java.util.ArrayList<>();
            if (ladder) { to.add(at.above()); to.add(at.below()); }
            for (Direction side : Direction.Plane.HORIZONTAL) for (int up = open(c, at.getX(), at.getY() + 2, at.getZ()) ? 1 : 0; up >= -3; up--) {
                BlockPos p = at.relative(side).above(up);
                if (!open(c, p.getX(), p.getY(), p.getZ())) break;
                boolean headroom = true;
                for (int y = p.getY() + 1; y <= Math.max(at.getY(), p.getY()) + 1; y++) headroom &= open(c, p.getX(), y, p.getZ());
                if (headroom && (!open(c, p.getX(), p.getY() - 1, p.getZ()) || c.at(p.getX(), p.getY(), p.getZ()) instanceof BlockState in && in.is(Blocks.LADDER))) { to.add(p); break; }
            }
            for (BlockPos p : to) if (open(c, p.getX(), p.getY(), p.getZ()) && open(c, p.getX(), p.getY() + 1, p.getZ()) && seen.add(p)) next.add(p);
        }
        return seen;
    }

    /** Whether someone who comes in by the gate can get to every room without breaking anything, over so many dressings. */
    public static int test(int many) {
        int wrong = 0;
        for (int seed = 0; seed < many; seed++) {
            Plan plan = furnish(RandomSource.create(seed));
            Canvas c = plan.canvas;
            if (plan.finds.size() != 1 + FUSES) { wrong++; com.halcyon.Halcyon.LOGGER.info("SURFACE WRONG {}: only {} of what is needed, {} boxes", seed, plan.finds.size(), plan.boxes); }
            java.util.Set<BlockPos> seen = reach(c);
            for (var place : PLACES.entrySet()) {
                int[] p = place.getValue();
                if (seen.stream().noneMatch(q -> Math.abs(q.getX() - p[0]) <= 1 && q.getY() == p[1] && Math.abs(q.getZ() - p[2]) <= 1)) { wrong++; com.halcyon.Halcyon.LOGGER.info("SURFACE WRONG {}: no way to the {}", seed, place.getKey()); }
            }
        }
        com.halcyon.Halcyon.LOGGER.info("SURFACE {} dressings, {} things wrong", many, wrong);
        return wrong;
    }
}
