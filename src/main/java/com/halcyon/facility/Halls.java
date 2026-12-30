package com.halcyon.facility;

import com.halcyon.registry.ModBlocks;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** Hallways, 5 wide and 4 high. Whatever its shape, one is a set of floor blocks with walls round them, open at the ends that are named. */
final class Halls {
    static final int WIDE = 5, HIGH = 4;

    private Halls() {}

    /** An arm of the hallway for every open side, meeting in a square in the middle. */
    static Canvas make(Canvas.Look look, int w, int d, Set<Direction> ends, RandomSource random) {
        Canvas c = new Canvas(w, HIGH, d, 1, random);
        boolean[][] in = new boolean[w + 2][d + 2];
        int x0 = (w - WIDE) / 2, z0 = (d - WIDE) / 2;
        boolean straight = ends.stream().allMatch(e -> e.getAxis() == Direction.Axis.Z);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean across = x >= x0 && x < x0 + WIDE, along = z >= z0 && z < z0 + WIDE;
            in[x + 1][z + 1] = across && along || across && z < z0 && ends.contains(Direction.NORTH) || across && z >= z0 && ends.contains(Direction.SOUTH)
                    || along && x < x0 && ends.contains(Direction.WEST) || along && x >= x0 && ends.contains(Direction.EAST);
        }
        for (int x = -1; x <= w; x++) for (int z = -1; z <= d; z++) {
            boolean beside = false;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) beside |= x + i >= 0 && x + i < w && z + j >= 0 && z + j < d && in[x + i + 1][z + j + 1];
            if (in[x + 1][z + 1]) {
                c.floor(look, x, z);
                for (int y = 0; y < HIGH; y++) c.put(x, y, z, Canvas.AIR);
                c.put(x, HIGH, z, look.ceiling());
            } else if (beside && !end(x, z, w, d, x0, z0, ends)) for (int y = -1; y <= HIGH; y++) c.wall(look, x, y, z);
        }
        for (Direction e : ends) c.ways.add(new Canvas.Way(e, (e.getAxis() == Direction.Axis.Z ? w : d) / 2));
        // pipes keep to the walls on two sides, and turn with them
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            if (!in[x + 1][z + 1]) continue;
            if (!in[x][z + 1] || !in[x + 1][z]) c.put(x, 3, z, random.nextInt(26) == 0 ? ModBlocks.BURST_PIPE : random.nextInt(5) == 0 ? ModBlocks.RUSTED_PIPE : ModBlocks.STEEL_PIPE);
        }
        int mx = w / 2, mz = d / 2;
        for (int z = mz % 4; z < d; z += 4) if (in[mx + 1][z + 1]) c.lamp(mx, 3, z, straight ? Direction.NORTH : Direction.EAST);
        for (int x = mx % 4; x < w; x += 4) if (in[x + 1][mz + 1] && x != mx) c.lamp(x, 3, mz, Direction.EAST);
        return c;
    }

    private static boolean end(int x, int z, int w, int d, int x0, int z0, Set<Direction> ends) {
        boolean across = x >= x0 && x < x0 + WIDE, along = z >= z0 && z < z0 + WIDE;
        return z == -1 && across && ends.contains(Direction.NORTH) || z == d && across && ends.contains(Direction.SOUTH) || x == -1 && along && ends.contains(Direction.WEST) || x == w && along && ends.contains(Direction.EAST);
    }

    static Canvas straight(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 5, 13, EnumSet.of(Direction.NORTH, Direction.SOUTH), r);
        c.prop(ModBlocks.FUSE_BOX, 4, 1, 6, Direction.WEST);
        c.sign(1, 4, 2, 9, Direction.WEST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 4, 0, 3, Direction.WEST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 12, 1, 8, 1.6);
        return c;
    }

    static Canvas corner(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 13, 13, EnumSet.of(Direction.NORTH, Direction.EAST), r);
        c.tall(ModBlocks.GAS_CYLINDERS, 4, 0, 8, Direction.EAST);
        c.on(ModBlocks.VENT_COVER, 4, 0, 6, AttachFace.WALL, Direction.EAST);
        c.grow(ModBlocks.LACQUER_GROWTH, 26, 5, 7, 1.6);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 8, 7, 8, 2);
        return c;
    }

    static Canvas tee(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 13, 13, EnumSet.of(Direction.WEST, Direction.EAST, Direction.SOUTH), r);
        c.sign(5, 6, 1, 4, Direction.SOUTH);
        c.on(ModBlocks.ALARM_LIGHT, 6, 2, 4, AttachFace.WALL, Direction.SOUTH);
        c.prop(ModBlocks.CONCRETE_BARRIER, 5, 0, 10, Direction.SOUTH);
        c.prop(ModBlocks.WARNING_CONE, 7, 0, 10, Direction.SOUTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 14, 8, 6, 2);
        return c;
    }

    static Canvas crossing(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 13, 13, EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST), r);
        for (int x = 5; x <= 7; x++) for (int z = 5; z <= 7; z++) c.put(x, -1, z, x == 6 && z == 6 ? ModBlocks.BLOODY_DRAIN : ModBlocks.HAZARD_CONCRETE);
        c.flat(ModBlocks.BODY_BAG, 5, 0, 9, Direction.SOUTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 14, 6, 8, 2);
        return c;
    }

    /** The roof has come down. Nobody gets through, and the light at the end still works. */
    static Canvas collapsed(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 5, 11, EnumSet.of(Direction.SOUTH), r);
        for (int z = 3; z <= 7; z++) for (int x = 0; x < 5; x++) {
            int top = Math.min(4, 8 - z + r.nextInt(2) - Math.abs(x - 2) / 2);
            for (int y = 0; y < top; y++) c.put(x, y, z, r.nextInt(3) == 0 ? ModBlocks.STAINED_CONCRETE : r.nextInt(2) == 0 ? ModBlocks.CONCRETE : ModBlocks.RUSTED_PLATING);
            if (z > 5 && r.nextInt(3) == 0 && c.free(x, top, z)) c.put(x, top, z, Looks.named("annex_concrete_slab"));
        }
        c.grow(ModBlocks.BLOOD_SPLATTER, 10, 2, 9, 1);
        c.grow(ModBlocks.BLOODY_HANDPRINTS, 8, 2, 8, 2);
        return c;
    }

    /** Somebody tried to hold this one. */
    static Canvas checkpoint(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 5, 17, EnumSet.of(Direction.NORTH, Direction.SOUTH), r);
        for (int x : new int[] {0, 1}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 6, Direction.NORTH);
        for (int x : new int[] {3, 4}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 9, Direction.NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 8, Direction.EAST);
        c.prop(ModBlocks.WARNING_CONE, 3, 0, 5, Direction.NORTH);
        c.on(ModBlocks.ALARM_LIGHT, 0, 2, 7, AttachFace.WALL, Direction.EAST);
        c.on(ModBlocks.ALARM_LIGHT, 4, 2, 7, AttachFace.WALL, Direction.WEST);
        c.flat(ModBlocks.BODY_BAG, 4, 0, 12, Direction.NORTH);
        c.prop(ModBlocks.GUT_PILE, 2, 0, 4, Direction.NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 26, 2, 4, 2);
        return c;
    }

    /** Lacquer has taken it. */
    static Canvas overgrown(Canvas.Look look, RandomSource r) {
        Canvas c = make(look, 5, 13, EnumSet.of(Direction.NORTH, Direction.SOUTH), r);
        for (int i = 0; i < 9; i++) c.put(r.nextInt(5), -1, 3 + r.nextInt(7), ModBlocks.FLESH_BLOCK);
        for (int i = 0; i < 12; i++) c.put(r.nextBoolean() ? -1 : 5, r.nextInt(4), 3 + r.nextInt(7), ModBlocks.FLESH_BLOCK);
        c.grow(ModBlocks.FLESH_GROWTH, 90, 1, 6, 2.4);
        c.grow(ModBlocks.LACQUER_GROWTH, 50, 3, 7, 2.6);
        c.prop(ModBlocks.BONE_PILE, 4, 0, 6, Direction.WEST);
        return c;
    }
}
