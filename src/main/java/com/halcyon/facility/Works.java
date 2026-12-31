package com.halcyon.facility;

import static com.halcyon.facility.Quarters.RUBBISH;
import static com.halcyon.facility.Quarters.room;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Fan;
import com.halcyon.deco.Pair;
import com.halcyon.deco.SpecimenTank;
import com.halcyon.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** The third floor: water, steam and what is left of the reactor. */
final class Works {
    private Works() {}

    /** Waist deep until the pumps run. A walkway on one side has come down in places. */
    static Canvas tunnel(RandomSource r) {
        Canvas c = room(Looks.WORKS, 9, 5, 21, 3, r, NORTH, SOUTH);
        c.fill(0, -3, 1, 8, -3, 19, ModBlocks.GRIMY_TILES);
        c.fill(0, -2, 1, 8, -1, 19, Blocks.WATER.defaultBlockState());
        for (int z = 1; z < 20; z++) for (int x = 3; x <= 5; x++) if (r.nextInt(z > 8 && z < 13 ? 2 : 9) > 0) c.put(x, -1, z, ModBlocks.GRATE);
        for (int z : new int[] {4, 10, 16}) { for (int x : new int[] {0, 8}) for (int y = -2; y < 5; y++) c.put(x, y, z, y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.STAINED_CONCRETE); c.fill(1, 4, z, 7, 4, z, ModBlocks.STAINED_CONCRETE); }
        c.pipe(ModBlocks.RUSTED_PIPE, 1, 3, 0, 1, 3, 20);
        c.pipe(ModBlocks.STEEL_PIPE, 7, 3, 0, 7, 3, 20);
        c.put(7, 3, 12, ModBlocks.BURST_PIPE);
        for (int z = 1; z < 21; z += 3) c.lamp(4, 4, z, NORTH);
        c.grow(ModBlocks.LACQUER_GROWTH, 50, 7, 14, 2.4);
        c.grow(ModBlocks.FLESH_GROWTH, 40, 1, 8, 2);
        return c;
    }

