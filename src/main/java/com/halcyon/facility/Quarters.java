package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.SpecimenTank;
import com.halcyon.registry.ModBlocks;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** The first floor, where the staff lived. Every room is painted from random numbers, so no two are quite alike. */
final class Quarters {
    private Quarters() {}

    static Canvas room(Canvas.Look look, int w, int h, int d, RandomSource r, Direction... doors) {
        return room(look, w, h, d, 1, r, doors);
    }

    static Canvas room(Canvas.Look look, int w, int h, int d, int deep, RandomSource r, Direction... doors) {
        Canvas c = new Canvas(w, h, d, deep, r);
        for (Direction side : doors) c.ways.add(new Canvas.Way(side, c.length(side) / 2));
        return c.shell(look);
    }

    static final List<Supplier<? extends Block>> RUBBISH = List.of(ModBlocks.CARDBOARD_BOXES, ModBlocks.TRASH_BAGS, ModBlocks.TRASH_BAGS, ModBlocks.WARNING_CONE);

    /** Where the lift comes in. The car stands free in the middle, so its doors can look any way. */
    /** The arrival with a gap where the lift goes. It hangs its own doors and panel, on whichever side it faces. */
    static Canvas landing(RandomSource r) {
        Canvas c = arrival(r);
        for (int i = 9; i <= 11; i++) for (int y = 0; y < 3; y++) c.put(i, y, 13, ModBlocks.PLATING);
        c.put(7, 1, 14, Canvas.AIR);
        c.put(13, 1, 14, Canvas.AIR);
        for (Direction side : Direction.Plane.HORIZONTAL) c.on(ModBlocks.FLUORESCENT_LIGHT, 10 + side.getStepX() * 4, 3, 10 + side.getStepZ() * 4, AttachFace.WALL, side);
        for (int x = 8; x <= 12; x++) for (int z = 8; z <= 12; z++) for (int y = 4; y < 7; y++) c.put(x, y, z, ModBlocks.PLATING);
        return c;
    }

