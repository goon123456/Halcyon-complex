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

/** The bottom. Hardly anything here was built. */
final class Core {
    private Core() {}

    private static BlockState meat(RandomSource r, double much) {
        return r.nextDouble() < much ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : r.nextInt(3) == 0 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
    }

    /** A hollow with a wavering floor, roof and edge. Only the skin of the rock round it is kept. */
    private static Canvas cave(int size, int high, int deep, double much, RandomSource r, Direction... ends) {
        Canvas c = new Canvas(size, high, size, deep, r);
        double a = r.nextDouble() * 6, b = r.nextDouble() * 6, m = (size - 1) / 2.0;
        boolean[][][] open = new boolean[size][high + deep][size];
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            double angle = Math.atan2(z - m, x - m), far = Math.hypot(x - m, z - m) / (m - 2) * (1 + .07 * Math.sin(angle * 5 + a) + .05 * Math.sin(angle * 9 + b));
            if (far >= 1) continue;
            double bumps = Math.sin(x * .21 + a) + Math.sin(z * .19 + b) + Math.sin((x + z) * .13 + a + b), dome = Math.sqrt(1 - far * far);
            int roof = (int) (3 + (high - 5) * dome + bumps), floor = far < .22 ? 0 : (int) Math.round(Math.min(2, bumps * .8 + (far > .85 ? 2 : 0)));
            for (int y = Math.max(floor, 1 - deep); y < Math.min(roof, high - 1); y++) open[x][y + deep][z] = true;
        }
        for (Direction end : ends) { // the ways in run level to the middle
            c.ways.add(new Canvas.Way(end, size / 2));
            for (int off = 0; off < size / 2 - 5; off++) for (int i = -2; i <= 2; i++) {
                int[] p = c.on(end, size / 2 + i, off);
                for (int y = 0; y < (Math.abs(i) == 2 ? 3 : 4); y++) open[p[0]][y + deep][p[1]] = true;
            }
        }
        for (int x = -1; x <= size; x++) for (int z = -1; z <= size; z++) for (int y = -deep; y <= high; y++) {
            if (at(open, x, y + deep, z)) { c.put(x, y, z, Canvas.AIR); continue; }
            boolean skin = false;
            for (int i = -1; i <= 1 && !skin; i++) for (int j = -1; j <= 1 && !skin; j++) for (int k = -1; k <= 1 && !skin; k++) skin = at(open, x + i, y + j + deep, z + k);
            if (skin) c.put(x, y, z, meat(r, much * (1 + .8 * Math.sin(x * .3 + y * .4 + a) * Math.sin(z * .27 + b))));
        }
        for (Canvas.Way way : c.ways) for (int i = -1; i <= 1; i++) for (int y = -1; y < 3; y++) { int[] p = c.on(way.side(), way.along() + i, -1); c.put(p[0], y, p[1], y < 0 ? ModBlocks.PLATING.get().defaultBlockState() : Canvas.AIR); }
        return c;
    }

    private static boolean at(boolean[][][] open, int x, int y, int z) {
        return x >= 0 && z >= 0 && y >= 0 && x < open.length && y < open[0].length && z < open.length && open[x][y][z];
    }

    /** The first air above the ground. */
    private static int ground(Canvas c, int x, int z) {
        for (int y = 1 - c.deep; y < c.h; y++) if (c.free(x, y, z)) return y;
        return c.h;
    }

    private static void glow(Canvas c, int count, int level) {
        for (int i = 0; i < count; i++) {
            int x = c.random.nextInt(c.w), z = c.random.nextInt(c.d), y = ground(c, x, z) + 2 + c.random.nextInt(i % 3 == 0 ? c.h : 4);
            if (c.free(x, y, z)) c.put(x, y, z, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level));
        }
    }

    static Canvas cavern(RandomSource r) {
        Canvas c = cave(85, 28, 8, .42, r, NORTH, SOUTH, EAST, WEST);
        c.roof = 13;
        int m = 42;
        for (int x = m - 8; x <= m + 8; x++) for (int z = m - 8; z <= m + 8; z++) { // the core tank, from floor to roof, grown over
            double d = Math.hypot(x - m, z - m);
            if (d < 8.4) c.put(x, -1, z, d > 7.4 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.GRATE);
            if (d < 5.5) for (int y = 0; y < c.h; y++) {
                boolean rim = d > 4.5, band = y == 0 || y == 1 || y % 8 == 0;
                c.put(x, y, z, band && rim ? (r.nextInt(3) == 0 ? ModBlocks.FLESH_BLOCK : ModBlocks.PLATING).get().defaultBlockState() : rim ? r.nextInt(9) == 0 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Blocks.RED_STAINED_GLASS.defaultBlockState()
                        : d < 1.5 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : d > 3 && r.nextInt(14) == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.WATER.defaultBlockState());
            }
        }
        for (int i = 0; i < 9; i++) { // sinews from floor to roof
            double angle = i * Math.PI * 2 / 9 + r.nextDouble() * .4, far = 15 + r.nextInt(15);
            int x0 = m + (int) (Math.cos(angle) * far), z0 = m + (int) (Math.sin(angle) * far);
            if (Math.abs(x0 - m) < 5 || Math.abs(z0 - m) < 5) continue;
            for (int y = -7; y < c.h; y++) {
                double thick = 1.1 + Math.pow(Math.abs(y - 11) / 12.0, 2) * 2.2;
                int sx = (int) Math.round(Math.sin(y * .2 + i) * 1.5);
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.hypot(x, z) < thick && c.free(x0 + x + sx, y, z0 + z)) c.put(x0 + x + sx, y, z0 + z, meat(r, .85));
            }
        }
        for (int i = 0; i < 26; i++) { // what they brought down here before it grew
            int x = 6 + r.nextInt(73), z = 6 + r.nextInt(73), y = ground(c, x, z);
            if (Math.hypot(x - m, z - m) < 10 || Math.abs(x - m) < 4 || Math.abs(z - m) < 4 || y > 2) continue; // not on top of a pillar that is there already
            Direction f = Direction.from2DDataValue(r.nextInt(4));
            switch (r.nextInt(6)) {
                case 0 -> { for (int k = 0; k < 2; k++) if (c.free(x, y + k, z)) c.put(x, y + k, z, Canvas.facing(ModBlocks.SPECIMEN_TANK, f).setValue(Pair.CELL, k).setValue(SpecimenTank.CONTENT, 2)); }
                case 1 -> c.prop(ModBlocks.SPECIMEN_CRATE, x, y, z, f);
                case 2 -> c.prop(ModBlocks.GUT_PILE, x, y, z, f);
                case 3 -> c.prop(ModBlocks.BONE_PILE, x, y, z, f);
                case 4 -> { c.fill(x, y, z, x, y + 3, z, ModBlocks.HAZARD_CONCRETE); c.on(ModBlocks.ALARM_LIGHT, x, y + 4, z, AttachFace.FLOOR, NORTH); }
                default -> { c.fill(x, y, z, x, y + 3, z, ModBlocks.STAINED_CONCRETE); c.on(ModBlocks.FLUORESCENT_LIGHT, x + 1, y + 3, z, AttachFace.WALL, EAST); }
            }
        }
        for (int off = 4; off < 32; off += 6) for (Canvas.Way way : c.ways) { int[] p = c.on(way.side(), way.along() + (off % 12 == 4 ? 3 : -3), off); int y = ground(c, p[0], p[1]); if (y < 6) { c.fill(p[0], y, p[1], p[0], y + 2, p[1], ModBlocks.STAINED_CONCRETE); c.on(off % 12 == 4 ? ModBlocks.FLUORESCENT_LIGHT : ModBlocks.FLICKERING_LIGHT, p[0], y + 3, p[1], AttachFace.FLOOR, NORTH); } }
        glow(c, 1500, 13);
        c.grow(ModBlocks.FLESH_GROWTH, 500, m, m, 18);
        c.grow(ModBlocks.LACQUER_GROWTH, 300, m + 16, m - 14, 7);
        c.grow(ModBlocks.BLOOD_SPLATTER, 200, m, m, 14);
        return c;
    }

    /** A flooded side cave with an island. */
    static Canvas pool(RandomSource r) {
        Canvas c = cave(31, 13, 8, .3, r, SOUTH);
        c.roof = 6;
        for (int x = 0; x < 31; x++) for (int z = 0; z < 31; z++) {
            double d = Math.hypot(x - 15, z - 14);
            if (d > 13) continue;
            boolean island = d < 3.2;
            for (int y = -7; y <= 2; y++) if (d < 11 || y < 0) {
                boolean bed = y == -7 || d > 10;
                if (y < 0) c.put(x, y, z, island || bed ? meat(r, .3) : Blocks.WATER.defaultBlockState());
                else if (c.at(x, y, z) != null) c.put(x, y, z, Canvas.AIR);
            }
            if (!island && d < 9 && r.nextInt(16) == 0) c.put(x, -6, z, Blocks.SEA_LANTERN.defaultBlockState());
        }
        for (int x = 14; x <= 16; x++) c.prop(ModBlocks.SPECIMEN_CRATE, x, 0, 13, SOUTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 15, 0, 15, SOUTH);
        for (int z = 18; z <= 24; z++) for (int x = 14; x <= 16; x++) if (r.nextInt(5) > 0) c.put(x, -1, z, ModBlocks.GRATE);
        glow(c, 220, 13);
        c.grow(ModBlocks.FLESH_GROWTH, 160, 15, 14, 7);
        c.grow(ModBlocks.LACQUER_GROWTH, 60, 5, 22, 3);
        return c;
    }

    /** One of the vaults: what the others died trying to carry out. */
    static Canvas hoard(RandomSource r) {
        Canvas c = room(new Canvas.Look(ModBlocks.DENTED_PLATING, ModBlocks.FLESH_BLOCK, null, ModBlocks.PLATING, ModBlocks.FLESH_BLOCK, ModBlocks.PLATING, .45f), 13, 6, 13, r, SOUTH);
        c.door(ModBlocks.BLAST_DOOR, 6, 0, 13, SOUTH);
        for (int x : new int[] {2, 10}) for (int z = 2; z < 10; z += 2) c.prop(z % 4 == 0 ? ModBlocks.SPECIMEN_CRATE : ModBlocks.SUPPLY_CRATE, x, 0, z, x == 2 ? EAST : WEST);
        for (int x = 4; x <= 8; x++) c.tall(ModBlocks.LOCKER, x, 0, 0, SOUTH);
        c.fill(5, 0, 5, 7, 0, 7, ModBlocks.HAZARD_CONCRETE);
        for (int i = 0; i < 2; i++) c.put(6, 1 + i, 6, Canvas.facing(ModBlocks.SPECIMEN_TANK, SOUTH).setValue(Pair.CELL, i).setValue(SpecimenTank.CONTENT, 1));
        c.prop(ModBlocks.SUPPLY_CRATE, 5, 1, 6, SOUTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 7, 1, 6, SOUTH);
        for (int x : new int[] {3, 9}) c.tall(ModBlocks.HANGING_BODY_BAG, x, 4, 6, NORTH);
        c.lamps(5, 4, 4, EAST);
        c.on(ModBlocks.ALARM_LIGHT, 2, 3, 12, AttachFace.WALL, NORTH);
        c.grow(ModBlocks.FLESH_GROWTH, 140, 6, 6, 4);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 6, 9, 2);
        return c;
    }
}
