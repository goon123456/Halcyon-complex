package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Wet;
import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * The flooded floor. Every room and hallway of it stands under water to the ceiling; people come down in a dry room above a pool
 * ("dive_station"), take a suit from a locker there, and leave through another pool ("surface_lock"). A few rooms have air under a
 * raised piece of ceiling, with somewhere to fill a tank. The floors call {@link #dress} for every piece of the floor named {@link #FLOOR}, which lets the water in.
 */
public final class Deep {
    public static final Canvas.Look HALL = new Canvas.Look(ModBlocks.GRIMY_TILES, ModBlocks.RUSTED_PLATING, ModBlocks.HAZARD_CONCRETE, ModBlocks.GRIMY_TILES, ModBlocks.BROKEN_TILES, ModBlocks.STAINED_CONCRETE, .4f),
            ROOM = new Canvas.Look(ModBlocks.GRIMY_TILES, ModBlocks.BROKEN_TILES, null, ModBlocks.GRIMY_TILES, ModBlocks.BROKEN_TILES, ModBlocks.STAINED_CONCRETE, .4f),
            DECK = new Canvas.Look(ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.HAZARD_CONCRETE, ModBlocks.GRIMY_TILES, ModBlocks.BROKEN_TILES, ModBlocks.PLATING, .3f);
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    /** In the two rooms with a pool: how high the water stands, and so where the dry deck's floor is. */
    private static final int DECK_AT = 5;

    private Deep() {}

    /** Fills a finished room or hallway with water, doorways included. Furniture stays, with the water in it. */
    public static Canvas flood(Canvas c) {
        return flood(c, c.h);
    }

    /** The same, as far up as below top. */
    static Canvas flood(Canvas c, int top) {
        for (int y = -c.deep; y < top; y++) for (int z = -1; z <= c.d; z++) for (int x = -1; x <= c.w; x++) {
            BlockState state = c.at(x, y, z);
            if (state == null) continue;
            if (state.isAir()) c.put(x, y, z, WATER);
            else if (state.hasProperty(Wet.IN)) c.put(x, y, z, state.setValue(Wet.IN, true));
        }
        return c;
    }

    /** Says how high the water stands in a room, for dress() to fill it once everything is in. */
    private static Canvas line(Canvas c, int top) {
        c.marks.add(new Canvas.Mark("waterline", new BlockPos(0, top, 0)));
        return c;
    }

    private static final java.util.Set<String> DRY = java.util.Set.of("arrival", "elevator");

    /** Tells the floors what is ours: the rooms by their names, who lives in the water, and the water itself. */
    public static void join() {
        Guests.ROOMS.put("dive_station", Deep::diveStation);
        Guests.ROOMS.put("surface_lock", Deep::surfaceLock);
        Guests.ROOMS.put("flooded_dorms", Deep::dorms);
        Guests.ROOMS.put("flooded_lab", Deep::lab);
        Guests.ROOMS.put("flooded_store", Deep::store);
        Guests.ROOMS.put("air_bell", Deep::airBell);
        Guests.ROOMS.put("cistern", Deep::cistern);
        Guests.ROOMS.put("sump", Deep::sump);
        Guests.ROOMS.put("elevator@" + FLOOR, Deep::abyss);
        Guests.DRESS.put(FLOOR, Deep::dress);
        Guests.RESIDENTS.put(FLOOR, java.util.List.<java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob>>>of(
                com.halcyon.registry.ModEntities.CLINGER, com.halcyon.registry.ModEntities.CLINGER, com.halcyon.registry.ModEntities.CLINGER, com.halcyon.registry.ModEntities.FATHOM));
    }

    /** The floor this is for, by the name the floors give it. */
    public static final String FLOOR = "Waterworks";

    /**
     * Every room and hallway of the flooded floor comes through here when all else is in it. The rooms with the elevators stay dry behind a
     * skin over each of their doorways, and the one people arrive in has the lockers; everything else fills with water, to its own line.
     */
    public static void dress(String name, Canvas c) {
        for (Canvas.Mark mark : c.marks) if (mark.kind().equals("abyss")) { // the long hallway to the elevator: water up to the skin before the car
            for (int y = -c.deep; y < c.h; y++) for (int z = mark.at().getZ(); z <= c.d; z++) for (int x = -1; x <= c.w; x++) {
                BlockState state = c.at(x, y, z);
                if (state == null) continue;
                if (state.isAir()) c.put(x, y, z, WATER);
                else if (state.hasProperty(Wet.IN)) c.put(x, y, z, state.setValue(Wet.IN, true));
            }
            return;
        }
        if (!DRY.contains(name)) {
            int top = c.h;
            for (Canvas.Mark mark : c.marks) if (mark.kind().equals("waterline")) top = mark.at().getY();
            flood(c, top);
            return;
        }
        for (Canvas.Way way : c.ways) {
            int[] out = c.on(way.side(), way.along(), -1);
            if (c.at(out[0], 1, out[1]) instanceof BlockState s && s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue; // walled up
            for (int i = -1; i <= 1; i++) for (int y = 0; y < 3; y++) {
                int[] q = c.on(way.side(), way.along() + i, -1); // the doorway itself is on the water's side
                if (c.at(q[0], y, q[1]) instanceof BlockState s) {
                    if (s.isAir()) c.put(q[0], y, q[1], WATER);
                    else if (s.hasProperty(Wet.IN)) c.put(q[0], y, q[1], s.setValue(Wet.IN, true));
                }
                int[] p = c.on(way.side(), way.along() + i, 0);
                if (c.free(p[0], y, p[1])) c.put(p[0], y, p[1], ModBlocks.CAUL.get().defaultBlockState().setValue(com.halcyon.deco.Caul.FACING, way.side()));
            }
        }
        if (!name.equals("arrival")) return;
        for (int x : new int[] {0, c.w - 1}) {
            Direction in = x == 0 ? EAST : WEST;
            for (int z = 3; z <= 6; z++) if (c.free(x, 0, z) && c.free(x, 1, z)) c.tall(ModBlocks.DIVE_LOCKER, x, 0, z, in);
            if (c.free(x, 0, c.d - 6) && c.free(x, 1, c.d - 6)) c.tall(ModBlocks.DIVE_RACK, x, 0, c.d - 6, in);
            if (c.free(x, 1, c.d - 5)) c.prop(ModBlocks.AIR_STATION, x, 1, c.d - 5, in);
        }
    }

    private static final int LONG = 65, WIDE = 31, MID = WIDE / 2, GAP_FROM = 27, GAP_TO = 51;

    /**
     * The way down. The elevator stands at the far end of one long hallway, and the middle of that hallway is gone: floor, walls and ceiling
     * are broken away over a hole far wider and deeper than a lamp reaches, so for some twenty blocks there is nothing but black water on
     * every side. The car and the few steps before it are dry, behind a skin.
     */
    static Canvas abyss(RandomSource r) {
        Canvas c = new Canvas(WIDE, 13, LONG, 14, r);
        c.ways.add(new Canvas.Way(SOUTH, MID));
        c.shell(HALL);
        BlockState rock = ModBlocks.ABYSS_ROCK.get().defaultBlockState(), rough = rock; // nothing a lamp could pick out
        // all of it solid, and black round the hole
        for (int z = 0; z < LONG; z++) for (int x = -1; x <= WIDE; x++) for (int y = -14; y <= 13; y++) {
            boolean black = z >= GAP_FROM - 4 && z <= GAP_TO + 4;
            if (x < 0 || x >= WIDE || y < 0 || y >= 13 || black) c.put(x, y, z, black ? r.nextInt(7) == 0 ? rough : rock : ModBlocks.STAINED_CONCRETE.get().defaultBlockState());
            else c.put(x, y, z, ModBlocks.STAINED_CONCRETE);
        }
        // the hallway: seven wide, five high
        for (int z = 9; z < LONG; z++) for (int x = MID - 4; x <= MID + 4; x++) for (int y = -1; y <= 5; y++) {
            boolean side = Math.abs(x - MID) == 4;
            if (side) c.wall(HALL, x, y, z);
            else if (y == -1) c.floor(HALL, x, z);
            else if (y == 5) c.put(x, y, z, ModBlocks.STAINED_CONCRETE);
            else c.put(x, y, z, Canvas.AIR);
        }
        // the hole, with what is left of the hallway sticking into it at both ends
        for (int z = GAP_FROM; z <= GAP_TO; z++) for (int x = 0; x < WIDE; x++) for (int y = -13; y < 13; y++) {
            int in = Math.min(z - GAP_FROM, GAP_TO - z); // how far from the nearer end
            boolean tube = Math.abs(x - MID) <= 4 && y >= -1 && y <= 5 && (Math.abs(x - MID) == 4 || y == -1 || y == 5);
            int stub = tube ? (int) (Math.abs(Math.sin(x * 1.7 + y * 2.3 + (z < 39 ? 0 : 5))) * 4.5) + (y == -1 ? 1 : 0) : 0; // each row of tiles breaks off somewhere else
            if (tube && in < stub) continue;
            double edge = Math.min(Math.min(x, WIDE - 1 - x), Math.min(y + 13, 12 - y)) + Math.min(in, 3); // the hole's own walls are not flat either
            c.put(x, y, z, edge < 1 + r.nextInt(2) && !(Math.abs(x - MID) < 4 && y >= 0 && y < 5) ? r.nextInt(4) == 0 ? rough : rock : Canvas.AIR);
        }
        for (int i = 0; i < 26; i++) { // bars and pipe ends where it broke
            boolean near = r.nextBoolean();
            int x = MID - 4 + r.nextInt(9), y = r.nextBoolean() ? -1 : 5, z = near ? GAP_FROM + r.nextInt(4) : GAP_TO - r.nextInt(4);
            if (c.at(x, y, z) != null && c.at(x, y, z).isAir() && c.at(x, y, z + (near ? -1 : 1)) != null && !c.at(x, y, z + (near ? -1 : 1)).isAir()) c.put(x, y, z, Blocks.IRON_BARS.defaultBlockState());
        }
        c.pipe(ModBlocks.RUSTED_PIPE, MID - 3, 4, GAP_TO + 1, MID - 3, 4, LONG - 1);
        c.pipe(ModBlocks.BURST_PIPE, MID + 3, 4, 16, MID + 3, 4, GAP_FROM - 1);
        for (int z = GAP_TO + 8; z < LONG - 2; z += 7) c.lamp(MID, 4, z, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 14, MID, LONG - 8, 2.5);
        c.grow(ModBlocks.FLESH_GROWTH, 10, MID, GAP_FROM - 5, 2.5);
        // the shaft, as the floors build theirs but with its doors to the south, and a dry lobby before it behind a wall with a skin in its doorway
        int cz = 5;
        for (int x = MID - 3; x <= MID + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) for (int y = -2; y < 7; y++) {
            boolean shell = Math.abs(x - MID) == 3 || Math.abs(z - cz) == 3 || y >= 4;
            c.put(x, y, z, shell ? y == 1 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState() : y == -2 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : y == -1 ? ModBlocks.GRATE.get().defaultBlockState() : Canvas.AIR);
        }
        c.fill(MID - 1, 0, cz + 3, MID + 1, 2, cz + 3, Canvas.AIR);
        c.door(ModBlocks.BLAST_DOOR, MID, 0, cz + 3, SOUTH);
        c.on(ModBlocks.LIFT_PANEL, MID - 3, 1, cz + 4, net.minecraft.world.level.block.state.properties.AttachFace.WALL, SOUTH);
        c.on(ModBlocks.ALARM_LIGHT, MID, 4, cz + 4, net.minecraft.world.level.block.state.properties.AttachFace.WALL, SOUTH);
        c.lamp(MID, 4, 11, EAST);
        for (int x = MID - 3; x <= MID + 3; x++) for (int y = 0; y <= 4; y++) { // the wall that keeps the lobby dry
            boolean way = Math.abs(x - MID) <= 1 && y < 3;
            c.put(x, y, 14, way ? Canvas.AIR : y == 1 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState());
            if (way) c.put(x, y, 13, ModBlocks.CAUL.get().defaultBlockState().setValue(com.halcyon.deco.Caul.FACING, SOUTH));
        }
        c.marks.add(new Canvas.Mark("elevator", new BlockPos(MID, 0, cz + 4)));
        c.marks.add(new Canvas.Mark("abyss", new BlockPos(0, 0, 14)));
        return c;
    }

    /** What grows down here, and gives a little light. */
    private static void weed(Canvas c, int pickles, int grass) {
        for (int i = 0; i < pickles + grass; i++) {
            int x = c.random.nextInt(c.w), z = c.random.nextInt(c.d);
            if (!c.clear(x, z) || c.at(x, -1, z) == null || !c.at(x, -1, z).isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
            c.put(x, 0, z, i < pickles ? Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + c.random.nextInt(3)).setValue(SeaPickleBlock.WATERLOGGED, true) : Blocks.SEAGRASS.defaultBlockState());
        }
    }

    /** A piece of the ceiling raised by two, with air under it that the water cannot get at, and a filling point on its wall. */
    private static void pocket(Canvas c, int x0, int z0, int x1, int z1, int ceiling) {
        c.fill(-1, ceiling, -1, c.w, c.h - 1, c.d, ModBlocks.STAINED_CONCRETE);
        c.fill(x0, ceiling, z0, x1, c.h - 1, z1, Canvas.AIR);
        c.fill(x0, ceiling, z0, x1, ceiling, z1, WATER);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1) c.put(x, ceiling, z, ModBlocks.HAZARD_CONCRETE); // a ledge to stand on, head in the air
        c.prop(ModBlocks.AIR_STATION, (x0 + x1) / 2, ceiling + 2, z0, SOUTH);
        c.on(ModBlocks.FLUORESCENT_LIGHT, (x0 + x1) / 2, c.h - 1, (z0 + z1) / 2, AttachFace.CEILING, EAST);
        c.put(x1, ceiling + 1, (z0 + z1) / 2, ModBlocks.BLOODY_HANDPRINTS.get().defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(EAST), true));
    }

    /** A dry deck over a flooded room, with a pool in it. */
    private static Canvas pool(Canvas c, int px0, int pz0, int px1, int pz1) {
        int mid = c.w / 2;
        c.fill(0, DECK_AT, 0, c.w - 1, DECK_AT, c.d - 1, ModBlocks.PLATING);
        for (int y = DECK_AT + 1; y < c.h; y++) {
            for (int z = -1; z <= c.d; z++) for (int x : new int[] {-1, c.w}) c.wall(DECK, x, y, z, y - DECK_AT);
            for (int x = -1; x <= c.w; x++) for (int z : new int[] {-1, c.d}) c.wall(DECK, x, y, z, y - DECK_AT);
        }
        for (int x = px0 - 1; x <= px1 + 1; x++) for (int z = pz0 - 1; z <= pz1 + 1; z++) c.put(x, DECK_AT, z, x < px0 || x > px1 || z < pz0 || z > pz1 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : Canvas.AIR);
        line(c, DECK_AT + 1);
        for (int x = px0; x <= px1; x += px1 - px0) for (int y = DECK_AT - 3; y <= DECK_AT; y++) c.put(x, y, pz0, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, SOUTH).setValue(net.minecraft.world.level.block.LadderBlock.WATERLOGGED, true));
        for (int x = px0; x <= px1; x += px1 - px0) for (int y = DECK_AT - 3; y <= DECK_AT; y++) c.put(x, y, pz0 - 1, ModBlocks.PLATING);
        for (int x = 2; x < c.w - 1; x += 4) for (int z = 10; z < c.d - 1; z += 4) if (c.free(x, c.h - 1, z)) c.on(ModBlocks.FLUORESCENT_LIGHT, x, c.h - 1, z, AttachFace.CEILING, EAST);
        return c;
    }

    /** Where people arrive. The lockers along the wall hold a suit, a tank and a knife for each of them. */
    static Canvas diveStation(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 21, 10, 23, r, SOUTH, EAST, WEST);
        weed(c, 10, 14);
        for (int x : new int[] {4, 16}) for (int z : new int[] {11, 19}) c.fill(x, 0, z, x, DECK_AT - 1, z, ModBlocks.RUSTED_PLATING);
        c.flat(ModBlocks.BODY_BAG, 6, 0, 14, NORTH);
        pool(c, 8, 13, 12, 17);
        int y = DECK_AT + 1;
        for (int z = 10; z <= 15; z++) c.tall(ModBlocks.DIVE_LOCKER, 0, y, z, EAST);
        c.prop(ModBlocks.AIR_STATION, 0, y + 1, 17, EAST);
        c.sign(2, 0, y + 1, 19, EAST);
        for (int z = 10; z <= 13; z++) c.tall(ModBlocks.DIVE_LOCKER, 20, y, z, WEST);
        c.tall(ModBlocks.DIVE_RACK, 20, y, 14, WEST);
        c.tall(ModBlocks.GAS_CYLINDERS, 20, y, 15, WEST);
        c.prop(ModBlocks.STEEL_TABLE, 20, y, 17, WEST);
        c.prop(ModBlocks.LAB_MONITOR, 20, y + 1, 17, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 20, y, 19, WEST);
        c.prop(ModBlocks.WARNING_CONE, 7, y, 12, NORTH);
        c.prop(ModBlocks.WARNING_CONE, 13, y, 18, NORTH);
        c.prop(ModBlocks.CABLE_SPOOL, 15, y, 21, NORTH);
        c.pipe(ModBlocks.STEEL_PIPE, 0, c.h - 1, 22, 20, c.h - 1, 22);
        c.put(13, y, 13, ModBlocks.BLOODY_HANDPRINTS.get().defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(Direction.DOWN), true));
        c.put(14, y, 12, ModBlocks.BLOOD_SPLATTER.get().defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(Direction.DOWN), true));
        return c;
    }

    /** The way on: up through a pool to a dry deck, where the next elevator is. */
    static Canvas surfaceLock(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 17, 10, 19, r, SOUTH, EAST, WEST);
        weed(c, 8, 8);
        pool(c, 6, 12, 10, 15);
        int y = DECK_AT + 1;
        c.prop(ModBlocks.AIR_STATION, 0, y + 1, 12, EAST);
        c.tall(ModBlocks.DIVE_LOCKER, 0, y, 14, EAST);
        c.tall(ModBlocks.DIVE_RACK, 0, y, 15, EAST);
        c.tall(ModBlocks.LOCKER, 16, y, 11, WEST);
        c.tall(ModBlocks.LOCKER, 16, y, 12, WEST);
        c.flat(ModBlocks.BODY_BAG, 14, y, 16, WEST);
        c.prop(ModBlocks.TRASH_BAGS, 16, y, 17, WEST);
        c.sign(2, 16, y + 1, 14, WEST);
        return c;
    }

    /** Bunks, and what was in them. */
    static Canvas dorms(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 15, 5, 11, r, SOUTH, WEST);
        for (int x = 1; x <= 13; x += 3) {
            c.flat(ModBlocks.PRISON_BUNK, x, 0, 0, SOUTH);
            if (x % 2 == 1) c.tall(ModBlocks.LOCKER, x + 1, 0, 0, SOUTH);
        }
        c.flat(ModBlocks.BODY_BAG, 4, 0, 6, EAST);
        c.tall(ModBlocks.HANGING_BODY_BAG, 10, 3, 6, NORTH);
        c.prop(ModBlocks.STEEL_TABLE, 14, 0, 8, WEST);
        c.prop(ModBlocks.FILING_CABINET, 14, 0, 9, WEST);
        c.lamps(4, 5, 4, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 24, 10, 5, 2);
        weed(c, 5, 10);
        return line(c, c.h);
    }

    /** Specimen tanks, most of them open. */
    static Canvas lab(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 15, 6, 13, r, NORTH, EAST);
        for (int x = 2; x <= 12; x += 5) c.tall(ModBlocks.SPECIMEN_TANK, x, 0, 11, NORTH);
        for (int z = 3; z <= 7; z += 2) {
            c.prop(ModBlocks.STEEL_TABLE, 4, 0, z, EAST);
            c.prop(z == 5 ? ModBlocks.SURGICAL_TRAY : ModBlocks.LAB_GLASSWARE, 4, 1, z, EAST);
        }
        c.flat(ModBlocks.GURNEY, 9, 0, 6, NORTH);
        c.tall(ModBlocks.IV_STAND, 10, 0, 6, NORTH);
        c.prop(ModBlocks.SPECIMEN_CRATE, 0, 0, 11, EAST);
        c.prop(ModBlocks.FILING_CABINET, 0, 0, 2, EAST);
        c.lamps(5, 5, 4, EAST);
        c.grow(ModBlocks.LACQUER_GROWTH, 30, 10, 9, 2);
        weed(c, 8, 6);
        return line(c, c.h);
    }

    /** Shelves and crates. Whatever is in them is still good. */
    static Canvas store(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 15, 6, 11, r, SOUTH, EAST);
        for (int x = 2; x <= 11; x += 3) for (int z = 1; z <= 6; z++) if (z != 4) c.tall(ModBlocks.METAL_SHELF, x, 0, z, EAST);
        for (int z = 1; z <= 9; z += 2) c.prop(z % 4 == 1 ? ModBlocks.SUPPLY_CRATE : ModBlocks.LOADED_PALLET, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 13, 0, 0, SOUTH);
        c.prop(ModBlocks.SPECIMEN_CRATE, 14, 0, 0, SOUTH);
        c.prop(ModBlocks.PALLET_STACK, 14, 0, 2, WEST);
        c.lamps(5, 5, 4, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 14, 7, 8, 2);
        weed(c, 5, 6);
        return line(c, c.h);
    }

    /** A small room where the ceiling still holds a bubble of the old air. */
    static Canvas airBell(RandomSource r) {
        Canvas c = Quarters.room(ROOM, 11, 8, 11, r, SOUTH, NORTH);
        c.prop(ModBlocks.CARDBOARD_BOXES, 0, 0, 3, EAST);
        c.prop(ModBlocks.WASTE_DRUM, 10, 0, 7, WEST);
        c.flat(ModBlocks.BODY_BAG, 8, 0, 3, WEST);
        weed(c, 6, 8);
        line(c, 5);
        pocket(c, 3, 3, 7, 7, 5);
        return c;
    }

    /** A high hall of pillars and pipes, big enough for what lives in it. There is air at the top of one corner. */
    static Canvas cistern(RandomSource r) {
        Canvas c = Quarters.room(HALL, 25, 11, 21, r, NORTH, SOUTH, EAST, WEST);
        for (int x = 4; x <= 20; x += 8) for (int z = 4; z <= 16; z += 6) {
            c.fill(x, 0, z, x, 8, z, ModBlocks.STAINED_CONCRETE);
            c.put(x, 3, z, Blocks.SEA_LANTERN.defaultBlockState());
            if (r.nextBoolean()) c.put(x, 7, z, ModBlocks.FLESH_BLOCK);
        }
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 6, 10, 24, 6, 10);
        c.pipe(ModBlocks.STEEL_PIPE, 12, 0, 0, 12, 8, 0);
        c.pipe(ModBlocks.BURST_PIPE, 8, 4, 20, 16, 4, 20);
        for (int i = 0; i < 5; i++) c.tall(ModBlocks.HANGING_BODY_BAG, 6 + i * 3, 7, 7 + (i * 5) % 9, NORTH);
        for (int i = 0; i < 40; i++) { // kelp, as tall as it likes
            int x = r.nextInt(25), z = r.nextInt(21), top = 2 + r.nextInt(5);
            if (!c.clear(x, z)) continue;
            for (int y = 0; y < top; y++) if (c.free(x, y, z)) c.put(x, y, z, (y == top - 1 ? Blocks.KELP : Blocks.KELP_PLANT).defaultBlockState());
        }
        c.grow(ModBlocks.FLESH_GROWTH, 60, 12, 10, 5);
        weed(c, 16, 0);
        line(c, 8);
        pocket(c, 18, 14, 23, 19, 8);
        return c;
    }

    /** Pumps that lost. The floor is a grate over a sump, and things look up through it. */
    static Canvas sump(RandomSource r) {
        Canvas c = Quarters.room(HALL, 17, 6, 13, 4, r, NORTH, WEST, EAST);
        c.fill(1, -4, 1, 15, -1, 11, ModBlocks.GRIMY_TILES);
        c.fill(2, -3, 2, 14, -1, 10, Canvas.AIR);
        for (int x = 2; x <= 14; x++) for (int z = 2; z <= 10; z++) if ((x + z) % 5 != 0) c.put(x, -1, z, ModBlocks.GRATE);
        for (int x : new int[] {4, 8, 12}) {
            c.fill(x, 0, 9, x, 1, 10, ModBlocks.RUSTED_PLATING);
            c.pipe(ModBlocks.STEEL_PIPE, x, 2, 10, x, 5, 10);
            c.put(x, -3, 6, Blocks.SEA_LANTERN.defaultBlockState());
        }
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 5, 10, 16, 5, 10);
        c.prop(ModBlocks.CONTROL_CONSOLE, 15, 0, 1, WEST);
        c.prop(ModBlocks.FUSE_BOX, 16, 1, 6, WEST);
        c.lamps(5, 5, 4, EAST);
        c.grow(ModBlocks.LACQUER_GROWTH, 30, 8, 6, 3);
        return line(c, c.h);
    }
}
