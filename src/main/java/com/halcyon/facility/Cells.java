package com.halcyon.facility;

import static com.halcyon.facility.Quarters.RUBBISH;
import static com.halcyon.facility.Quarters.room;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** The cells. Everyone who was meant to be cured was kept here, and after that everyone who asked where they had gone. */
final class Cells {
    private Cells() {}

    /** One cell: in at the front, whose bars are at z, and as deep as three blocks away from it. */
    private static void cell(Canvas c, int x0, int y, int z, int into, boolean padded) {
        RandomSource r = c.random;
        Direction out = into > 0 ? NORTH : SOUTH;
        int state = r.nextInt(6); // 0 torn open, 1 and 2 ajar, the others shut
        for (int x = x0; x <= x0 + 2; x++) for (int up = 0; up < 3; up++) c.put(x, y + up, z, up == 2 ? ModBlocks.PLATING : ModBlocks.CELL_BARS);
        for (int up = 0; up < 2; up++) c.put(x0 + 1, y + up, z, Canvas.AIR);
        if (state == 0) { c.put(x0 + 2, y, z, Canvas.AIR); c.put(x0 + 2, y + 1, z, Canvas.AIR); }
        else if (state > 2) c.door(ModBlocks.CELL_DOOR, x0 + 1, y, z, out);
        int back = z + into * 3;
        if (r.nextInt(5) > 0) c.flat(ModBlocks.PRISON_BUNK, x0, y, back - into, into > 0 ? NORTH : SOUTH);
        c.prop(ModBlocks.PRISON_TOILET, x0 + 2, y, back, out);
        if (r.nextInt(3) == 0) c.prop(ModBlocks.SHACKLES, x0 + 1, y + 1, back, out);
        switch (r.nextInt(6)) {
            case 0 -> c.prop(ModBlocks.GUT_PILE, x0 + 1, y, back - into, out);
            case 1 -> c.prop(ModBlocks.BONE_PILE, x0 + 1, y, back - into, out);
            case 2 -> c.growIn(ModBlocks.FLESH_GROWTH, 40, x0, y, Math.min(z, back), x0 + 2, y + 2, Math.max(z, back));
            case 3 -> c.growIn(ModBlocks.BLOODY_HANDPRINTS, 26, x0, y, Math.min(z, back), x0 + 2, y + 1, Math.max(z, back));
            default -> c.growIn(ModBlocks.SCRATCHED_TALLIES, 34, x0, y, Math.min(z, back), x0 + 2, y + 2, Math.max(z, back));
        }
        if (r.nextInt(3) == 0) c.growIn(ModBlocks.BLOOD_SPLATTER, 20, x0, y, Math.min(z, back), x0 + 2, y, Math.max(z, back));
    }