    static Canvas valves(RandomSource r) {
        Canvas c = room(Looks.PLANT, 15, 6, 13, r, NORTH, EAST);
        for (int x = 1; x < 14; x += 3) {
            boolean bad = r.nextInt(3) == 0;
            for (int z : new int[] {11, 12}) c.pipe(bad ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE, x, 0, z, x, 5, z);
            c.put(x, 1, 11, ModBlocks.RUSTED_PLATING);
            c.prop(ModBlocks.FUSE_BOX, x, 1, 10, NORTH);
            if (bad) c.put(x, 3, 11, ModBlocks.BURST_PIPE);
        }
        c.pipe(ModBlocks.STEEL_PIPE, 0, 4, 11, 14, 4, 11);
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 2, 12, 14, 2, 12);
        for (int z : new int[] {4, 6, 8}) c.pipe(z == 6 ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE, 0, z / 2 + 1, z, 5, z / 2 + 1, z);
        for (int z : new int[] {4, 6, 8}) c.pipe(ModBlocks.STEEL_PIPE, 5, 0, z, 5, z / 2 + 1, z);
        for (int x = 0; x < 15; x++) c.put(x, -1, 9, ModBlocks.GRATE);
        c.prop(ModBlocks.CONTROL_CONSOLE, 9, 0, 6, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 10, 0, 6, NORTH);
        for (int z : new int[] {0, 1}) c.prop(ModBlocks.WASTE_DRUM, 0, 0, z, EAST);
        c.lamps(5, 4, 4, EAST);
        c.on(ModBlocks.ALARM_LIGHT, 13, 3, 0, AttachFace.WALL, SOUTH);
        c.grow(ModBlocks.FLESH_GROWTH, 60, 3, 9, 2.2);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 8, 4, 2);
        return c;
    }

    static Canvas turbines(RandomSource r) {
        Canvas c = room(Looks.PLANT, 21, 9, 21, r, NORTH, SOUTH, EAST);
        for (int x0 : new int[] {4, 14}) for (int z = 3; z <= 17; z++) { // drums on their sides
            boolean rib = z % 4 == 3 || z == 17, gap = x0 == 14 && z >= 9 && z <= 11;
            for (int x = x0 - 2; x <= x0 + 2; x++) for (int y = 0; y < 5; y++) {
                int a = Math.abs(x - x0), b = Math.abs(y - 2);
                if (a + b > (rib ? 4 : 3) || gap && y > 1 && x < x0 + 1) continue;
                c.put(x, y, z, y == 0 ? ModBlocks.HAZARD_CONCRETE : rib ? ModBlocks.PLATING : gap || r.nextInt(6) == 0 ? ModBlocks.DENTED_PLATING : r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
            }
            if (z % 4 == 1) c.pipe(ModBlocks.STEEL_PIPE, x0, 5, z, x0, 8, z);
        }
        for (int x0 : new int[] {4, 14}) for (int i = -1; i <= 1; i++) for (int y = 1; y <= 3; y++) c.put(x0 + i, y, 2, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(Fan.FACING, NORTH));
        c.fill(7, 5, 0, 11, 5, 20, ModBlocks.GRATE); // a walkway over the middle
        for (int z = 0; z < 21; z++) for (int x : new int[] {7, 11}) c.bars(x, 6, z, x, 6, z);
        for (int z = 2; z < 20; z += 4) { for (int x : new int[] {7, 11}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 4, z, AttachFace.CEILING, NORTH); c.lamp(9, 4, z + 1, NORTH); c.lamp(9, 8, z, NORTH); c.on(ModBlocks.FLUORESCENT_LIGHT, 0, 4, z, AttachFace.WALL, EAST); if (z != 10) c.on(ModBlocks.FLUORESCENT_LIGHT, 20, 4, z, AttachFace.WALL, WEST); }
        for (int y = 0; y < 6; y++) c.put(0, y, 19, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, EAST));
        c.fill(1, 5, 18, 6, 5, 20, ModBlocks.GRATE);
        c.fill(7, 6, 18, 7, 6, 20, Canvas.AIR);
        for (int x = 1; x < 7; x++) c.bars(x, 6, 18, x, 6, 18);
        c.prop(ModBlocks.CONTROL_CONSOLE, 18, 0, 3, WEST);
        c.flat(ModBlocks.BODY_BAG, 9, 0, 12, NORTH);
        c.prop(ModBlocks.GUT_PILE, 12, 0, 10, NORTH);
        c.grow(ModBlocks.FLESH_GROWTH, 80, 14, 10, 2.4);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 10, 10, 3);
        c.litter(5, List.of(ModBlocks.CABLE_SPOOL, ModBlocks.WARNING_CONE, ModBlocks.WASTE_DRUM));
        return c;
    }

    /** A pit with the reactor standing in it, and a ring to walk round. Big enough for something to charge. */
    static Canvas reactor(RandomSource r) {
        Canvas c = room(Looks.PLANT, 29, 14, 29, 6, r, NORTH, SOUTH);
        for (int x = 0; x < 29; x++) for (int z = 0; z < 29; z++) {
            double d = Math.hypot(x - 14, z - 14);
            if (d < 9.5) {
                c.fill(x, -6, z, x, -1, z, d > 8.5 ? ModBlocks.STAINED_CONCRETE : ModBlocks.RUSTED_PLATING);
                if (d <= 8.5) c.fill(x, -5, z, x, -1, z, Canvas.AIR);
                if (d <= 8.5) c.put(x, -5, z, d > 4 && r.nextInt(5) > 0 ? Blocks.WATER.defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState());
            } else if (Math.hypot(Math.max(0, Math.abs(x - 14) - 1), Math.max(0, Math.abs(z - 14) - 1)) < 9.5 && Math.abs(x - 14) > 1 && r.nextInt(14) > 0) c.bars(x, 0, z, x, 0, z);
            if (d < 3.6) for (int y = -5; y < 0; y++) { // the core, cracked and still hot
                boolean rim = d > 2.5, band = y % 4 == 0 || y == -1 || y == -5;
                BlockState hot = r.nextInt(3) == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
                c.put(x, y, z, !rim ? hot : band ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : r.nextInt(4) == 0 ? hot : (r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : r.nextInt(5) == 0 ? ModBlocks.DENTED_PLATING : ModBlocks.PLATING).get().defaultBlockState());
            }
        }
        for (int i = 4; i < 25; i++) if (Math.abs(i - 14) > 3) { for (int k = 13; k <= 15; k++) { c.put(k, -1, i, ModBlocks.GRATE); } if (Math.hypot(0, i - 14) < 9) { c.bars(12, 0, i, 12, 0, i); c.bars(16, 0, i, 16, 0, i); } }
        for (int z = 6; z <= 22; z++) for (int x : new int[] {12, 16}) if (Math.abs(z - 14) > 3) c.put(x, -1, z, ModBlocks.GRATE);
        for (int k : new int[] {13, 15}) { c.pipe(ModBlocks.STEEL_PIPE, k, 11, 14, k, 13, 14); c.pipe(ModBlocks.RUSTED_PIPE, 14, 9, k < 14 ? 0 : 18, 14, 9, k < 14 ? 10 : 28); }
        c.pipe(ModBlocks.STEEL_PIPE, 0, 9, 14, 10, 9, 14);
        c.pipe(ModBlocks.STEEL_PIPE, 18, 9, 14, 28, 9, 14);
        for (int x : new int[] {2, 26}) for (int z : new int[] {2, 26}) c.fill(x, 0, z, x, 13, z, ModBlocks.STAINED_CONCRETE);
        for (int i = 4; i < 26; i += 4) for (int[] at : new int[][] {{0, i}, {28, i}}) for (int y : new int[] {3, 8}) c.on(r.nextInt(6) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, at[0], y, at[1], AttachFace.WALL, at[0] == 0 ? EAST : WEST);
        for (int i = 6; i < 26; i += 8) { c.on(ModBlocks.FLUORESCENT_LIGHT, i, 5, 0, AttachFace.WALL, SOUTH); c.on(ModBlocks.FLUORESCENT_LIGHT, i, 5, 28, AttachFace.WALL, NORTH); }
        for (int x : new int[] {10, 18}) for (int z : new int[] {1, 27}) c.on(ModBlocks.ALARM_LIGHT, x, 3, z == 1 ? 0 : 28, AttachFace.WALL, z == 1 ? SOUTH : NORTH);
        for (int x : new int[] {4, 6}) c.prop(ModBlocks.CONTROL_CONSOLE, x, 0, 26, NORTH);
        c.tall(ModBlocks.REACTOR_CONSOLE, 5, 0, 26, NORTH);
        c.marks.add(new Canvas.Mark("paunch", new net.minecraft.core.BlockPos(14, 0, 14))); // what sits where the rest of the reactor was
        for (int x : new int[] {6, 22}) { // and a way out again for whoever falls in
            for (int y = -4; y < 0; y++) c.put(x, y, 14, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, x < 14 ? EAST : WEST));
            c.put(x < 14 ? 4 : 24, 0, 14, Canvas.AIR);
        }
        c.marks.add(new Canvas.Mark("reactor", new net.minecraft.core.BlockPos(5, 0, 26)));
        for (int x = 3; x <= 7; x++) c.put(x, -1, 24, ModBlocks.HAZARD_CONCRETE);
        for (int x : new int[] {21, 22, 23}) c.prop(ModBlocks.WASTE_DRUM, x, 0, 27, NORTH);
        for (int z : new int[] {8, 9, 20}) c.tall(ModBlocks.GAS_CYLINDERS, 27, 0, z, WEST);
        c.grow(ModBlocks.FLESH_GROWTH, 160, 22, 8, 4);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 8, 22, 3);
        c.litter(6, List.of(ModBlocks.BODY_BAG, ModBlocks.CONCRETE_BARRIER, ModBlocks.CABLE_SPOOL, ModBlocks.GUT_PILE));
        return c;
    }

    /** Narrow ways between banks of pipe, cut anew every time. Always all of one piece. */
    static Canvas maze(RandomSource r) {
        int n = 5, step = 4, size = n * step - 1;
        Canvas c = room(Looks.WORKS, size, 4, size, r, NORTH, SOUTH);
        boolean[][] seen = new boolean[n][n], openEast = new boolean[n][n], openSouth = new boolean[n][n];
        dig(r, n, n / 2, 0, seen, openEast, openSouth);
        for (int i = 0; i < 5; i++) { openEast[r.nextInt(n)][r.nextInt(n)] = true; openSouth[r.nextInt(n)][r.nextInt(n)] = true; } // a few ways round
        for (int cx = 0; cx < n; cx++) for (int cz = 0; cz < n; cz++) {
            int x0 = cx * step, z0 = cz * step;
            if (cx < n - 1 && cz < n - 1) c.fill(x0 + 3, 0, z0 + 3, x0 + 3, 3, z0 + 3, ModBlocks.STAINED_CONCRETE);
            for (int i = 0; i < 3; i++) for (int y = 0; y < 4; y++) {
                boolean steam = r.nextInt(30) == 0;
                if (cx < n - 1 && !openEast[cx][cz]) c.put(x0 + 3, y, z0 + i, y == 0 ? ModBlocks.RUSTED_PLATING : steam ? ModBlocks.BURST_PIPE : y == 2 ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE);
                if (cz < n - 1 && !openSouth[cx][cz]) c.put(x0 + i, y, z0 + 3, y == 0 ? ModBlocks.RUSTED_PLATING : steam ? ModBlocks.BURST_PIPE : y == 2 ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE);
            }
            c.lamp(x0 + 1, 3, z0 + 1, r.nextBoolean() ? EAST : NORTH);
        }
        c.grow(ModBlocks.FLESH_GROWTH, 90, 4, 12, 3);
        c.grow(ModBlocks.LACQUER_GROWTH, 60, 15, 5, 3);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 9, 9, 5);
        c.litter(5, List.of(ModBlocks.GUT_PILE, ModBlocks.BONE_PILE, ModBlocks.WARNING_CONE));
        return c;
    }

    private static void dig(RandomSource r, int n, int x, int z, boolean[][] seen, boolean[][] openEast, boolean[][] openSouth) {
        seen[x][z] = true;
        int first = r.nextInt(4), turn = r.nextBoolean() ? 1 : 3;
        for (int i = 0; i < 4; i++) {
            Direction go = Direction.from2DDataValue(first + i * turn & 3);
            int nx = x + go.getStepX(), nz = z + go.getStepZ();
            if (nx < 0 || nz < 0 || nx >= n || nz >= n || seen[nx][nz]) continue;
            if (go.getAxis() == Direction.Axis.X) openEast[Math.min(x, nx)][z] = true; else openSouth[x][Math.min(z, nz)] = true;
            dig(r, n, nx, nz, seen, openEast, openSouth);
        }
    }

    /** This floor's safe room. */
    static Canvas shelter(RandomSource r) {
        Canvas c = room(Looks.SAFE, 13, 4, 9, r, SOUTH);
        for (int i = -1; i <= 1; i++) for (int y = 0; y < 3; y++) c.put(6 + i, y, 9, i == 0 && y < 2 ? ModBlocks.ANNEX_DOOR.get().defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, NORTH)
                .setValue(net.minecraft.world.level.block.DoorBlock.HALF, y == 0 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) : ModBlocks.PLATING.get().defaultBlockState());
        for (int x = 1; x < 12; x += 3) if (x != 7) c.flat(ModBlocks.PRISON_BUNK, x, 0, 0, NORTH);
        for (int x : new int[] {6, 7, 8}) c.tall(ModBlocks.LOCKER, x, 0, 0, SOUTH);
        for (int z = 2; z < 7; z++) c.tall(ModBlocks.METAL_SHELF, 12, 0, z, WEST);
        for (int z : new int[] {3, 4, 5}) c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 1, 4, EAST);
        c.prop(ModBlocks.STEEL_TABLE, 6, 0, 4, NORTH);
        c.prop(ModBlocks.STEEL_TABLE, 5, 0, 4, NORTH);
        c.prop(ModBlocks.LAB_MONITOR, 5, 1, 4, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 9, 0, 5, NORTH);
        c.tall(ModBlocks.GAS_CYLINDERS, 0, 0, 8, EAST);
        c.sign(5, 9, 2, 8, NORTH);
        for (int x = 2; x < 13; x += 4) for (int z : new int[] {2, 6}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, z, AttachFace.CEILING, EAST);
        return c;
    }

    /** Hidden, and under water: what the drowned made for whatever took them. The way in is a hole in the floor of a small room. */
    static Canvas shrine(RandomSource r) {
        Canvas c = room(Looks.WET, 13, 4, 13, 9, r, SOUTH), under = drowned(r);
        for (int y = -1; y < 7; y++) for (int z = -1; z <= 13; z++) for (int x = -1; x <= 13; x++) c.put(x, y - 8, z, under.at(x, y, z));
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) if (x >= 5 && x <= 7 && z >= 6 && z <= 8) c.put(x, -1, z, Blocks.WATER.defaultBlockState());
        for (int x = 4; x <= 8; x++) for (int z : new int[] {5, 9}) c.put(x, -1, z, ModBlocks.HAZARD_CONCRETE);
        for (int z = 5; z <= 9; z++) for (int x : new int[] {4, 8}) c.put(x, -1, z, ModBlocks.HAZARD_CONCRETE);
        c.lamps(3, 4, 4, EAST);
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 3, 0, 12, 3, 0);
        c.flat(ModBlocks.BODY_BAG, 2, 0, 4, NORTH);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 30, 6, 7, 2);
        c.grow(ModBlocks.FLESH_GROWTH, 30, 6, 4, 2);
        return c;
    }

    private static Canvas drowned(RandomSource r) {
        Canvas c = room(new Canvas.Look(ModBlocks.GRIMY_TILES, ModBlocks.BROKEN_TILES, null, ModBlocks.GRIMY_TILES, ModBlocks.FLESH_BLOCK, ModBlocks.STAINED_CONCRETE, .4f), 13, 7, 13, r);
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int step = 0; step < 3; step++) c.fill(2 + step, step, 1, 10 - step, step, 5 - step, step == 2 ? ModBlocks.FLESH_BLOCK : ModBlocks.STAINED_CONCRETE);
        for (int y = 3; y < 7; y++) c.fill(5, y, 1, 7, y, 1, y > 5 ? ModBlocks.FLESH_BLOCK : ModBlocks.PADDED_WALL);
        for (int[] at : new int[][] {{6, 4, 1}, {3, 0, 0}, {9, 0, 0}, {0, 3, 4}, {12, 3, 4}, {0, 3, 9}, {12, 3, 9}, {4, 0, 9}, {8, 0, 9}}) c.put(at[0], at[1], at[2], Blocks.SEA_LANTERN.defaultBlockState());
        for (int i = 0; i < 46; i++) {
            int x = r.nextInt(13), z = r.nextInt(13), y = 0;
            while (y < 4 && !c.free(x, y, z)) y++;
            if (c.free(x, y, z) && c.clear(x, z) | y > 0) c.put(x, y, z, Blocks.SEA_PICKLE.defaultBlockState().setValue(net.minecraft.world.level.block.SeaPickleBlock.PICKLES, 1 + r.nextInt(4)).setValue(net.minecraft.world.level.block.SeaPickleBlock.WATERLOGGED, true));
        }
        for (int x : new int[] {1, 11}) for (int z : new int[] {3, 7, 11}) c.fill(x, 0, z, x, 6, z, r.nextBoolean() ? ModBlocks.FLESH_BLOCK : ModBlocks.STAINED_CONCRETE);
        for (int x = 0; x < 13; x++) for (int y = 0; y < 7; y++) for (int z = 0; z < 13; z++) if (c.free(x, y, z)) c.put(x, y, z, water);
        return c;
    }

    static Canvas vault(RandomSource r) {
        Canvas c = room(Looks.COLD, 11, 5, 9, r, SOUTH);
        c.door(ModBlocks.BLAST_DOOR, 5, 0, 9, SOUTH);
        for (int x : new int[] {0, 1, 9, 10}) for (int z = 0; z < 7; z++) { if (x % 9 == 0 || x == 10 || z == 0) c.prop(z % 3 == 0 ? ModBlocks.SPECIMEN_CRATE : ModBlocks.SUPPLY_CRATE, x, 0, z, x < 5 ? EAST : WEST); if (x % 10 == 0 && r.nextBoolean()) c.prop(ModBlocks.SUPPLY_CRATE, x, 1, z, x < 5 ? EAST : WEST); }
        for (int x = 3; x <= 7; x++) c.tall(ModBlocks.LOCKER, x, 0, 0, SOUTH);
        c.prop(ModBlocks.STEEL_TABLE, 5, 0, 4, SOUTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 5, 1, 4, SOUTH);
        c.lamps(4, 4, 3, EAST);
        c.sign(4, 8, 2, 8, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 14, 5, 7, 1.4);
        return c;
    }
}
