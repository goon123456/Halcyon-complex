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

/** The second floor, where they worked on people. */
final class Research {
    private Research() {}

    /** 0 empty, 1 Lacquer, 2 what is left of someone. */
    private static void tank(Canvas c, int x, int z, Direction facing, int content) {
        if (!c.free(x, 0, z) || !c.free(x, 1, z)) return;
        for (int i = 0; i < 2; i++) c.put(x, i, z, Canvas.facing(ModBlocks.SPECIMEN_TANK, facing).setValue(Pair.CELL, i).setValue(SpecimenTank.CONTENT, content));
    }

    private static void bench(Canvas c, int x, int z, Direction facing) {
        c.prop(ModBlocks.STEEL_TABLE, x, 0, z, facing);
        switch (c.random.nextInt(6)) {
            case 0, 1 -> c.prop(ModBlocks.LAB_GLASSWARE, x, 1, z, facing);
            case 2 -> c.prop(ModBlocks.SURGICAL_TRAY, x, 1, z, facing);
            case 3 -> c.prop(ModBlocks.LAB_MONITOR, x, 1, z, facing);
            default -> {}
        }
    }

    /** Both blast doors never opened at once. */
    static Canvas decontamination(RandomSource r) {
        Canvas c = room(Looks.LAB, 7, 4, 15, r, NORTH, SOUTH);
        c.door(ModBlocks.BLAST_DOOR, 3, 0, -1, SOUTH);
        for (int z = 0; z < 15; z++) for (int x : new int[] {0, 6}) if (z > 2 && z < 12) c.put(x, -1, z, z % 3 == 1 ? ModBlocks.DRAIN : ModBlocks.GRATE);
        for (int z : new int[] {4, 7, 10}) { // the arches that sprayed people down
            for (int x : new int[] {0, 6}) c.pipe(ModBlocks.STEEL_PIPE, x, 0, z, x, 3, z);
            c.pipe(z == 7 ? ModBlocks.BURST_PIPE : ModBlocks.STEEL_PIPE, 1, 3, z, 5, 3, z);
        }
        for (int z : new int[] {2, 12}) c.on(ModBlocks.ALARM_LIGHT, 0, 2, z, AttachFace.WALL, EAST);
        c.on(ModBlocks.DOOR_TERMINAL, 6, 1, 1, AttachFace.WALL, WEST);
        c.sign(3, 0, 2, 13, EAST);
        c.lamps(3, 3, 3, NORTH);
        c.flat(ModBlocks.BODY_BAG, 1, 0, 9, NORTH);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 18, 3, 1, 1.6);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 3, 3, 1.6);
        return c;
    }

    static Canvas specimens(RandomSource r) {
        Canvas c = room(Looks.LAB, 21, 6, 19, r, NORTH, SOUTH, WEST);
        for (int z = 2; z <= 16; z += 2) if (z < 8 || z > 10) for (int x : new int[] {4, 5}) tank(c, x, z, x == 4 ? WEST : EAST, r.nextInt(7) == 0 ? 0 : r.nextInt(5) < 2 ? 2 : 1);
        for (int z : new int[] {4, 5, 13, 14}) for (int x = 14; x <= 18; x++) bench(c, x, z, z % 9 == 4 ? NORTH : SOUTH);
        // the big tank, which something has left
        for (int y = 0; y < 6; y++) for (int x = 13; x <= 19; x++) for (int z = 6; z <= 12; z++) {
            int a = Math.abs(x - 16), b = Math.abs(z - 9);
            if (a + b > 4 || a > 3 || b > 3) continue;
            boolean rim = a + b == 4 || a == 3 || b == 3, hole = x <= 14 && b <= 1 && y >= 1 && y <= 3;
            if (y == 0 || y == 5) c.put(x, y, z, y == 0 && !rim ? ModBlocks.GRATE : ModBlocks.PLATING);
            else if (hole) c.put(x, y, z, Canvas.AIR);
            else if (rim) c.put(x, y, z, Blocks.CYAN_STAINED_GLASS.defaultBlockState());
            else if (y == 4 && a + b == 0) c.put(x, y, z, Blocks.SEA_LANTERN.defaultBlockState());
            else if (y == 1) c.put(x, y, z, a + b < 2 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Canvas.AIR);
        }
        for (int x : new int[] {13, 14, 18, 19}) c.pipe(ModBlocks.STEEL_PIPE, x, 5, 1, x, 5, 17);
        for (int z : new int[] {1, 2, 16, 17}) c.prop(ModBlocks.SPECIMEN_CRATE, 20, 0, z, WEST);
        c.prop(ModBlocks.CONTROL_CONSOLE, 11, 0, 7, EAST);
        c.prop(ModBlocks.CONTROL_CONSOLE, 11, 0, 11, EAST);
        c.tall(ModBlocks.GAS_CYLINDERS, 0, 0, 1, EAST);
        c.lamps(5, 4, 4, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 50, 12, 9, 1.8);
        c.grow(ModBlocks.LACQUER_GROWTH, 26, 5, 15, 2);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 9, 9, 2.6);
        c.litter(3, List.of(ModBlocks.GUT_PILE, ModBlocks.BODY_BAG, ModBlocks.TRASH_BAGS));
        return c;
    }

    /** Six cells down the sides, and the big one at the back that is open. */
    static Canvas containment(RandomSource r) {
        Canvas c = room(Looks.PLANT, 21, 6, 21, r, SOUTH);
        for (int side = 0; side < 2; side++) {
            int front = side == 0 ? 5 : 15, x0 = side == 0 ? 0 : 16;
            Direction out = side == 0 ? EAST : WEST;
            for (int cell = 0; cell < 3; cell++) {
                int z0 = 8 + cell * 4;
                c.fill(x0, 0, z0 - 1, x0 + 4, 5, z0 - 1, ModBlocks.PADDED_WALL);
                boolean broken = r.nextInt(3) == 0;
                for (int z = z0; z <= z0 + 2; z++) for (int y = 0; y < 6; y++) {
                    if (y > 2) c.put(front, y, z, ModBlocks.PLATING);
                    else if (broken && z == z0 + 1) continue;
                    else if (broken && y == 2 && r.nextBoolean()) c.put(front, y, z, ModBlocks.DENTED_PLATING);
                    else c.put(front, y, z, ModBlocks.CELL_BARS);
                }
                if (!broken) { for (int y = 0; y < 2; y++) c.put(front, y, z0 + 1, Canvas.AIR); c.door(ModBlocks.CELL_DOOR, front, 0, z0 + 1, out); }
                c.fill(front, 0, z0 - 1, front, 5, z0 - 1, ModBlocks.HAZARD_CONCRETE);
                int back = side == 0 ? 0 : 20;
                c.flat(ModBlocks.PRISON_BUNK, back, 0, z0, NORTH == out ? NORTH : out.getOpposite());
                c.prop(ModBlocks.PRISON_TOILET, back, 0, z0 + 2, out);
                c.prop(ModBlocks.SHACKLES, back, 2, z0 + 1, out);
                c.lamp(side == 0 ? 2 : 18, 5, z0 + 1, EAST);
                c.on(ModBlocks.DOOR_TERMINAL, front + out.getStepX(), 1, z0 - 1, AttachFace.WALL, out);
                c.on(r.nextInt(5) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, front + out.getStepX(), 3, z0 + 1, AttachFace.WALL, out);
                c.grow(broken ? ModBlocks.FLESH_GROWTH : ModBlocks.SCRATCHED_TALLIES, 24, side == 0 ? 2 : 18, z0 + 1, 1.4);
                c.grow(ModBlocks.BLOOD_SPLATTER, 9, side == 0 ? 3 : 17, z0 + 1, 1.2);
            }
        }
        // the big cell
        for (int x = 0; x < 21; x++) for (int y = 0; y < 6; y++) {
            boolean torn = Math.abs(x - 10) <= 2 && y <= 3 && !(Math.abs(x - 10) == 2 && y == 3);
            if (torn) continue;
            boolean glass = y >= 1 && y <= 3 && Math.abs(x - 10) >= 5 && Math.abs(x - 10) <= 8;
            c.put(x, y, 6, glass ? Blocks.GRAY_STAINED_GLASS.defaultBlockState() : (Math.abs(x - 10) <= 3 && r.nextInt(3) > 0 ? ModBlocks.RUSTED_PLATING : y == 0 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING).get().defaultBlockState());
        }
        for (int x = 0; x < 21; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 6; z++) if ((x == 0 || x == 20 || z == 0) && r.nextInt(5) > 0) c.put(x == 0 ? -1 : x == 20 ? 21 : x, y, x > 0 && x < 20 ? -1 : z, r.nextInt(3) == 0 ? ModBlocks.CLAWED_PADDED_WALL : ModBlocks.PADDED_WALL);
        for (int x : new int[] {5, 15}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, 0, AttachFace.WALL, SOUTH);
        for (int x : new int[] {4, 10, 16}) c.on(x == 10 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, 5, 3, AttachFace.CEILING, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 90, 10, 2, 3.4);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 10, 6, 3);
        c.prop(ModBlocks.GUT_PILE, 7, 0, 2, SOUTH);
        c.prop(ModBlocks.BONE_PILE, 13, 0, 1, SOUTH);
        for (int x : new int[] {7, 13}) c.on(ModBlocks.ALARM_LIGHT, x, 4, 7, AttachFace.WALL, SOUTH);
        for (int z = 9; z < 21; z += 4) for (int x : new int[] {8, 12}) c.lamp(x, 5, z, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 10, 0, 13, SOUTH);
        c.flat(ModBlocks.GURNEY, 8, 0, 16, NORTH);
        return c;
    }

    static Canvas medbay(RandomSource r) {
        Canvas c = room(Looks.LAB, 19, 4, 13, r, NORTH, EAST);
        for (int x = 1; x < 18; x += 4) { // beds along the south wall, with a screen between them
            c.flat(ModBlocks.GURNEY, x, 0, 11, NORTH);
            c.tall(ModBlocks.IV_STAND, x + 1, 0, 12, NORTH);
            c.prop(x > 1 && r.nextBoolean() ? ModBlocks.LAB_MONITOR : ModBlocks.SURGICAL_TRAY, x + 1, 0, 11, NORTH);
            if (x < 16) c.fill(x + 2, 0, 9, x + 2, 2, 12, Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState().setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, true).setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, true));
            c.grow(r.nextBoolean() ? ModBlocks.FLESH_GROWTH : ModBlocks.BLOOD_SPLATTER, 14, x, 11, 1);
        }
        for (int z = 1; z < 8; z++) c.tall(ModBlocks.METAL_SHELF, 0, 0, z, EAST);
        for (int x = 3; x <= 6; x++) bench(c, x, 0, SOUTH);
        for (int x = 13; x <= 15; x++) c.prop(ModBlocks.FILING_CABINET, x, 0, 0, SOUTH);
        for (int x : new int[] {8, 9}) c.flat(ModBlocks.GURNEY, x + 1, 0, 6, r.nextBoolean() ? NORTH : SOUTH);
        c.lamps(3, 4, 4, EAST);
        c.sign(2, 16, 2, 0, SOUTH);
        c.litter(4, List.of(ModBlocks.BODY_BAG, ModBlocks.TRASH_BAGS, ModBlocks.GUT_PILE));
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 9, 6, 2.4);
        return c;
    }

    /** Where it was done, under a window for whoever wanted to watch. */
    static Canvas theatre(RandomSource r) {
        Canvas c = room(Looks.LAB, 13, 7, 13, r, SOUTH);
        c.fill(0, 3, 0, 12, 3, 3, ModBlocks.PLATING); // the gallery
        c.fill(0, 0, 3, 12, 2, 3, ModBlocks.TILES);
        c.fill(0, 4, 3, 12, 5, 3, Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState());
        c.fill(0, 6, 3, 12, 6, 3, ModBlocks.PLATING);
        for (int x : new int[] {2, 6, 10}) { c.lamp(x, 6, 1, EAST); c.stair(Looks.named("annex_plating_stairs"), x, 4, 1, NORTH); c.stair(Looks.named("annex_plating_stairs"), x + 1, 4, 1, NORTH); }
        c.flat(ModBlocks.GURNEY, 6, 0, 7, NORTH);
        for (int x : new int[] {5, 7}) for (int z : new int[] {7, 8}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 6, z, AttachFace.CEILING, NORTH);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 5, 2, 4, AttachFace.WALL, SOUTH);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 7, 2, 4, AttachFace.WALL, SOUTH);
        c.tall(ModBlocks.IV_STAND, 5, 0, 6, SOUTH);
        c.tall(ModBlocks.IV_STAND, 7, 0, 9, WEST);
        for (int z : new int[] {7, 8}) { c.prop(ModBlocks.STEEL_TABLE, 8, 0, z, WEST); c.prop(ModBlocks.SURGICAL_TRAY, 8, 1, z, WEST); }
        c.prop(ModBlocks.LAB_MONITOR, 4, 0, 8, EAST);
        c.put(6, -1, 8, ModBlocks.BLOODY_DRAIN);
        for (int z = 5; z < 11; z++) { bench(c, 0, z, EAST); if (z % 2 == 0) tank(c, 12, z, WEST, 2); }
        for (int x : new int[] {2, 10}) c.lamp(x, 6, 10, EAST);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 0, 3, 8, AttachFace.WALL, EAST);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 12, 3, 9, AttachFace.WALL, WEST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 6, 8, 2);
        c.grow(ModBlocks.FLESH_GROWTH, 14, 6, 6, 1);
        return c;
    }

    static Canvas library(RandomSource r) {
        Canvas c = room(Looks.LIVING, 19, 5, 15, r, WEST, SOUTH);
        for (int x = 5; x < 18; x += 4) for (int z = 1; z < 10; z++) {
            if (z == 5) continue;
            boolean fallen = r.nextInt(9) == 0;
            for (int y = 0; y < (fallen ? 2 : 4); y += 2) c.tall(ModBlocks.METAL_SHELF, x, y, z, x % 8 == 5 ? WEST : EAST);
            if (r.nextInt(5) == 0) c.prop(ModBlocks.CARDBOARD_BOXES, x + (x % 8 == 5 ? -1 : 1), 0, z, WEST);
        }
        for (int x = 1; x < 18; x += 2) if (Math.abs(x - 9) > 3) c.prop(ModBlocks.FILING_CABINET, x, 0, 14, NORTH);
        for (int x : new int[] {13, 14, 15}) { c.prop(ModBlocks.STEEL_TABLE, x, 0, 12, NORTH); c.stair(Looks.named("annex_plating_stairs"), x, 0, 11, NORTH); }
        c.prop(ModBlocks.LAB_MONITOR, 14, 1, 12, NORTH);
        for (int x = 3; x < 19; x += 4) for (int z = 2; z < 15; z += 4) c.lamp(x, 4, z, NORTH);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 30, 1, 3, 2);
        c.grow(ModBlocks.LACQUER_GROWTH, 24, 15, 3, 1.8);
        c.flat(ModBlocks.BODY_BAG, 7, 0, 5, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 7, 6, 2);
        c.litter(5, List.of(ModBlocks.CARDBOARD_BOXES, ModBlocks.CARDBOARD_BOXES, ModBlocks.TRASH_BAGS));
        return c;
    }

    /** The red keycard is in here. */
    static Canvas security(RandomSource r) {
        Canvas c = room(Looks.HALL, 13, 4, 11, r, SOUTH);
        for (int x = 2; x <= 10; x++) {
            c.prop(x % 4 == 2 ? ModBlocks.CONTROL_CONSOLE : ModBlocks.STEEL_TABLE, x, 0, 1, SOUTH);
            for (int y = 1; y <= 2; y++) c.prop(ModBlocks.LAB_MONITOR, x, y, 0, SOUTH);
            c.put(x, 0, 0, ModBlocks.PLATING);
        }
        for (int z = 2; z < 6; z++) c.tall(ModBlocks.LOCKER, 0, 0, z, EAST);
        for (int z : new int[] {7, 8}) c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 1, 8, EAST);
        // a cell for one
        for (int z = 6; z <= 10; z++) c.bars(9, 0, z, 9, 3, z);
        for (int x = 9; x <= 12; x++) c.bars(x, 0, 6, x, 3, 6);
        for (int y = 0; y < 2; y++) c.put(9, y, 8, Canvas.AIR);
        c.door(ModBlocks.CELL_DOOR, 9, 0, 8, WEST);
        c.flat(ModBlocks.PRISON_BUNK, 12, 0, 8, EAST);
        c.prop(ModBlocks.BONE_PILE, 11, 0, 10, NORTH);
        c.lamps(3, 4, 4, EAST);
        c.on(ModBlocks.ALARM_LIGHT, 0, 3, 1, AttachFace.WALL, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 6, 3, 1.8);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 14, 6, 9, 2);
        c.flat(ModBlocks.BODY_BAG, 5, 0, 5, WEST);
        return c;
    }

    static Canvas servers(RandomSource r) {
        Canvas c = room(Looks.COLD, 15, 4, 15, r, NORTH, SOUTH);
        for (int x : new int[] {1, 4, 10, 13}) for (int z = 2; z < 13; z++) if (z != 7 && r.nextInt(14) > 0) c.tall(ModBlocks.SERVER_RACK, x, 0, z, x == 1 || x == 10 ? EAST : WEST);
        for (int z = 1; z < 14; z++) c.put(7, -1, z, ModBlocks.GRATE);
        for (int x = 0; x < 15; x++) if (c.free(x, 3, 7)) c.put(x, 3, 7, x == 9 ? ModBlocks.TORN_VENT_DUCT : ModBlocks.VENT_DUCT);
        for (int z : new int[] {2, 5, 9, 12}) for (int x : new int[] {2, 7, 12}) c.lamp(x, 3, z, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 7, 0, 7, SOUTH);
        c.prop(ModBlocks.CABLE_SPOOL, 0, 0, 13, NORTH);
        c.grow(ModBlocks.LACQUER_GROWTH, 60, 12, 10, 2.2);
        c.grow(ModBlocks.BLOOD_SPLATTER, 12, 7, 4, 1.5);
        return c;
    }

    /** Hidden: Vasko's own room. */
    static Canvas study(RandomSource r) {
        Canvas c = room(Looks.SAFE, 9, 4, 7, r, SOUTH);
        for (int x = 0; x < 9; x++) if (x < 3 || x > 5) for (int y = 0; y < 4; y += 2) c.tall(ModBlocks.METAL_SHELF, x, y, 0, SOUTH);
        for (int x = 3; x <= 5; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 2, NORTH);
        c.stair(Looks.named("annex_plating_stairs"), 4, 0, 1, NORTH);
        c.prop(ModBlocks.LAB_MONITOR, 3, 1, 2, NORTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 5, 1, 2, NORTH);
        tank(c, 0, 3, EAST, 2);
        tank(c, 8, 3, WEST, 1);
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 5, WEST);
        c.prop(ModBlocks.FILING_CABINET, 8, 0, 5, WEST);
        for (int x : new int[] {2, 6}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, 3, AttachFace.CEILING, EAST);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 30, 1, 5, 1.6);
        c.grow(ModBlocks.BLOOD_SPLATTER, 12, 4, 2, 1);
        return c;
    }

    /** Hidden: one chair, and everything they ever recorded. */
    static Canvas listening(RandomSource r) {
        Canvas c = room(Looks.PADDED, 9, 4, 9, r, NORTH);
        c.stair(Looks.named("annex_plating_stairs"), 4, 0, 4, SOUTH);
        for (int x = 2; x <= 6; x++) { c.prop(ModBlocks.STEEL_TABLE, x, 0, 7, NORTH); if (x % 2 == 0) c.prop(ModBlocks.LAB_MONITOR, x, 1, 7, NORTH); }
        for (int z : new int[] {3, 5}) for (int x : new int[] {0, 8}) c.tall(ModBlocks.SERVER_RACK, x, 0, z, x == 0 ? EAST : WEST);
        for (int x : new int[] {3, 5}) c.prop(ModBlocks.SHACKLES, x, 1, 8, NORTH);
        c.on(ModBlocks.FLICKERING_LIGHT, 4, 3, 4, AttachFace.CEILING, NORTH);
        c.on(ModBlocks.FLUORESCENT_LIGHT, 4, 3, 7, AttachFace.CEILING, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 24, 4, 4, 1.2);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 20, 4, 4, 3);
        return c;
    }
}