    /** Two storeys of them down either side of a hall, with a post in the middle from which every door can be seen. */
    static Canvas cellblock(RandomSource r) {
        Canvas c = room(Looks.CELL, 45, 11, 23, r, NORTH, SOUTH, EAST, WEST);
        for (int side = 0; side < 2; side++) for (int storey = 0; storey < 2; storey++) {
            int front = side == 0 ? 4 : 18, into = side == 0 ? -1 : 1, y = storey * 5;
            for (int x = 0; x < 45; x++) for (int z = front; z != front + into * 5; z += into) for (int up = 0; up < (storey == 0 ? 4 : 6); up++) if (x < 20 || x > 24) c.put(x, y + up, z, up == 3 ? ModBlocks.PLATING.get().defaultBlockState() : z == front ? ModBlocks.CONCRETE.get().defaultBlockState() : ModBlocks.STAINED_CONCRETE.get().defaultBlockState());
            for (int x0 : new int[] {1, 5, 9, 13, 17 - 1, 26, 30, 34, 38, 41}) {
                if (x0 == 16 || x0 == 41) continue;
                for (int x = x0; x < x0 + 3; x++) for (int k = 1; k <= 3; k++) for (int up = 0; up < 3; up++) c.put(x, y + up, front + into * k, Canvas.AIR);
                cell(c, x0, y, front, into, false);
                if (r.nextInt(3) > 0) c.on(r.nextInt(3) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x0 + 1, y + 2, front + into * 2, AttachFace.CEILING, EAST);
            }
        }
        // the galleries, and between them bridges
        for (int z : new int[] {5, 6, 16, 17}) c.fill(0, 4, z, 44, 4, z, ModBlocks.GRATE);
        for (int z : new int[] {7, 15}) c.bars(0, 5, z - (z == 7 ? 1 : -1), 44, 5, z - (z == 7 ? 1 : -1));
        for (int x0 : new int[] {10, 33}) { c.fill(x0, 4, 7, x0 + 1, 4, 15, ModBlocks.GRATE); for (int x = x0; x <= x0 + 1; x++) { c.put(x, 5, 6, Canvas.AIR); c.put(x, 5, 16, Canvas.AIR); } for (int z = 7; z <= 15; z++) for (int x : new int[] {x0 - 1, x0 + 2}) c.bars(x, 4, z, x, 5, z); }
        for (int[] at : new int[][] {{0, 5}, {44, 17}}) { // and a way up at either end
            for (int y = 0; y <= 4; y++) c.put(at[0], y, at[1], Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, at[0] == 0 ? EAST : WEST));
        }
        c.fill(20, 5, 0, 24, 9, 4, Canvas.AIR); c.fill(20, 5, 18, 24, 9, 22, Canvas.AIR);
        c.fill(20, 4, 0, 24, 4, 4, ModBlocks.CONCRETE); c.fill(20, 4, 18, 24, 4, 22, ModBlocks.CONCRETE);
        for (int x : new int[] {21, 22, 23}) for (int z : new int[] {1, 21}) c.prop(ModBlocks.SUPPLY_CRATE, x, 5, z, z == 1 ? SOUTH : NORTH);
        for (int x : new int[] {22}) for (int z : new int[] {2, 20}) c.lamp(x, 3, z, NORTH);
        // the post
        for (int x = 19; x <= 25; x++) for (int z = 9; z <= 13; z++) {
            boolean rim = x == 19 || x == 25 || z == 9 || z == 13;
            if (!rim) { c.put(x, 3, z, ModBlocks.PLATING); continue; }
            boolean door = (x == 19 || x == 25) && z == 11;
            for (int y = 0; y < 4; y++) c.put(x, y, z, door && y < 2 ? Canvas.AIR : y == 0 || y == 3 ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(6) == 0 ? Canvas.AIR : Blocks.GRAY_STAINED_GLASS.defaultBlockState());
        }
        for (int x : new int[] {21, 22, 23}) { c.prop(ModBlocks.CONTROL_CONSOLE, x, 0, 10, SOUTH); }
        c.tall(ModBlocks.LOCKER, 24, 0, 12, NORTH);
        c.tall(ModBlocks.LOCKER, 20, 0, 12, NORTH);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 22, 2, 11, AttachFace.CEILING, EAST);
        for (int x : new int[] {20, 24}) c.on(ModBlocks.ALARM_LIGHT, x, 4, 11, AttachFace.FLOOR, NORTH);
        for (int x = 3; x < 45; x += 6) for (int z : new int[] {9, 13}) c.lamp(x, 10, z, EAST);
        for (int x = 3; x < 45; x += 6) for (int z : new int[] {5, 17}) c.lamp(x, 3, z, EAST);
        for (int[] at : new int[][] {{7, 11}, {15, 9}, {29, 13}, {38, 10}}) { c.fill(at[0], 7, at[1], at[0], 10, at[1], Blocks.CHAIN.defaultBlockState()); c.tall(ModBlocks.HANGING_BODY_BAG, at[0], 5, at[1], r.nextBoolean() ? NORTH : EAST); c.grow(ModBlocks.BLOOD_SPLATTER, 20, at[0], at[1], 1.2); }
        c.litter(12, List.of(ModBlocks.BODY_BAG, ModBlocks.CONCRETE_BARRIER, ModBlocks.TRASH_BAGS, ModBlocks.GUT_PILE, ModBlocks.BONE_PILE, ModBlocks.WARNING_CONE));
        c.grow(ModBlocks.BLOOD_SPLATTER, 90, 22, 11, 8);
        c.grow(ModBlocks.FLESH_GROWTH, 70, 36, 11, 4);
        return c;
    }

    /** For those who hurt themselves. */
    static Canvas padded(RandomSource r) {
        Canvas c = room(Looks.CELL, 19, 4, 15, r, NORTH, SOUTH);
        for (int side = 0; side < 2; side++) for (int k = 0; k < 3; k++) {
            int x0 = side == 0 ? 0 : 13, z0 = 1 + k * 5 - (k == 2 ? 1 : 0), wall = side == 0 ? 6 : 12;
            for (int x = x0; x <= x0 + 5; x++) for (int z = z0 - 1; z <= z0 + 4; z++) for (int y = 0; y < 4; y++) if (z == z0 - 1 || z == z0 + 4) if (z >= 0 && z < 15) c.put(x, y, z, r.nextInt(3) == 0 ? ModBlocks.CLAWED_PADDED_WALL : ModBlocks.PADDED_WALL);
            for (int z = z0; z < z0 + 4; z++) for (int y = 0; y < 4; y++) c.put(wall, y, z, y == 1 && z == z0 + 2 ? Blocks.GRAY_STAINED_GLASS.defaultBlockState() : ModBlocks.PADDED_WALL.get().defaultBlockState());
            for (int y = 0; y < 2; y++) c.put(wall, y, z0 + 1, Canvas.AIR);
            if (r.nextInt(3) > 0) c.door(ModBlocks.CELL_DOOR, wall, 0, z0 + 1, side == 0 ? EAST : WEST);
            for (int x = x0; x <= x0 + 5; x++) for (int z = z0; z < z0 + 4; z++) c.put(x, -1, z, r.nextInt(5) == 0 ? ModBlocks.CLAWED_PADDED_WALL : ModBlocks.PADDED_WALL);
            for (int z = z0; z < z0 + 4; z++) for (int y = 0; y < 4; y++) c.put(side == 0 ? -1 : 19, y, z, r.nextInt(3) == 0 ? ModBlocks.CLAWED_PADDED_WALL : ModBlocks.PADDED_WALL);
            int mid = x0 + (side == 0 ? 2 : 3);
            c.lamp(mid, 3, z0 + 2, EAST);
            switch (r.nextInt(4)) {
                case 0 -> { c.stair(Looks.named("annex_plating_stairs"), mid, 0, z0 + 2, side == 0 ? WEST : EAST); c.prop(ModBlocks.GUT_PILE, mid, 0, z0, NORTH); }
                case 1 -> c.flat(ModBlocks.BODY_BAG, mid, 0, z0 + 1, NORTH);
                case 2 -> { for (int i = 0; i < 4; i++) c.put(side == 0 ? x0 : x0 + 5, i, z0 + 3, ModBlocks.FLESH_BLOCK); c.growIn(ModBlocks.FLESH_GROWTH, 70, x0, 0, z0, x0 + 5, 3, z0 + 3); }
                default -> c.prop(ModBlocks.SHACKLES, side == 0 ? 0 : 18, 1, z0 + 2, side == 0 ? EAST : WEST);
            }
            c.growIn(ModBlocks.BLOODY_HANDPRINTS, 34, x0, 0, z0, x0 + 5, 2, z0 + 3);
            c.growIn(ModBlocks.SCRATCHED_TALLIES, 24, x0, 0, z0, x0 + 5, 2, z0 + 3);
        }
        for (int z = 2; z < 15; z += 4) c.lamp(9, 3, z, NORTH);
        for (int z : new int[] {4, 5}) c.prop(ModBlocks.FILING_CABINET, 7, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 11, 0, 9, WEST);
        c.flat(ModBlocks.GURNEY, 9, 0, 7, NORTH);
        c.litter(2, RUBBISH);
        return c;
    }

    /** They were made to stand in rows. */
    static Canvas showers(RandomSource r) {
        Canvas c = room(Looks.WET, 17, 4, 13, r, SOUTH, WEST);
        for (int x : new int[] {5, 10}) { c.fill(x, 0, 2, x, 2, 9, ModBlocks.TILES); c.fill(x, 0, 5, x, 2, 6, Canvas.AIR); }
        for (int z = 1; z < 10; z += 2) for (int x : new int[] {4, 6, 9, 11}) { c.put(x, 3, z, ModBlocks.STEEL_PIPE); c.put(x, 2, z, r.nextInt(6) == 0 ? ModBlocks.BURST_PIPE : ModBlocks.RUSTED_PIPE); }
        for (int x : new int[] {4, 6, 9, 11}) c.pipe(ModBlocks.STEEL_PIPE, x, 3, 0, x, 3, 10);
        for (int z = 1; z < 10; z++) for (int x : new int[] {3, 7, 8, 12}) if (z % 2 == 0) c.put(x, -1, z, r.nextInt(3) == 0 ? ModBlocks.BLOODY_DRAIN : ModBlocks.DRAIN);
        for (int x : new int[] {2, 13}) for (int z : new int[] {2, 6, 10}) c.lamp(x, 3, z, NORTH);
        c.lamp(8, 3, 11, EAST);
        for (int z : new int[] {1, 2, 3, 4}) c.tall(ModBlocks.LOCKER, 16, 0, z, WEST);
        c.prop(ModBlocks.TRASH_BAGS, 16, 0, 7, WEST);
        c.put(8, -1, 4, ModBlocks.FLESH_BLOCK); // it came up through the drain
        for (int y = 0; y < 3; y++) c.put(8, y, 3, ModBlocks.FLESH_BLOCK);
        c.grow(ModBlocks.FLESH_GROWTH, 70, 8, 4, 2);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 8, 5, 3);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 30, 3, 5, 3);
        return c;
    }

    /** One side of the glass for whoever had the answers, the other for whoever wanted them. */
    static Canvas interrogation(RandomSource r) {
        Canvas c = room(Looks.CELL, 15, 4, 11, r, SOUTH);
        for (int x = 0; x < 15; x++) for (int y = 0; y < 4; y++) if (!(x >= 12 && x <= 13 && y < 3)) c.put(x, y, 5, y == 0 || y == 3 || x < 2 || x > 9 ? ModBlocks.PLATING.get().defaultBlockState() : x == 5 || x == 6 && r.nextBoolean() ? Canvas.AIR : Blocks.GRAY_STAINED_GLASS.defaultBlockState());
        c.stair(Looks.named("annex_plating_stairs"), 6, 0, 2, NORTH);
        c.prop(ModBlocks.SHACKLES, 6, 1, 0, SOUTH);
        c.prop(ModBlocks.STEEL_TABLE, 4, 0, 2, EAST);
        c.prop(ModBlocks.SURGICAL_TRAY, 4, 1, 2, EAST);
        c.put(6, -1, 3, ModBlocks.BLOODY_DRAIN);
        c.on(ModBlocks.FLICKERING_LIGHT, 6, 3, 2, AttachFace.CEILING, EAST);
        for (int x : new int[] {2, 11}) c.lamp(x, 3, 2, NORTH);
        for (int x = 3; x < 9; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 6, NORTH);
        for (int x : new int[] {4, 7}) { c.prop(ModBlocks.LAB_MONITOR, x, 1, 6, SOUTH); c.stair(Looks.named("annex_plating_stairs"), x, 0, 7, SOUTH); }
        for (int z : new int[] {7, 8, 9}) c.prop(ModBlocks.FILING_CABINET, 0, 0, z, EAST);
        c.tall(ModBlocks.SERVER_RACK, 14, 0, 8, WEST);
        c.tall(ModBlocks.LOCKER, 14, 0, 9, WEST);
        for (int x : new int[] {3, 8, 12}) c.lamp(x, 3, 8, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 60, 6, 2, 1.7);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 24, 6, 4, 2);
        return c;
    }

    /** Someone gave them something to pray to. */
    static Canvas chapel(RandomSource r) {
        Canvas c = room(Looks.CELL, 17, 9, 25, r, SOUTH);
        for (int z = 8; z < 22; z += 3) for (int x = 2; x < 15; x++) if (Math.abs(x - 8) > 1 && r.nextInt(8) > 0) c.stair(Looks.named("annex_concrete_stairs"), x, 0, z, SOUTH);
        for (int x : new int[] {0, 16}) for (int z = 3; z < 25; z += 6) { c.fill(x, 0, z, x, 8, z, ModBlocks.STAINED_CONCRETE); if (z < 24) for (int y = 2; y < 7; y++) for (int k = 2; k <= 4; k++) if (z + k < 24) c.put(x == 0 ? -1 : 17, y, z + k, r.nextInt(6) == 0 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : (k == 3 ? Blocks.RED_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS).defaultBlockState()); }
        c.fill(3, 0, 1, 13, 0, 5, ModBlocks.STAINED_CONCRETE);
        for (int x = 4; x <= 12; x++) c.stair(Looks.named("annex_concrete_stairs"), x, 0, 6, NORTH);
        c.fill(6, 1, 4, 10, 1, 4, ModBlocks.PLATING);
        c.prop(ModBlocks.SURGICAL_TRAY, 8, 2, 4, SOUTH);
        for (int x : new int[] {6, 10}) c.put(x, 2, 4, Blocks.RED_CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        for (int i = 0; i < 16; i++) { int x = 1 + r.nextInt(15), z = 6 + r.nextInt(4); if (c.clear(x, z)) c.put(x, 0, z, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(net.minecraft.world.level.block.CandleBlock.LIT, r.nextInt(3) > 0)); }
        // it holds its arms out to them
        for (int y = 1; y < 8; y++) for (int x = 7; x <= 9; x++) if (x == 8 || y < 3 || y > 5) c.put(x, y, 1, ModBlocks.FLESH_BLOCK);
        for (int i = 1; i <= 5; i++) for (int side : new int[] {-1, 1}) { c.put(8 + side * i, 5 + i / 3, 1, ModBlocks.FLESH_BLOCK); if (i > 3) c.put(8 + side * i, 4 + i / 3, 1, ModBlocks.FLESH_BLOCK); }
        for (int x : new int[] {4, 6, 10, 12}) { c.prop(ModBlocks.MEAT_HOOK, x, 8, 2, SOUTH); c.tall(ModBlocks.HANGING_BODY_BAG, x, 6, 2, SOUTH); }
        c.put(8, 6, 2, Blocks.SHROOMLIGHT.defaultBlockState());
        c.grow(ModBlocks.FLESH_GROWTH, 160, 8, 2, 3);
        c.grow(ModBlocks.BLOOD_SPLATTER, 70, 8, 8, 3);
        for (int z = 5; z < 24; z += 6) for (int x : new int[] {3, 13}) c.lamp(x, 8, z, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 1, 0, 1, SOUTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 15, 0, 1, SOUTH);
        c.prop(ModBlocks.FILING_CABINET, 1, 0, 23, NORTH);
        c.litter(4, List.of(ModBlocks.BODY_BAG, ModBlocks.BONE_PILE));
        return c;
    }

    /** An hour a day in the open, with the sky painted on. */
    static Canvas exercise(RandomSource r) {
        Canvas c = room(Looks.CELL, 25, 12, 25, r, NORTH, EAST);
        for (int x = 0; x < 25; x++) for (int z = 0; z < 25; z++) {
            c.put(x, -1, z, r.nextInt(6) == 0 ? Blocks.GRAVEL.defaultBlockState() : r.nextInt(5) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : ModBlocks.STAINED_CONCRETE.get().defaultBlockState());
            double cloud = Math.sin(x * .5 + z * .2) + Math.sin(z * .6 - x * .15);
            c.put(x, 12, z, r.nextInt(11) == 0 ? ModBlocks.STAINED_CONCRETE.get().defaultBlockState() : (cloud > .9 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_BLUE_CONCRETE).defaultBlockState());
        }
        for (int y = 5; y < 12; y++) for (int i = -1; i <= 25; i++) for (int[] at : new int[][] {{i, -1}, {i, 25}, {-1, i}, {25, i}}) if (r.nextInt(9) > 0) c.put(at[0], y, at[1], Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState());
        for (int i = 4; i < 21; i++) for (int k = 4; k < 21; k++) { // the cage
            boolean x = i == 4 || i == 20, z = k == 4 || k == 20;
            if (x && z) c.fill(i, 0, k, i, 6, k, ModBlocks.HAZARD_CONCRETE);
            else if (x || z) { if (Math.abs(i - 12) > 1 && Math.abs(k - 12) > 1) c.fill(i, 0, k, i, 6, k, ModBlocks.CELL_BARS); else c.fill(i, 3, k, i, 6, k, ModBlocks.CELL_BARS); }
            else if ((i + k) % 2 == 0 || r.nextInt(3) > 0) c.put(i, 7, k, ModBlocks.CELL_BARS);
        }
        for (int[] at : new int[][] {{7, 8}, {16, 15}, {9, 16}}) { for (int i = 0; i < 3; i++) c.stair(Looks.named("annex_concrete_stairs"), at[0] + i, 0, at[1], NORTH); }
        for (int[] at : new int[][] {{12, 7}, {8, 13}, {17, 10}}) { c.put(at[0], 6, at[1], Canvas.AIR); c.tall(ModBlocks.HANGING_BODY_BAG, at[0], 5, at[1], NORTH); }
        for (int x = 9; x <= 15; x++) for (int z = 10; z <= 14; z++) if (Math.hypot(x - 12, z - 12) < 2.6 && r.nextInt(4) > 0) c.put(x, -1, z, ModBlocks.FLESH_BLOCK);
        c.prop(ModBlocks.GUT_PILE, 12, 0, 12, NORTH);
        for (int[] at : new int[][] {{2, 2}, {22, 2}, {2, 22}, {22, 22}}) { c.fill(at[0], 0, at[1], at[0], 8, at[1], ModBlocks.CELL_BARS); c.put(at[0], 9, at[1], ModBlocks.PLATING); for (Direction side : Direction.Plane.HORIZONTAL) c.on(ModBlocks.FLUORESCENT_LIGHT, at[0] + side.getStepX(), 9, at[1] + side.getStepZ(), AttachFace.WALL, side); }
        for (int i = 4; i < 25; i += 5) for (int x : new int[] {0, 24}) c.on(r.nextInt(4) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, 3, i == 14 ? 15 : i, AttachFace.WALL, x == 0 ? EAST : WEST);
        for (int z : new int[] {16, 17, 18}) c.tall(ModBlocks.LOCKER, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 7, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 100, 12, 12, 4);
        c.grow(ModBlocks.FLESH_GROWTH, 50, 12, 12, 2.4);
        c.litter(7, List.of(ModBlocks.BODY_BAG, ModBlocks.BONE_PILE, ModBlocks.CONCRETE_BARRIER, ModBlocks.TRASH_BAGS));
        return c;
    }

    /** Drawers to the ceiling, some of them pushed open from within, and at the end the oven. */
    static Canvas morgue(RandomSource r) {
        Canvas c = room(Looks.LAB, 19, 5, 15, r, SOUTH, EAST);
        for (int x = 1; x < 18; x++) if (x < 7 || x > 11) for (int y = 0; y < 4; y++) {
            boolean open = r.nextInt(7) == 0;
            c.put(x, y, 0, open ? Canvas.AIR : x % 2 == 0 && r.nextInt(3) == 0 ? ModBlocks.DENTED_PLATING.get().defaultBlockState() : Blocks.IRON_BLOCK.defaultBlockState());
            if (open) { c.put(x, y, -1, Blocks.BLACK_CONCRETE.defaultBlockState()); if (y < 3) c.prop(ModBlocks.BONE_PILE, x, y, 0, SOUTH); }
        }
        for (int x = 7; x <= 11; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 3; z++) c.put(x, y, z, Math.abs(x - 9) < 2 && y > 0 && y < 3 && z > 0 ? Canvas.AIR : y == 3 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : Blocks.BRICKS.defaultBlockState());
        for (int x = 8; x <= 10; x++) { c.put(x, 1, 1, r.nextInt(3) == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState()); c.prop(ModBlocks.BONE_PILE, x, 1, 2, SOUTH); }
        c.pipe(ModBlocks.RUSTED_PIPE, 9, 4, 3, 9, 4, 3);
        for (int x : new int[] {3, 6, 13, 16}) { c.flat(ModBlocks.GURNEY, x, 0, 6, NORTH); if (r.nextBoolean()) c.flat(ModBlocks.GURNEY, x, 0, 10, NORTH); c.put(x, -1, 8, ModBlocks.DRAIN); }
        c.flat(ModBlocks.GURNEY, 9, 0, 5, NORTH);
        for (int x : new int[] {7, 8, 9}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 10, SOUTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 8, 1, 10, SOUTH);
        c.prop(ModBlocks.GUT_PILE, 7, 1, 10, SOUTH);
        for (int z : new int[] {4, 5, 6}) c.prop(ModBlocks.FILING_CABINET, 0, 0, z, EAST);
        for (int z : new int[] {9, 10}) c.tall(ModBlocks.LOCKER, 0, 0, z, EAST);
        c.flat(ModBlocks.BODY_BAG, 2, 0, 13, EAST); c.flat(ModBlocks.BODY_BAG, 5, 0, 13, EAST); c.flat(ModBlocks.BODY_BAG, 5, 0, 12, EAST);
        c.lamps(4, 4, 4, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 9, 7, 3);
        c.grow(ModBlocks.FLESH_GROWTH, 30, 15, 2, 1.8);
        return c;
    }

    /** Where the power of the floor comes from: whoever had this room had every door. */
    static Canvas guardroom(RandomSource r) {
        Canvas c = room(Looks.HALL, 15, 4, 11, r, NORTH);
        for (int x = 2; x <= 12; x++) { c.prop(x == 7 ? ModBlocks.CONTROL_CONSOLE : ModBlocks.STEEL_TABLE, x, 0, 8, NORTH); c.put(x, 0, 10, ModBlocks.PLATING); for (int y = 1; y <= 2; y++) if (r.nextInt(6) > 0) c.prop(ModBlocks.LAB_MONITOR, x, y, 10, NORTH); }
        for (int z = 2; z < 8; z += 2) c.prop(ModBlocks.FUSE_BOX, 0, 1, z, EAST);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 3, 1, 0, 3, 9);
        for (int z : new int[] {2, 3, 4, 5}) c.tall(ModBlocks.LOCKER, 14, 0, z, WEST);
        for (int x : new int[] {2, 3}) { c.tall(ModBlocks.METAL_SHELF, x, 0, 0, SOUTH); c.prop(ModBlocks.CONCRETE_BARRIER, x + 2, 0, 3, NORTH); }
        c.prop(ModBlocks.CONCRETE_BARRIER, 9, 0, 3, NORTH); c.prop(ModBlocks.CONCRETE_BARRIER, 10, 0, 3, NORTH);
        c.lamps(3, 4, 4, EAST);
        c.on(ModBlocks.ALARM_LIGHT, 14, 3, 7, AttachFace.WALL, WEST);
        c.flat(ModBlocks.BODY_BAG, 6, 0, 5, WEST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 7, 4, 2.4);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 26, 7, 1, 2);
        return c;
    }

    /** Hidden. Somebody dug, for years, with a spoon, and came out in here. */
    static Canvas burrow(RandomSource r) {
        Canvas c = room(new Canvas.Look(() -> Blocks.COBBLED_DEEPSLATE, () -> Blocks.DEEPSLATE, null, () -> Blocks.COBBLED_DEEPSLATE, () -> Blocks.DEEPSLATE, () -> Blocks.DEEPSLATE, .5f), 11, 4, 9, r, NORTH);
        for (int x = 0; x < 11; x++) for (int z = 0; z < 9; z++) {
            double d = Math.hypot((x - 5) / 5.4, (z - 4) / 4.6);
            if (c.clear(x, z)) for (int y = 0; y < 4; y++) if (d + y * .09 + r.nextDouble() * .12 > .98) c.put(x, y, z, (r.nextBoolean() ? Blocks.COBBLED_DEEPSLATE : Blocks.DEEPSLATE).defaultBlockState());
        }
        c.flat(ModBlocks.PRISON_BUNK, 3, 0, 5, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 7, 0, 5, WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 7, 0, 3, WEST);
        c.prop(ModBlocks.SPECIMEN_CRATE, 6, 0, 6, NORTH);
        for (int[] at : new int[][] {{4, 6}, {5, 6}, {7, 4}}) if (c.free(at[0], 0, at[1])) c.put(at[0], 0, at[1], Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        c.prop(ModBlocks.BONE_PILE, 4, 0, 3, EAST);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 90, 5, 4, 3);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 20, 5, 3, 2);
        return c;
    }
}
