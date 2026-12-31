package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.registry.ModBlocks;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** The rooms that the later floors are known by, one or two to each. Props stand along the walls and in the middle, never in a doorway. */
final class Depths {
    private Depths() {}

    private static Canvas room(Canvas.Look look, int w, int h, int d, RandomSource r, net.minecraft.core.Direction... doors) { return Quarters.room(look, w, h, d, r, doors); }
    private static BlockState b(net.minecraft.world.level.block.Block block) { return block.defaultBlockState(); }

    /** An existing room in the materials of another floor. */
    static Function<RandomSource, Canvas> skin(Function<RandomSource, Canvas> painter, Canvas.Look from, Canvas.Look to) {
        return r -> painter.apply(r).reskin(from, to);
    }

    /** The safe room of the deeper floors: bunks, lockers, and a counter for whoever trades there. */
    static Canvas safe(RandomSource r) {
        Canvas c = room(Looks.SAFE, 11, 4, 9, r, NORTH);
        for (int i = -1; i <= 1; i++) for (int y = 0; y < 3; y++) c.put(5 + i, y, -1, i == 0 && y < 2 ? ModBlocks.ANNEX_DOOR.get().defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, SOUTH)
                .setValue(net.minecraft.world.level.block.DoorBlock.HALF, y == 0 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) : ModBlocks.PLATING.get().defaultBlockState());
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 7, WEST);
        c.flat(ModBlocks.PRISON_BUNK, 0, 0, 1, WEST);
        for (int x = 1; x <= 3; x++) c.tall(ModBlocks.LOCKER, x, 0, 8, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 10, 0, 1, WEST);
        c.prop(ModBlocks.STEEL_TABLE, 10, 0, 7, WEST);
        c.prop(ModBlocks.LAB_MONITOR, 10, 1, 7, WEST);
        for (int x : new int[] {6, 8}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 6, NORTH); // the counter, with a gap he looks through
        c.marks.add(new Canvas.Mark("merchant", new BlockPos(7, 0, 8)));
        for (int x : new int[] {2, 8}) for (int z : new int[] {2, 6}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, z, AttachFace.CEILING, EAST);
        c.sign(3, 2, 2, 0, SOUTH);
        return c;
    }

    /** Frost on the floor that never melts. */
    private static void rime(Canvas c, int x0, int z0, int x1, int z1, double much) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (c.clear(x, z) && c.random.nextDouble() < much) c.put(x, 0, z, ModBlocks.RIME.get().defaultBlockState().setValue(com.halcyon.deco.Rime.PERMANENT, true));
    }

    /** Mess: where the meat hung. */
    static Canvas coldstore(RandomSource r) {
        Canvas c = room(Looks.COLD, 17, 5, 13, r, SOUTH, EAST);
        for (int x = 2; x < 15; x += 3) for (int z = 2; z < 10; z += 2) {
            c.put(x, 4, z, Canvas.facing(ModBlocks.MEAT_HOOK, NORTH));
            if (r.nextInt(3) > 0) c.tall(ModBlocks.HANGING_BODY_BAG, x, 2, z, r.nextBoolean() ? NORTH : EAST);
        }
        for (int x = 0; x < 17; x += 2) if (x != 8) c.prop(r.nextBoolean() ? ModBlocks.SUPPLY_CRATE : ModBlocks.CARDBOARD_BOXES, x, 0, 0, SOUTH);
        for (int z = 1; z < 12; z += 3) c.tall(ModBlocks.METAL_SHELF, 0, 0, z, EAST);
        rime(c, 0, 0, 16, 12, .5);
        c.grow(ModBlocks.BLOOD_SPLATTER, 30, 8, 5, 3);
        c.lamps(4, 5, 5, EAST);
        return c;
    }

    /** Stores: racks to the roof, and the truck that served them. */
    static Canvas warehouse(RandomSource r) {
        Canvas c = room(Looks.PLANT, 25, 7, 19, r, SOUTH, NORTH, EAST);
        for (int x = 3; x < 22; x += 6) for (int z = 3; z < 16; z++) if (z != 9) for (int y = 0; y < 5; y += 2) {
            c.tall(ModBlocks.METAL_SHELF, x, y, z, EAST);
            c.tall(ModBlocks.METAL_SHELF, x + 1, y, z, WEST);
        }
        for (int i = 0; i < 14; i++) c.prop(r.nextBoolean() ? ModBlocks.LOADED_PALLET : ModBlocks.SUPPLY_CRATE, 6 + r.nextInt(3) * 6 - (r.nextBoolean() ? 0 : 1) + (r.nextBoolean() ? 0 : -6 + 6), 0, 1 + r.nextInt(2) * 16, NORTH);
        for (int x = 0; x < 25; x += 3) if (Math.abs(x - 12) > 3) c.prop(x % 2 == 0 ? ModBlocks.PALLET_STACK : ModBlocks.SUPPLY_CRATE, x, 0, 18, NORTH);
        // the forklift, dead where it stopped
        c.fill(11, 0, 8, 12, 0, 10, b(Blocks.YELLOW_CONCRETE));
        c.put(11, 1, 10, b(Blocks.YELLOW_CONCRETE)); c.put(12, 1, 10, b(Blocks.BLACK_CONCRETE));
        c.put(11, 1, 8, b(Blocks.IRON_BARS)); c.put(12, 1, 8, b(Blocks.IRON_BARS)); c.put(11, 2, 8, b(Blocks.IRON_BARS)); c.put(12, 2, 8, b(Blocks.IRON_BARS));
        c.prop(ModBlocks.LOADED_PALLET, 11, 0, 7, NORTH); c.prop(ModBlocks.LOADED_PALLET, 12, 0, 7, NORTH);
        c.lamps(6, 6, 6, EAST);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 20, 12, 12, 4);
        return c;
    }

    /** Infirmary: the long ward. */
    static Canvas ward(RandomSource r) {
        Canvas c = room(Looks.LAB, 23, 5, 13, r, EAST, WEST);
        for (int x = 2; x < 22; x += 3) for (int z : new int[] {1, 11}) {
            c.flat(ModBlocks.GURNEY, x, 0, z, z == 1 ? SOUTH : NORTH);
            if (r.nextBoolean()) c.tall(ModBlocks.IV_STAND, x + 1, 0, z == 1 ? 0 : 12, z == 1 ? SOUTH : NORTH);
            if (x < 20) for (int k = 0; k < 3; k++) for (int y = 0; y < 3; y++) if (r.nextInt(6) > 0) c.put(x + 2, y, z == 1 ? k : 12 - k, b(r.nextInt(5) == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL)); // curtains
        }
        for (int x : new int[] {10, 11, 12}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 6, SOUTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 11, 1, 6, SOUTH); c.prop(ModBlocks.LAB_MONITOR, 10, 1, 6, SOUTH);
        c.prop(ModBlocks.FILING_CABINET, 12, 1, 6, SOUTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 60, 11, 6, 6);
        c.grow(ModBlocks.FLESH_GROWTH, 40, 4 + r.nextInt(15), 2, 2);
        c.lamps(4, 5, 4, EAST);
        return c;
    }

    /** Laboratories: a room within a room, behind glass. */
    static Canvas cleanRoom(RandomSource r) {
        Canvas c = room(Looks.LAB, 17, 5, 15, r, SOUTH, WEST);
        for (int x = 4; x <= 12; x++) for (int z = 3; z <= 10; z++) if (x == 4 || x == 12 || z == 3 || z == 10) for (int y = 0; y < 5; y++)
            c.put(x, y, z, y == 0 || y == 4 ? ModBlocks.PLATING.get().defaultBlockState() : x == 8 && z == 10 && y < 3 ? Canvas.AIR : b(Blocks.LIGHT_GRAY_STAINED_GLASS));
        c.put(8, 0, 10, Canvas.AIR);
        for (int x = 6; x <= 10; x++) c.prop(ModBlocks.STEEL_TABLE, x, 0, 5, SOUTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 6, 1, 5, SOUTH); c.prop(ModBlocks.LAB_MONITOR, 8, 1, 5, SOUTH); c.prop(ModBlocks.LAB_GLASSWARE, 10, 1, 5, SOUTH);
        c.tall(ModBlocks.SPECIMEN_TANK, 5, 0, 8, EAST); c.tall(ModBlocks.SPECIMEN_TANK, 11, 0, 8, WEST);
        for (int z = 2; z < 13; z += 2) c.tall(ModBlocks.LOCKER, 16, 0, z, WEST);
        for (int x = 1; x < 16; x += 3) c.prop(ModBlocks.WASTE_DRUM, x, 0, 0, SOUTH);
        c.grow(ModBlocks.LACQUER_GROWTH, 50, 8, 7, 2);
        c.lamps(4, 4, 4, EAST);
        return c;
    }

    /** Specimen halls: tanks in two rows down a long hall. */
    static Canvas tankHall(RandomSource r) {
        Canvas c = room(Looks.LAB, 27, 7, 11, r, EAST, WEST);
        for (int x = 2; x < 26; x += 3) for (int z : new int[] {1, 9}) {
            for (int dx = 0; dx < 2; dx++) for (int y = 0; y < 5; y++) c.put(x + dx, y, z, y == 0 || y == 4 ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(9) == 0 ? Canvas.AIR : b(r.nextInt(4) == 0 ? Blocks.GREEN_STAINED_GLASS : Blocks.LIME_STAINED_GLASS));
            if (r.nextInt(3) == 0) c.grow(ModBlocks.FLESH_GROWTH, 20, x, z == 1 ? 2 : 8, 1);
        }
        for (int x = 0; x < 27; x++) c.put(x, -1, 5, ModBlocks.GRATE);
        for (int x = 5; x < 24; x += 9) { c.prop(ModBlocks.STEEL_TABLE, x, 0, 5, SOUTH); c.prop(ModBlocks.LAB_MONITOR, x, 1, 5, SOUTH); c.prop(ModBlocks.SPECIMEN_CRATE, x + 1, 0, 5, SOUTH); }
        c.pipe(ModBlocks.STEEL_PIPE, 0, 6, 1, 26, 6, 1); c.pipe(ModBlocks.RUSTED_PIPE, 0, 6, 9, 26, 6, 9);
        c.lamps(6, 6, 5, EAST);
        return c;
    }

    /** Archive: shelves that make their own passages. */
    static Canvas stacks(RandomSource r) {
        Canvas c = room(Looks.ARCHIVE, 21, 5, 21, r, SOUTH, NORTH, EAST, WEST);
        for (int x = 2; x < 19; x += 3) for (int z = 2; z < 19; z++) {
            if (z % 6 == 4 || Math.abs(x - 10) < 2 && Math.abs(z - 10) < 3 || r.nextInt(9) == 0) continue;
            for (int y = 0; y < 4; y++) c.put(x, y, z, b(r.nextInt(7) == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF));
        }
        for (int z = 3; z < 19; z += 5) { c.prop(ModBlocks.FILING_CABINET, 0, 0, z, EAST); c.prop(ModBlocks.FILING_CABINET, 20, 0, z + 1, WEST); }
        c.prop(ModBlocks.STEEL_TABLE, 10, 0, 10, SOUTH); c.prop(ModBlocks.LAB_MONITOR, 10, 1, 10, SOUTH);
        c.litter(8, java.util.List.of(ModBlocks.CARDBOARD_BOXES));
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 30, 10, 10, 6);
        c.lamps(4, 6, 6, EAST);
        return c;
    }

    /** Surgery: where they washed before, and after. */
    static Canvas scrubRoom(RandomSource r) {
        Canvas c = room(Looks.WET, 13, 4, 9, r, SOUTH, NORTH);
        for (int z = 1; z < 8; z += 2) { c.put(0, 0, z, b(Blocks.CAULDRON)); c.put(12, 0, z, r.nextBoolean() ? b(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 2) : b(Blocks.CAULDRON)); }
        for (int x = 1; x < 5; x++) c.tall(ModBlocks.LOCKER, x, 0, 0, SOUTH);
        for (int x = 8; x < 12; x++) c.tall(ModBlocks.LOCKER, x, 0, 8, NORTH);
        c.prop(ModBlocks.STEEL_TABLE, 6, 0, 4, SOUTH); c.prop(ModBlocks.SURGICAL_TRAY, 6, 1, 4, SOUTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 9, 0, 0, SOUTH);
        for (int x = 3; x < 12; x += 4) c.put(x, -1, 4, ModBlocks.BLOODY_DRAIN);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 6, 4, 3);
        c.lamps(3, 4, 4, EAST);
        return c;
    }

    /** Containment: cells of thick glass, some of them broken out of. */
    static Canvas glassCells(RandomSource r) {
        Canvas c = room(Looks.CONTAINMENT, 21, 6, 13, r, SOUTH, EAST, WEST);
        for (int k = 0; k < 4; k++) {
            int x0 = 1 + k * 5;
            boolean burst = r.nextInt(3) == 0;
            for (int x = x0; x < x0 + 4; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 4; y++) {
                boolean edge = z == 4 || x == x0 || x == x0 + 3;
                if (edge) c.put(x, y, z, burst && z == 4 && y < 3 && x > x0 && x < x0 + 3 ? Canvas.AIR : y == 3 ? ModBlocks.PLATING.get().defaultBlockState() : b(Blocks.TINTED_GLASS));
                else if (y == 3) c.put(x, y, z, ModBlocks.PLATING);
            }
            if (burst) c.grow(ModBlocks.FLESH_GROWTH, 40, x0 + 2, 5, 1.6); else c.prop(r.nextBoolean() ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE, x0 + 1, 0, 1, SOUTH);
            c.put(x0 + 1, 2, 1, b(Blocks.LIGHT).setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 5));
        }
        for (int x = 3; x < 20; x += 5) { c.prop(ModBlocks.STEEL_TABLE, x, 0, 9, NORTH); c.prop(ModBlocks.LAB_MONITOR, x, 1, 9, NORTH); }
        for (int x = 1; x < 20; x += 4) c.tall(ModBlocks.GAS_CYLINDERS, x, 0, 12, NORTH);
        c.prop(ModBlocks.SPECIMEN_CRATE, 10, 0, 12, NORTH);
        c.lamps(5, 5, 4, EAST);
        return c;
    }

    /** Intake: benches, and a locker for everything they came in with. */
    static Canvas processing(RandomSource r) {
        Canvas c = room(Looks.CELL, 21, 5, 13, r, SOUTH, NORTH);
        for (int x = 0; x < 21; x++) if (Math.abs(x - 10) > 2) { c.tall(ModBlocks.LOCKER, x, 0, 0, SOUTH); if (x % 3 != 0) c.tall(ModBlocks.LOCKER, x, 0, 12, NORTH); }
        for (int z = 3; z < 10; z += 3) for (int x = 3; x < 18; x++) if (x != 10) c.put(x, 0, z, b(Blocks.SPRUCE_SLAB));
        for (int z = 2; z < 11; z += 2) { c.prop(ModBlocks.SHACKLES, 0, 1, z, EAST); }
        c.bars(18, 0, 5, 20, 3, 5);
        c.prop(ModBlocks.FILING_CABINET, 19, 0, 7, WEST); c.prop(ModBlocks.STEEL_TABLE, 19, 0, 8, WEST); c.prop(ModBlocks.LAB_MONITOR, 19, 1, 8, WEST);
        c.litter(6, java.util.List.of(ModBlocks.CARDBOARD_BOXES, ModBlocks.TRASH_BAGS));
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 40, 10, 6, 5);
        c.lamps(4, 5, 4, EAST);
        return c;
    }

    /** Cell block: two sides of one pane of glass. */
    static Canvas visiting(RandomSource r) {
        Canvas c = room(Looks.CELL, 19, 4, 9, r, SOUTH, NORTH);
        for (int x = 0; x < 19; x++) if (Math.abs(x - 9) > 1) {
            c.put(x, 0, 4, ModBlocks.CONCRETE);
            for (int y = 1; y < 4; y++) c.put(x, y, 4, x % 3 == 0 ? ModBlocks.CONCRETE.get().defaultBlockState() : r.nextInt(8) == 0 ? Canvas.AIR : b(Blocks.GLASS_PANE));
            if (x % 3 == 1) { c.put(x, 0, 3, b(Blocks.SPRUCE_SLAB)); c.put(x, 0, 5, b(Blocks.SPRUCE_SLAB)); }
        }
        c.bars(8, 0, 4, 10, 3, 4);
        c.put(9, 0, 4, Canvas.AIR); c.put(9, 1, 4, Canvas.AIR);
        c.prop(ModBlocks.FILING_CABINET, 0, 0, 0, SOUTH); c.tall(ModBlocks.LOCKER, 18, 0, 8, NORTH);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 50, 9, 4, 5);
        c.grow(ModBlocks.SCRATCHED_TALLIES, 30, 4, 1, 3);
        c.lamps(3, 5, 4, EAST);
        return c;
    }

    /** Solitary: holes in the floor with a grating over each. */
    static Canvas hole(RandomSource r) {
        Canvas c = Quarters.room(Looks.SOLITARY, 15, 4, 15, 4, r, SOUTH, EAST);
        for (int px = 2; px < 13; px += 5) for (int pz = 2; pz < 13; pz += 5) {
            boolean open = r.nextInt(4) == 0;
            for (int x = px; x < px + 2; x++) for (int z = pz; z < pz + 2; z++) {
                for (int y = -3; y < 0; y++) c.put(x, y, z, Canvas.AIR);
                c.put(x, -4, z, ModBlocks.STAINED_CONCRETE);
                c.put(x, -1, z, open ? b(Blocks.LADDER).setValue(net.minecraft.world.level.block.LadderBlock.FACING, SOUTH) : ModBlocks.GRATE.get().defaultBlockState());
            }
            if (open) for (int y = -3; y < 0; y++) { c.put(px, y, pz, b(Blocks.LADDER).setValue(net.minecraft.world.level.block.LadderBlock.FACING, SOUTH)); c.put(px + 1, y, pz, Canvas.AIR); c.put(px, y, pz + 1, Canvas.AIR); c.put(px + 1, y, pz + 1, Canvas.AIR); }
            if (open) { c.put(px + 1, -1, pz, Canvas.AIR); c.put(px, -1, pz + 1, Canvas.AIR); c.put(px + 1, -1, pz + 1, Canvas.AIR); c.put(px, -1, pz, b(Blocks.LADDER).setValue(net.minecraft.world.level.block.LadderBlock.FACING, SOUTH)); }
            c.put(px, -3, pz + 1, r.nextBoolean() ? Canvas.facing(ModBlocks.BONE_PILE, SOUTH) : Canvas.AIR);
        }
        c.grow(ModBlocks.SCRATCHED_TALLIES, 80, 7, 7, 6);
        c.prop(ModBlocks.FILING_CABINET, 0, 0, 0, SOUTH);
        c.lamps(3, 7, 7, EAST);
        return c;
    }

    /** Morgue: the ovens. */
    static Canvas crematory(RandomSource r) {
        Canvas c = room(Looks.MORGUE, 17, 6, 11, r, SOUTH, WEST);
        for (int x = 2; x < 15; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 2; z++) {
            boolean mouth = x % 4 == 0 && y == 1 && z == 1;
            c.put(x, y, z, mouth ? b(Blocks.MAGMA_BLOCK) : y == 4 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : b(Blocks.BRICKS));
        }
        for (int x = 4; x < 15; x += 4) { c.put(x, 1, 1, Canvas.AIR); c.put(x, 1, 0, b(Blocks.MAGMA_BLOCK)); c.flat(ModBlocks.GURNEY, x, 0, 3, NORTH); c.prop(ModBlocks.BONE_PILE, x, 1, 1, SOUTH); }
        for (int x = 1; x < 16; x += 3) c.flat(ModBlocks.BODY_BAG, x, 0, 9, EAST);
        c.tall(ModBlocks.GAS_CYLINDERS, 16, 0, 1, WEST); c.tall(ModBlocks.GAS_CYLINDERS, 16, 0, 2, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 16, 0, 9, WEST);
        c.pipe(ModBlocks.RUSTED_PIPE, 8, 5, 2, 8, 5, 10);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 8, 6, 4);
        c.lamps(5, 5, 4, EAST);
        return c;
    }

    /** Kennels: pens down one side, each with its gate. */
    static Canvas kennel(RandomSource r) {
        Canvas c = room(Looks.KENNELS, 19, 4, 11, r, SOUTH, EAST);
        for (int k = 0; k < 6; k++) {
            int x0 = k * 3 + 1;
            for (int z = 0; z < 4; z++) for (int y = 0; y < 4; y++) c.put(x0 + 2, y, z, ModBlocks.CELL_BARS);
            boolean torn = r.nextInt(3) == 0;
            for (int x = x0; x < x0 + 2; x++) for (int y = 0; y < 4; y++) if (!(torn && y < 2)) c.put(x, y, 4, ModBlocks.CELL_BARS);
            c.prop(r.nextInt(3) == 0 ? ModBlocks.GUT_PILE : ModBlocks.BONE_PILE, x0, 0, 1, SOUTH);
            if (r.nextBoolean()) c.prop(ModBlocks.SHACKLES, x0 + 1, 1, 0, SOUTH);
        }
        for (int x = 0; x < 19; x++) c.put(x, -1, 5, ModBlocks.BLOODY_DRAIN);
        for (int x = 2; x < 18; x += 5) c.prop(ModBlocks.WASTE_DRUM, x, 0, 10, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 9, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 80, 9, 4, 6);
        c.lamps(3, 6, 5, EAST);
        return c;
    }

    /** Turbine hall: the machines themselves, three storeys of them. */
    static Canvas generatorHall(RandomSource r) {
        Canvas c = room(Looks.TURBINES, 27, 9, 15, r, SOUTH, EAST, WEST);
        for (int k = 0; k < 3; k++) {
            int mx = 5 + k * 8;
            for (int x = mx - 2; x <= mx + 2; x++) for (int z = 3; z <= 9; z++) for (int y = 0; y < 5; y++) {
                double d = Math.hypot(x - mx, y - 2);
                if (d < 2.6) c.put(x, y, z, z == 3 || z == 9 ? ModBlocks.PLATING.get().defaultBlockState() : d > 1.6 ? b(k == 1 && r.nextInt(5) == 0 ? Blocks.WAXED_WEATHERED_COPPER : Blocks.WAXED_EXPOSED_COPPER) : ModBlocks.RUSTED_PLATING.get().defaultBlockState());
            }
            c.pipe(ModBlocks.STEEL_PIPE, mx, 5, 6, mx, 8, 6);
            c.prop(ModBlocks.CONTROL_CONSOLE, mx, 0, 11, NORTH);
        }
        for (int x = 0; x < 27; x++) c.put(x, -1, 12, ModBlocks.GRATE);
        for (int x = 1; x < 26; x += 6) c.tall(ModBlocks.GAS_CYLINDERS, x, 0, 0, SOUTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 26, 0, 14, WEST); c.prop(ModBlocks.CABLE_SPOOL, 0, 0, 14, EAST);
        c.lamps(8, 6, 5, EAST);
        return c;
    }

    /** Foundry: the pour, still glowing under its grating. */
    static Canvas furnaceHall(RandomSource r) {
        Canvas c = Quarters.room(Looks.FOUNDRY, 23, 8, 17, 3, r, SOUTH, EAST, WEST);
        for (int x = 4; x <= 18; x++) for (int z = 5; z <= 8; z++) { // the channel
            c.put(x, -3, z, b(Blocks.MAGMA_BLOCK)); c.put(x, -2, z, b(Blocks.LAVA)); c.put(x, -1, z, x % 4 == 0 ? b(Blocks.POLISHED_BLACKSTONE) : b(Blocks.IRON_BARS));
        }
        for (int x = 9; x <= 13; x++) for (int z = 0; z <= 3; z++) for (int y = 0; y < 7; y++) { // the furnace
            boolean mouth = x == 11 && z == 3 && y > 0 && y < 3;
            c.put(x, y, z, mouth ? b(Blocks.ORANGE_STAINED_GLASS) : y == 3 ? b(Blocks.BRICKS) : b(r.nextInt(6) == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS));
        }
        c.put(11, 1, 2, b(Blocks.SHROOMLIGHT));
        for (int x : new int[] {3, 19}) for (int y = 0; y < 3; y++) c.put(x, y, 12, b(y == 2 ? Blocks.CAULDRON : Blocks.ANVIL)); // ladles on their stands
        for (int x = 1; x < 22; x += 4) c.prop(x % 8 == 1 ? ModBlocks.SUPPLY_CRATE : ModBlocks.WASTE_DRUM, x, 0, 16, NORTH);
        for (int from : new int[] {5, 14}) for (int x = from - 1; x <= from + 4; x++) for (int z = 10; z <= 13; z++) { // what was hot went in here to harden
            boolean rim = x == from - 1 || x == from + 4 || z == 13 || z == 10;
            c.put(x, -2, z, b(Blocks.POLISHED_BLACKSTONE)); c.put(x, -1, z, rim ? b(Blocks.POLISHED_BLACKSTONE) : b(Blocks.WATER));
        }
        c.marks.add(new Canvas.Mark("cast", new BlockPos(11, 0, 11))); // where its boss kneels, and it needs the middle to itself
        for (int k = 0; k < 5; k++) { int x = 3 + r.nextInt(17), z = 13 + r.nextInt(2); if (Math.abs(x - 11) > 2 && c.clear(x, z)) c.put(x, 0, z, b(r.nextBoolean() ? Blocks.RAW_IRON_BLOCK : Blocks.IRON_BLOCK)); } // what was cast, and what was not
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 7, 6, 22, 7, 6);
        c.lamps(7, 7, 6, EAST);
        return c;
    }

    /** Coolant plant: tanks of it, and frost where they leak. */
    static Canvas tankFarm(RandomSource r) {
        Canvas c = room(Looks.COOLANT, 23, 8, 15, r, SOUTH, NORTH, WEST);
        for (int k = 0; k < 6; k++) {
            int mx = 4 + k % 3 * 7, mz = 3 + k / 3 * 8;
            boolean leak = r.nextInt(3) == 0;
            for (int x = mx - 2; x <= mx + 2; x++) for (int z = mz - 2; z <= mz + 2; z++) for (int y = 0; y < 6; y++) {
                double d = Math.hypot(x - mx, z - mz);
                if (d < 2.4) c.put(x, y, z, y == 0 || y == 5 ? ModBlocks.PLATING.get().defaultBlockState() : d > 1.4 ? b(leak && r.nextInt(6) == 0 ? Blocks.PACKED_ICE : Blocks.LIGHT_BLUE_STAINED_GLASS) : b(Blocks.BLUE_ICE));
            }
            c.pipe(ModBlocks.STEEL_PIPE, mx, 6, mz, mx, 7, mz);
            if (leak) rime(c, mx - 4, mz - 4, mx + 4, mz + 4, .6);
        }
        c.pipe(ModBlocks.STEEL_PIPE, 0, 7, 7, 22, 7, 7);
        for (int x = 0; x < 23; x++) c.put(x, -1, 7, ModBlocks.GRATE);
        c.prop(ModBlocks.CONTROL_CONSOLE, 11, 0, 14, NORTH); c.prop(ModBlocks.SUPPLY_CRATE, 22, 0, 7, WEST);
        c.lamps(7, 7, 7, EAST);
        return c;
    }

    /** Excavation: what they dug before they stopped, propped with timber. */
    static Canvas dig(RandomSource r) {
        Canvas c = Core.cave(33, 9, 3, 0, r, NORTH, SOUTH, EAST);
        for (int i = 0; i < 9; i++) {
            int x = 5 + r.nextInt(23), z = 5 + r.nextInt(23), y = Core.ground(c, x, z);
            if (Math.abs(x - 16) < 3 || Math.abs(z - 16) < 3 || y > 1) continue;
            if (i % 3 == 0) { for (int up = y; up < c.h && c.free(x, up, z); up++) c.put(x, up, z, b(Blocks.STRIPPED_SPRUCE_LOG)); }
            else c.put(x, y, z, i % 3 == 1 ? Canvas.facing(ModBlocks.SUPPLY_CRATE, NORTH) : Canvas.facing(ModBlocks.CABLE_SPOOL, NORTH));
        }
        for (int i = 0; i < 5; i++) { int x = 6 + r.nextInt(21), z = 6 + r.nextInt(21), y = Core.ground(c, x, z); if (y < 2 && c.free(x, y + 2, z)) c.put(x, y + 2, z, b(Blocks.LIGHT).setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 7)); }
        c.grow(ModBlocks.FLESH_GROWTH, 60, 16, 16, 9);
        return c;
    }

    /** Nursery: the ward that was given over to her. The middle is left bare. */
    static Canvas broodWard(RandomSource r) {
        Canvas c = room(Looks.NURSERY, 17, 7, 17, r, SOUTH, NORTH);
        for (int i = 0; i < 17; i += 2) {
            if (Math.abs(i - 8) > 2) { c.put(i, 0, 0, b(Blocks.WHITE_WOOL)); c.put(i, 0, 16, b(Blocks.WHITE_WOOL)); c.put(i, 1, 0, b(Blocks.IRON_BARS)); c.put(i, 1, 16, b(Blocks.IRON_BARS)); } // cots
            c.put(0, 0, i, b(Blocks.WHITE_WOOL)); c.put(16, 0, i, b(Blocks.WHITE_WOOL)); c.put(0, 1, i, b(Blocks.IRON_BARS)); c.put(16, 1, i, b(Blocks.IRON_BARS));
        }
        c.growIn(ModBlocks.FLESH_GROWTH, 260, 0, 0, 0, 16, 6, 16);
        for (int x = 2; x < 15; x += 6) for (int z = 2; z < 15; z += 6) c.put(x, 6, z, b(Blocks.LIGHT).setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 6));
        c.marks.add(new Canvas.Mark("nest", new BlockPos(8, 0, 8)));
        return c;
    }
}