    static Canvas arrival(RandomSource r) {
        Canvas c = room(Looks.LIVING, 21, 7, 21, r, NORTH, SOUTH, EAST, WEST);
        for (int x = 7; x <= 13; x++) for (int z = 7; z <= 13; z++) if (x == 7 || x == 13 || z == 7 || z == 13) for (int y = 0; y < 7; y++)
            c.put(x, y, z, y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING);
        c.fill(9, 0, 13, 11, 2, 13, Canvas.AIR);
        c.door(ModBlocks.BLAST_DOOR, 10, 0, 13, SOUTH);
        c.on(ModBlocks.LIFT_PANEL, 7, 1, 14, AttachFace.WALL, SOUTH);
        c.sign(5, 13, 1, 14, SOUTH);
        for (int x : new int[] {3, 17}) for (int z : new int[] {3, 17}) {
            for (int y = 0; y < 7; y++) c.put(x, y, z, y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.STAINED_CONCRETE);
            c.lamp(x, 6, z + (z < 10 ? 1 : -1), EAST);
        }
        for (int i = 2; i < 21; i += 4) for (int j : new int[] {4, 16}) { c.lamp(i, 6, j, EAST); c.lamp(j, 6, i, NORTH); }
        // the desk everyone had to pass
        for (int x = 14; x <= 18; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 16, SOUTH);
        c.prop(ModBlocks.LAB_MONITOR, 15, 1, 16, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 18, 0, 17, NORTH);
        for (int x : new int[] {4, 5, 6}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 15, SOUTH);
        for (int z : new int[] {4, 5, 6}) c.tall(ModBlocks.LOCKER, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 14, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 15, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 1, 15, EAST);
        c.flat(ModBlocks.GURNEY, 6, 0, 18, NORTH);
        c.flat(ModBlocks.BODY_BAG, 8, 0, 17, WEST);
        c.flat(ModBlocks.BODY_BAG, 18, 0, 5, NORTH);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 5, 0, 20, 5, 0);
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 5, 1, 0, 5, 20);
        java.util.function.Consumer<net.minecraft.world.level.block.state.BlockState> front = s -> { // the lift may open to any side
            for (int i = 9; i <= 11; i++) for (int j : new int[] {4, 5, 6, 14, 15, 16}) { c.put(i, 0, j, s); c.put(j, 0, i, s); }
        };
        front.accept(ModBlocks.PLATING.get().defaultBlockState());
        c.litter(5, RUBBISH);
        front.accept(Canvas.AIR);
        c.grow(ModBlocks.BLOOD_SPLATTER, 30, 10, 16, 2.4);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 14, 10, 14, 2);
        return c;
    }

    /** Two storeys round a tank that everyone could see from their door. */
    static Canvas atrium(RandomSource r) {
        Canvas c = room(Looks.LIVING, 45, 13, 21, r, NORTH, SOUTH, EAST, WEST);
        for (int z : new int[] {0, 16}) { // a balcony down either side
            c.fill(0, 5, z, 44, 5, z + 4, ModBlocks.PLATING);
            int edge = z == 0 ? 4 : 16, back = z == 0 ? -1 : 21;
            c.bars(0, 6, edge, 44, 6, edge);
            for (int x = 6; x < 45; x += 8) for (int y = 0; y < 13; y++) if (c.free(x, y, edge) || y == 6) c.put(x, y, edge, ModBlocks.STAINED_CONCRETE);
            for (int x = 2; x < 44; x += 8) { // the doors of rooms nobody gets into any more
                c.put(x, 5, back, ModBlocks.PLATING);
                for (int y = 6; y <= 8; y++) for (int i = -1; i <= 1; i++) c.put(x + i, y, back, y == 8 || i != 0 ? ModBlocks.PLATING : r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.DENTED_PLATING);
                c.lamp(x, 12, z == 0 ? 1 : 19, EAST);
                c.lamp(x, 4, z == 0 ? 2 : 18, EAST);
                if (r.nextInt(3) == 0) c.grow(ModBlocks.BLOODY_HANDPRINTS, 6, x, z == 0 ? 0 : 20, 1);
            }
        }
        for (int side = 0; side < 2; side++) { // stairs up to each
            int z0 = side == 0 ? 5 : 14, step = side == 0 ? 1 : -1, from = side == 0 ? 9 : 35;
            for (int i = 0; i < 6; i++) for (int z = z0; z <= z0 + 1; z++) {
                c.stair(Looks.named("annex_concrete_stairs"), from + i * step, i, z, step > 0 ? EAST : WEST);
                for (int y = 0; y < i; y++) c.put(from + i * step, y, z, ModBlocks.CONCRETE);
            }
            int top = from + 6 * step;
            for (int x = Math.min(top, top + 2 * step); x <= Math.max(top, top + 2 * step); x++) {
                for (int z = z0; z <= z0 + 1; z++) c.put(x, 5, z, ModBlocks.PLATING);
                c.put(x, 6, side == 0 ? 4 : 16, Canvas.AIR);
                c.bars(x, 6, side == 0 ? 6 : 14, x, 6, side == 0 ? 6 : 14);
            }
        }
        // the tank
        for (int y = 0; y < 13; y++) for (int x = 19; x <= 25; x++) for (int z = 7; z <= 13; z++) {
            int a = Math.abs(x - 22), b = Math.abs(z - 10);
            if (a + b > 5) continue;
            boolean rim = a + b == 5 || a == 3 || b == 3, metal = y == 0 || y >= 11;
            if (metal) c.put(x, y, z, y == 0 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING);
            else if (rim) c.put(x, y, z, y == 5 ? ModBlocks.PLATING.get().defaultBlockState() : Blocks.CYAN_STAINED_GLASS.defaultBlockState());
            else c.put(x, y, z, a + b == 0 && y % 4 == 2 ? Blocks.SEA_LANTERN.defaultBlockState() : a + b <= 1 && y > 2 && y < 10 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Blocks.WATER.defaultBlockState());
        }
        for (int x = 4; x < 45; x += 6) for (int z : new int[] {7, 13}) c.lamp(x, 12, z, EAST);
        for (int x = 6; x < 45; x += 8) for (int z : new int[] {4, 16}) for (int y : new int[] {3, 8}) { // the ceiling is too far up to light the floor
            if (r.nextInt(6) > 0) c.on(ModBlocks.FLUORESCENT_LIGHT, x, y, z == 4 ? 5 : 15, AttachFace.WALL, z == 4 ? SOUTH : NORTH);
        }
        for (int x = 4; x < 45; x += 4) for (int z : new int[] {1, 19}) { c.lamp(x, 4, z, EAST); c.lamp(x, 12, z, EAST); }
        for (int x : new int[] {12, 13, 31, 32}) for (int z : new int[] {9, 11}) c.prop(ModBlocks.STEEL_TABLE, x, 0, z, SOUTH);
        for (int x : new int[] {4, 5, 39, 40}) c.stair(Looks.named("annex_plating_stairs"), x, 0, 9, NORTH);
        for (int x : new int[] {3, 11, 27, 41}) c.prop(ModBlocks.FILING_CABINET, x, 0, 0, SOUTH);
        for (int x : new int[] {17, 33}) c.tall(ModBlocks.LOCKER, x, 0, 20, NORTH);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 11, 8, 44, 11, 8);
        for (int x = 0; x < 45; x++) if (c.free(x, 11, 12)) c.put(x, 11, 12, x % 9 == 4 ? ModBlocks.TORN_VENT_DUCT : ModBlocks.VENT_DUCT);
        c.flat(ModBlocks.BODY_BAG, 28, 0, 8, NORTH);
        c.flat(ModBlocks.GURNEY, 15, 0, 13, EAST);
        c.litter(10, RUBBISH);
        c.litter(3, List.of(ModBlocks.GUT_PILE, ModBlocks.BONE_PILE, ModBlocks.BODY_BAG));
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 28, 10, 4);
        c.grow(ModBlocks.FLESH_GROWTH, 40, 22, 10, 3);
        return c;
    }

    static Canvas dorms(RandomSource r) {
        Canvas c = room(Looks.LIVING, 19, 4, 15, r, NORTH, SOUTH);
        for (int x : new int[] {5, 13}) c.fill(x, 0, 3, x, 2, 11, ModBlocks.CONCRETE); // low walls make three bays
        for (int z = 1; z < 15; z += 3) {
            c.flat(ModBlocks.PRISON_BUNK, 0, 0, z, WEST);
            c.flat(ModBlocks.PRISON_BUNK, 18, 0, z, EAST);
            if (z > 2 && z < 12) {
                c.flat(ModBlocks.PRISON_BUNK, 4, 0, z, EAST);
                c.flat(ModBlocks.PRISON_BUNK, 14, 0, z, WEST);
                c.tall(ModBlocks.LOCKER, 6, 0, z, EAST);
                c.tall(ModBlocks.LOCKER, 12, 0, z, WEST);
                c.tall(ModBlocks.LOCKER, 6, 0, z + 1, EAST);
            }
            c.prop(r.nextBoolean() ? ModBlocks.FILING_CABINET : ModBlocks.CARDBOARD_BOXES, 0, 0, z + 1, EAST);
            c.prop(r.nextBoolean() ? ModBlocks.FILING_CABINET : ModBlocks.TRASH_BAGS, 18, 0, z + 1, WEST);
        }
        c.lamps(3, 4, 4, NORTH);
        c.flat(ModBlocks.BODY_BAG, 9, 0, 6, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 24, 2, 5, 1.6);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 16, 16, 9, 2);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 10, 18, 4, 1.6);
        c.litter(4, RUBBISH);
        return c;
    }

    static Canvas washroom(RandomSource r) {
        Canvas c = room(Looks.WET, 15, 4, 11, r, NORTH);
        for (int x = 0; x < 15; x += 3) { // stalls along the back
            if (x > 0) c.fill(x - 1, 0, 8, x - 1, 2, 10, ModBlocks.PLATING);
            c.prop(ModBlocks.PRISON_TOILET, x, 0, 10, NORTH);
            if (r.nextInt(3) > 0 && x < 13) c.fill(x, 0, 8, x, 1, 8, ModBlocks.DENTED_PLATING);
        }
        for (int z = 1; z <= 6; z++) { // showers
            c.put(14, -1, z, z % 2 == 0 ? ModBlocks.DRAIN : ModBlocks.GRIMY_TILES);
            c.put(13, -1, z, z == 3 ? ModBlocks.BLOODY_DRAIN : ModBlocks.GRIMY_TILES);
        }
        c.pipe(ModBlocks.STEEL_PIPE, 14, 3, 0, 14, 3, 7);
        for (int z : new int[] {1, 3, 5}) c.pipe(z == 3 ? ModBlocks.BURST_PIPE : ModBlocks.RUSTED_PIPE, 14, 2, z, 14, 2, z);
        c.fill(12, 0, 0, 12, 2, 0, ModBlocks.TILES);
        for (int z = 2; z <= 6; z++) c.put(0, 0, z, Blocks.CAULDRON.defaultBlockState());
        for (int z = 2; z <= 6; z++) c.put(-1, 1, z, z == 4 ? ModBlocks.BROKEN_TILES.get().defaultBlockState() : Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState());
        c.lamps(3, 4, 4, EAST);
        c.flat(ModBlocks.BODY_BAG, 13, 0, 5, NORTH);
        c.tall(ModBlocks.HANGING_BODY_BAG, 4, 2, 5, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 34, 12, 4, 1.6);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 14, 4, 8, 2);
        c.grow(ModBlocks.FLESH_GROWTH, 20, 14, 5, 1.2);
        return c;
    }

    static Canvas cafeteria(RandomSource r) {
        Canvas c = room(Looks.LIVING, 21, 5, 19, r, NORTH, WEST);
        for (int z = 3; z <= 13; z += 5) for (int x : new int[] {4, 13}) for (int i = 0; i < 4; i++) { // a table with a bench on either side
            if (r.nextInt(9) == 0) continue;
            c.prop(ModBlocks.STEEL_TABLE, x + i, 0, z, NORTH);
            c.stair(Looks.named("annex_plating_stairs"), x + i, 0, z - 1, SOUTH);
            c.stair(Looks.named("annex_plating_stairs"), x + i, 0, z + 1, NORTH);
        }
        for (int x = 3; x <= 17; x++) { // the counter
            c.put(x, 0, 16, ModBlocks.PLATING);
            if (x % 4 != 3) c.put(x, 1, 16, x % 3 == 0 ? Canvas.facing(ModBlocks.SURGICAL_TRAY, NORTH) : Canvas.AIR);
        }
        c.fill(3, 3, 16, 17, 4, 16, ModBlocks.CONCRETE);
        for (int x : new int[] {5, 9, 13, 17}) c.tall(ModBlocks.METAL_SHELF, x, 0, 18, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 7, 0, 18, NORTH);
        c.lamps(4, 5, 4, EAST);
        c.sign(3, 20, 2, 6, WEST);
        c.flat(ModBlocks.BODY_BAG, 10, 0, 9, EAST);
        c.prop(ModBlocks.GUT_PILE, 14, 1, 8, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 14, 9, 2.6);
        c.grow(ModBlocks.FLESH_GROWTH, 26, 20, 18, 2);
        c.litter(7, RUBBISH);
        return c;
    }

    static Canvas kitchen(RandomSource r) {
        Canvas c = room(Looks.WET, 13, 4, 11, r, WEST, EAST);
        for (int x = 1; x < 12; x++) {
            BlockState counter = x % 4 == 0 ? Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, SOUTH) : x % 4 == 2 ? Blocks.CAULDRON.defaultBlockState() : Canvas.facing(ModBlocks.STEEL_TABLE, SOUTH);
            c.put(x, 0, 0, counter);
            if (x % 4 == 1) c.prop(r.nextBoolean() ? ModBlocks.SURGICAL_TRAY : ModBlocks.LAB_GLASSWARE, x, 1, 0, SOUTH);
        }
        for (int x = 4; x <= 8; x++) {
            c.prop(ModBlocks.STEEL_TABLE, x, 0, 5, NORTH);
            c.prop(ModBlocks.MEAT_HOOK, x, 3, 8, NORTH);
        }
        c.prop(ModBlocks.GUT_PILE, 6, 1, 5, NORTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 4, 1, 5, NORTH);
        c.tall(ModBlocks.HANGING_BODY_BAG, 5, 2, 9, NORTH);
        c.tall(ModBlocks.HANGING_BODY_BAG, 7, 2, 9, NORTH);
        for (int x : new int[] {1, 2, 10, 11}) c.tall(ModBlocks.METAL_SHELF, x, 0, 10, NORTH);
        c.put(6, -1, 7, ModBlocks.BLOODY_DRAIN);
        for (int x = 4; x <= 8; x += 2) c.put(x, 3, 1, Canvas.AIR);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 3, 0, 12, 3, 0);
        c.lamp(2, 3, 3, EAST); c.lamp(6, 3, 3, EAST); c.lamp(10, 3, 3, EAST); c.lamp(2, 3, 7, EAST); c.lamp(6, 3, 6, EAST); c.lamp(10, 3, 7, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 6, 7, 2);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 10, 11, 7, 2);
        c.litter(3, RUBBISH);
        return c;
    }

    /** Things as high as a person stand round an empty middle, where the first mini boss is to sleep. */
    static Canvas freezer(RandomSource r) {
        Canvas c = room(Looks.COLD, 15, 6, 15, r, NORTH);
        for (int x : new int[] {2, 12}) for (int z : new int[] {3, 11}) {
            for (int i = 0; i < 3; i++) for (int y = 0; y < 4; y += 2) c.tall(ModBlocks.METAL_SHELF, x, y, z - 1 + i, x < 7 ? EAST : WEST);
        }
        for (int x : new int[] {4, 10}) for (int z : new int[] {2, 4, 10, 12}) {
            c.put(x, 5, z, Canvas.facing(ModBlocks.MEAT_HOOK, NORTH));
            c.tall(ModBlocks.HANGING_BODY_BAG, x, 3, z, r.nextBoolean() ? NORTH : EAST);
            if (r.nextBoolean()) c.tall(ModBlocks.HANGING_BODY_BAG, x, 1, z, NORTH);
        }
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) { // rime, thickest in the corners
            double out = Math.max(Math.abs(x - 7), Math.abs(z - 7)) / 7.0;
            if (c.free(x, 0, z) && r.nextDouble() < .25 + out * .7) c.put(x, 0, z, out > .8 && r.nextInt(3) == 0 ? Blocks.SNOW.defaultBlockState()
                    : ModBlocks.RIME.get().defaultBlockState().setValue(com.halcyon.deco.Rime.PERMANENT, true));
        }
        for (int x : new int[] {4, 10}) c.put(x, 4, 0, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(com.halcyon.deco.Fan.FACING, SOUTH));
        c.lamps(5, 6, 4, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 7, 10, 2.4);
        return c;
    }

    /** Where the power of the floor comes from. */
    static Canvas generators(RandomSource r) {
        Canvas c = room(Looks.PLANT, 19, 6, 15, r, NORTH, EAST);
        for (int x : new int[] {3, 9, 15}) { // three machines, one of them dead
            boolean dead = x == 15;
            c.fill(x - 1, 0, 6, x + 1, 2, 11, dead ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
            c.fill(x - 1, 0, 6, x + 1, 0, 11, ModBlocks.HAZARD_CONCRETE);
            c.put(x, 1, 5, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(com.halcyon.deco.Fan.FACING, NORTH));
            for (int z : new int[] {7, 10}) c.pipe(dead ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE, x, 3, z, x, 5, z);
            c.pipe(dead ? ModBlocks.BURST_PIPE : ModBlocks.STEEL_PIPE, x, 4, 7, x, 4, 10);
            c.put(x - 1, 2, 6, ModBlocks.GRATE);
            c.put(x + 1, 2, 6, ModBlocks.GRATE);
            c.on(ModBlocks.ALARM_LIGHT, x, 3, 6, AttachFace.FLOOR, NORTH);
        }
        c.prop(ModBlocks.CONTROL_CONSOLE, 6, 0, 2, NORTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 5, 0, 2, NORTH);
        for (int z = 3; z <= 9; z += 2) c.prop(ModBlocks.FUSE_BOX, 0, 1, z, EAST);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 4, 0, 0, 4, 14);
        for (int z = 3; z <= 9; z += 2) c.pipe(ModBlocks.STEEL_PIPE, 0, 2, z, 0, 3, z);
        for (int x = 0; x < 19; x++) c.put(x, -1, 4, ModBlocks.GRATE.get().defaultBlockState());
        c.prop(ModBlocks.CABLE_SPOOL, 13, 0, 1, SOUTH);
        c.prop(ModBlocks.CABLE_SPOOL, 14, 0, 2, EAST);
        for (int x : new int[] {1, 2}) c.prop(ModBlocks.WASTE_DRUM, x, 0, 13, NORTH);
        c.tall(ModBlocks.GAS_CYLINDERS, 18, 0, 13, WEST);
        c.lamps(5, 6, 4, EAST);
        c.sign(0, 7, 2, 0, SOUTH);
        c.flat(ModBlocks.BODY_BAG, 12, 0, 8, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 12, 6, 2);
        c.grow(ModBlocks.LACQUER_GROWTH, 40, 16, 12, 2.4);
        return c;
    }

    static Canvas pumps(RandomSource r) {
        Canvas c = room(Looks.PLANT, 15, 6, 13, 4, r, SOUTH, WEST);
        c.fill(2, -4, 2, 12, -1, 8, ModBlocks.GRIMY_TILES); // a basin with a walkway over it
        c.fill(3, -3, 3, 11, -1, 7, Canvas.AIR);
        c.fill(3, -3, 3, 11, -2, 7, Blocks.WATER.defaultBlockState());
        c.fill(7, -1, 2, 7, -1, 8, ModBlocks.GRATE);
        for (int x = 2; x <= 12; x++) for (int z : new int[] {2, 8}) if (x != 7) c.bars(x, 0, z, x, 0, z);
        for (int z = 3; z <= 7; z++) for (int x : new int[] {2, 12}) c.bars(x, 0, z, x, 0, z);
        for (int x : new int[] {4, 10}) {
            c.pipe(ModBlocks.STEEL_PIPE, x, 0, 5, x, 5, 5);
            c.put(x, -1, 5, ModBlocks.STEEL_PIPE);
            c.put(x, 1, 5, ModBlocks.RUSTED_PLATING);
            c.put(x, 2, 5, ModBlocks.PLATING);
        }
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 4, 5, 14, 4, 5);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 3, 0, 14, 3, 0);
        c.prop(ModBlocks.CONTROL_CONSOLE, 13, 0, 11, NORTH);
        for (int x : new int[] {2, 4, 6, 8}) c.prop(ModBlocks.FUSE_BOX, x, 1, 0, SOUTH);
        c.prop(ModBlocks.WASTE_DRUM, 14, 0, 0, WEST);
        c.prop(ModBlocks.WASTE_DRUM, 14, 0, 1, WEST);
        c.lamps(5, 4, 4, EAST);
        c.grow(ModBlocks.LACQUER_GROWTH, 40, 11, 2, 2);
        c.grow(ModBlocks.BLOOD_SPLATTER, 16, 7, 9, 1.4);
        return c;
    }

    /** Hidden. Someone was raising them down here. */
    static Canvas nursery(RandomSource r) {
        Canvas c = room(new Canvas.Look(ModBlocks.PADDED_WALL, ModBlocks.CLAWED_PADDED_WALL, null, ModBlocks.TILES, ModBlocks.BLOODY_TILES, ModBlocks.CEILING, .35f), 13, 4, 11, r, SOUTH);
        for (int x = 1; x < 12; x += 2) {
            for (int i = 0; i < 2; i++) c.put(x, i, 0, Canvas.facing(ModBlocks.SPECIMEN_TANK, SOUTH).setValue(com.halcyon.deco.Pair.CELL, i).setValue(SpecimenTank.CONTENT, r.nextInt(5) == 0 ? 2 : 1));
        }
        for (int x : new int[] {2, 5, 8}) {
            c.flat(ModBlocks.GURNEY, x, 0, 4, NORTH);
            c.tall(ModBlocks.IV_STAND, x + 1, 0, 4, NORTH);
        }
        for (int z = 2; z < 8; z += 2) c.prop(ModBlocks.SHACKLES, 12, 1, z, WEST);
        c.prop(ModBlocks.STEEL_TABLE, 0, 0, 5, EAST);
        c.prop(ModBlocks.LAB_MONITOR, 0, 1, 5, EAST);
        c.prop(ModBlocks.STEEL_TABLE, 0, 0, 6, EAST);
        c.prop(ModBlocks.SURGICAL_TRAY, 0, 1, 6, EAST);
        c.lamps(3, 4, 4, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 70, 9, 5, 2.6);
        c.grow(ModBlocks.BLOOD_SPLATTER, 24, 4, 6, 2);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 14, 1, 9, 2);
        return c;
    }

    /** Hidden. Somebody lasted a while in here. */
    static Canvas hideout(RandomSource r) {
        Canvas c = room(Looks.PLANT, 7, 3, 7, r, NORTH);
        for (int x = 2; x <= 4; x++) for (int y = 0; y < 3; y++) c.put(x, y, -1, y == 0 && x == 3 ? Canvas.AIR : ModBlocks.STAINED_CONCRETE.get().defaultBlockState()); // only a hole to crawl through
        c.on(ModBlocks.BROKEN_VENT_COVER, 3, 0, 0, AttachFace.WALL, SOUTH);
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 6, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 6, 0, 6, WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 6, 0, 5, WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 6, 0, 1, WEST);
        c.prop(ModBlocks.TRASH_BAGS, 0, 0, 1, EAST);
        c.prop(ModBlocks.LEANING_PALLET, 0, 0, 3, EAST);
        c.lamp(3, 2, 4, EAST);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 40, 3, 6, 2.4);
        c.prop(ModBlocks.BONE_PILE, 5, 0, 3, NORTH);
        return c;
    }

    /** Nothing gets in here. */
    static Canvas safe(RandomSource r) {
        Canvas c = room(Looks.SAFE, 9, 4, 7, r, NORTH);
        for (int i = -1; i <= 1; i++) for (int y = 0; y < 3; y++) c.put(4 + i, y, -1, i == 0 && y < 2 ? ModBlocks.ANNEX_DOOR.get().defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, SOUTH)
                .setValue(net.minecraft.world.level.block.DoorBlock.HALF, y == 0 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) : ModBlocks.PLATING.get().defaultBlockState());
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 5, WEST);
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 1, WEST); // and the west wall's middle
        for (int x = 3; x <= 5; x++) c.tall(ModBlocks.LOCKER, x, 0, 6, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 7, 0, 6, NORTH);
        c.prop(ModBlocks.STEEL_TABLE, 8, 0, 5, WEST); // the east wall's middle stays clear: a duct comes out there
        c.prop(ModBlocks.LAB_MONITOR, 8, 1, 5, WEST);
        c.prop(ModBlocks.STEEL_TABLE, 8, 0, 4, WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 8, 0, 1, WEST);
        for (int x : new int[] {2, 6}) for (int z : new int[] {1, 4}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, z, AttachFace.CEILING, EAST);
        c.sign(3, 2, 2, 0, SOUTH);
        return c;
    }

    /** Locked. */
    static Canvas store(RandomSource r) {
        Canvas c = room(Looks.PLANT, 11, 4, 9, r, SOUTH);
        for (int x = 0; x < 11; x += 2) c.tall(ModBlocks.METAL_SHELF, x, 0, 0, SOUTH);
        for (int x = 1; x < 11; x += 2) if (r.nextInt(3) > 0) c.prop(r.nextBoolean() ? ModBlocks.SUPPLY_CRATE : ModBlocks.SPECIMEN_CRATE, x, 0, 0, SOUTH);
        for (int z = 2; z <= 6; z++) {
            Supplier<? extends Block> thing = z % 2 == 0 ? ModBlocks.LOADED_PALLET : r.nextBoolean() ? ModBlocks.PALLET_STACK : ModBlocks.SUPPLY_CRATE;
            c.prop(thing, 0, 0, z, EAST);
            if (z % 2 == 1) c.prop(ModBlocks.SUPPLY_CRATE, 0, 1, z, EAST);
            c.tall(z % 3 == 0 ? ModBlocks.GAS_CYLINDERS : ModBlocks.LOCKER, 10, 0, z, WEST);
        }
        c.prop(ModBlocks.WOODEN_PALLET, 4, 0, 4, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 5, 0, 4, NORTH);
        c.prop(ModBlocks.CABLE_SPOOL, 8, 0, 3, NORTH);
        c.lamps(3, 4, 3, EAST);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 10, 5, 8, 2);
        return c;
    }

    /** Where the car stands in {@link #elevator}. Its doors look north, to the way in. */
    static final net.minecraft.core.BlockPos CAR = new net.minecraft.core.BlockPos(7, 0, 12);

    /** The way down: a hall with the car that goes to the next floor. lift/Lifts.java builds the car itself, as it does where a lift arrives. */
    static Canvas elevator(RandomSource r) {
        Canvas c = room(Looks.PLANT, 15, 7, 17, 3, r, NORTH);
        for (int x = 4; x <= 10; x++) for (int z = 9; z <= 15; z++) for (int y = -2; y < 7; y++) {
            boolean shell = x == 4 || x == 10 || z == 9 || z == 15 || y >= 4;
            c.put(x, y, z, shell ? y == 1 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState() : y == -2 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : y == -1 ? ModBlocks.GRATE.get().defaultBlockState() : Canvas.AIR);
        }
        c.fill(6, 0, 9, 8, 2, 9, Canvas.AIR);
        c.door(ModBlocks.BLAST_DOOR, 7, 0, 9, NORTH);
        c.on(ModBlocks.LIFT_PANEL, 10, 1, 8, AttachFace.WALL, NORTH);
        c.sign(5, 4, 1, 8, NORTH);
        for (int x : new int[] {1, 13}) for (int z : new int[] {2, 6}) { for (int y = 0; y < 7; y++) c.put(x, y, z, y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.STAINED_CONCRETE); }
        for (int z : new int[] {2, 6}) { c.lamp(4, 6, z, EAST); c.lamp(10, 6, z, EAST); }
        c.on(ModBlocks.ALARM_LIGHT, 7, 4, 8, AttachFace.WALL, NORTH);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 5, 16, 3, 5, 16);
        c.pipe(ModBlocks.RUSTED_PIPE, 11, 5, 16, 14, 5, 16);
        for (int z : new int[] {12, 13}) { c.prop(ModBlocks.WASTE_DRUM, 1, 0, z, EAST); c.prop(ModBlocks.CONCRETE_BARRIER, 13, 0, z, WEST); }
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 7, 6, 2);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 8, 7, 8, 1.5);
        return c;
    }

    /** The way down: a stair winding round a pillar, 12 blocks for every turn. */
    static Canvas stairwell(RandomSource r) {
        return stairwell(r, 12);
    }

    /** @param down how far the floor below is, 12 for each time round. The ways out at the bottom are under those at the top. */
    static Canvas stairwell(RandomSource r, int down) {
        Canvas c = room(Looks.PLANT, 15, 6, 15, down + 1, r, NORTH, EAST);
        for (int y = -down - 1; y <= -2; y++) for (int x = 2; x <= 12; x++) for (int z = 2; z <= 12; z++) {
            boolean edge = x == 2 || x == 12 || z == 2 || z == 12;
            c.put(x, y, z, edge ? y % 6 == 0 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : ModBlocks.STAINED_CONCRETE.get().defaultBlockState() : y == -down - 1 ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
        }
        for (int i = -2; i <= 2; i++) for (int y = 0; y <= 3; y++) {
            boolean frame = Math.abs(i) == 2 || y == 3;
            c.put(7 + i, y - down, 2, frame ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
            c.put(12, y - down, 7 + i, frame ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR);
        }
        c.fill(3, -1, 3, 11, -1, 11, Canvas.AIR);
        c.fill(6, -down, 6, 8, 5, 8, ModBlocks.CONCRETE);
        int[][] corners = {{3, 3}, {9, 3}, {9, 9}, {3, 9}};
        Direction[] ways = {EAST, SOUTH, WEST, NORTH};
        for (int leg = 0; leg * 3 < down; leg++) {
            int[] at = corners[leg % 4];
            Direction go = ways[leg % 4], side = go.getClockWise();
            int y = -leg * 3 - 1;
            c.fill(at[0], y, at[1], at[0] + 2, y, at[1] + 2, ModBlocks.PLATING);
            int sx = go == EAST ? at[0] + 3 : go == WEST ? at[0] - 1 : at[0] + (side == EAST ? 0 : 2), sz = go == SOUTH ? at[1] + 3 : go == NORTH ? at[1] - 1 : at[1] + (side == SOUTH ? 0 : 2);
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                int x = sx + go.getStepX() * i + side.getStepX() * j, z = sz + go.getStepZ() * i + side.getStepZ() * j;
                c.stair(Looks.named("annex_plating_stairs"), x, y - i, z, go.getOpposite());
                c.put(x, y - i - 1, z, ModBlocks.RUSTED_PLATING);
            }
        }
        for (int i = 3; i <= 11; i++) { // a rail round the hole, but not at its corner
            c.bars(i, 0, 12, i, 0, 12);
            c.bars(12, 0, i, 12, 0, i);
            if (i > 5) { c.bars(i, 0, 2, i, 0, 2); c.bars(2, 0, i, 2, 0, i); }
        }
        c.lamps(5, 5, 5, EAST);
        for (int leg = 0; leg * 3 < down; leg++) { int[] at = corners[leg % 4]; Direction out = ways[leg % 4].getCounterClockWise();
            int x = out.getAxis() == Direction.Axis.X ? out == WEST ? 3 : 11 : at[0] + 1, z = out.getAxis() == Direction.Axis.Z ? out == NORTH ? 3 : 11 : at[1] + 1;
            if (leg > 0) c.on(ModBlocks.FLUORESCENT_LIGHT, x, -leg * 3 + 2, z, AttachFace.WALL, out.getOpposite()); }
        c.on(ModBlocks.ALARM_LIGHT, 7, 3, 5, AttachFace.WALL, NORTH);
        c.sign(6, 7, 1, 5, NORTH);
        c.tall(ModBlocks.GAS_CYLINDERS, 0, 0, 14, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 3, 1, 1.6);
        return c;
    }
}
