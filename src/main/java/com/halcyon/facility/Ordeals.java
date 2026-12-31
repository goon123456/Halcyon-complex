package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Mains;
import com.halcyon.deco.Prop;
import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The rooms of those who wait on every fifth floor, and who is kept in them. */
final class Ordeals {
    private Ordeals() {}

    static void join() {
        Guests.KEEPERS.put("long_man", (level, at, facing, depth) -> com.halcyon.entity.LongMan.keep(level, at));
        Guests.KEEPERS.put("main", (level, at, facing, depth) -> com.halcyon.entity.Passing.keep(level, at));
        Guests.KEEPERS.put("ward", (level, at, facing, depth) -> com.halcyon.entity.Ward.keep(level, at, facing.toYRot()));
        Guests.KEEPERS.put("litter", (level, at, facing, depth) -> com.halcyon.entity.Litter.keep(level, at, facing.toYRot()));
        Guests.KEEPERS.put("molt", (level, at, facing, depth) -> com.halcyon.entity.Molt.keep(level, at, facing.toYRot()));
        Guests.DRESS.put("Coolant plant", Ordeals::mains);
    }

    private static BlockState b(net.minecraft.world.level.block.Block block) { return block.defaultBlockState(); }

    // ------------------------------------------------------------------ the infirmary

    /** Forty beds in two rows, and somebody in every one of them. */
    static Canvas longWard(RandomSource r) {
        Canvas c = Quarters.room(Looks.LAB, 45, 9, 19, r, EAST, WEST);
        for (int x = 3; x <= 41; x += 2) {
            c.flat(ModBlocks.WARD_BED, x, 0, 1, NORTH);
            c.flat(ModBlocks.WARD_BED, x, 0, 17, SOUTH);
            if (x % 8 == 3) for (int z : new int[] {0, 18}) c.on(ModBlocks.FLUORESCENT_LIGHT, x + 1, 3, z, net.minecraft.world.level.block.state.properties.AttachFace.WALL, z == 0 ? SOUTH : NORTH);
            if (r.nextInt(3) == 0) c.tall(ModBlocks.IV_STAND, x + 1, 0, r.nextBoolean() ? 0 : 18, r.nextBoolean() ? SOUTH : NORTH);
        }
        c.prop(ModBlocks.FILING_CABINET, 1, 0, 6, EAST);
        c.prop(ModBlocks.FILING_CABINET, 43, 0, 12, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 43, 0, 5, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 1, 0, 13, EAST);
        c.lamps(9, 9, 5, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 46, 22, 9, 9);
        c.marks.add(new Canvas.Mark("ward", new BlockPos(22, 0, 9)));
        return c;
    }

    // ------------------------------------------------------------------ containment

    /** Glass cells down both sides, two storeys high, and most of them came open from the inside. The middle is for what came out. */
    static Canvas moltHall(RandomSource r) {
        Canvas c = Quarters.room(Looks.CONTAINMENT, 33, 9, 21, r, EAST, WEST);
        BlockState glass = b(Blocks.TINTED_GLASS), wall = ModBlocks.PLATING.get().defaultBlockState();
        for (int side = 0; side < 2; side++) for (int k = 0; k < 4; k++) {
            int x0 = 1 + k * 8, front = side == 0 ? 4 : 16;
            Direction out = side == 0 ? SOUTH : NORTH;
            boolean burst = (k + side) % 2 == 0 || r.nextInt(4) == 0;
            for (int x = x0; x < x0 + 7; x++) for (int d = 0; d < 5; d++) {
                int z = side == 0 ? d : 20 - d;
                boolean pane = d == 4, post = x == x0 || x == x0 + 6;
                for (int y = 0; y < 6; y++) {
                    if (y == 5) c.put(x, y, z, wall);
                    else if (post) c.put(x, y, z, pane ? wall : glass);
                    else if (pane && !(burst && y < 4 - Math.abs(x - x0 - 3) / 2 && Math.abs(x - x0 - 3) < 3)) c.put(x, y, z, glass);
                }
            }
            if (burst) {
                c.grow(ModBlocks.FLESH_GROWTH, 34, x0 + 3, side == 0 ? 5 : 15, 2.2);
                c.grow(ModBlocks.BLOOD_SPLATTER, 20, x0 + 3, side == 0 ? 3 : 17, 2.5);
            }
            c.prop(r.nextBoolean() ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE, x0 + 1 + r.nextInt(2), 0, side == 0 ? 1 : 19, out);
            c.prop(ModBlocks.GUT_PILE, x0 + 5, 0, side == 0 ? 2 : 18, out);
            c.on(ModBlocks.FLUORESCENT_LIGHT, x0 + 3, 4, side == 0 ? 0 : 20, net.minecraft.world.level.block.state.properties.AttachFace.WALL, out);
        }
        c.prop(ModBlocks.CONTROL_CONSOLE, 32, 0, 5, WEST);
        c.prop(ModBlocks.SPECIMEN_CRATE, 0, 0, 15, EAST);
        c.lamps(8, 10, 6, EAST);
        c.marks.add(new Canvas.Mark("molt", new BlockPos(16, 0, 10)));
        return c;
    }

    // ------------------------------------------------------------------ the kennels

    /** Where they were let out to run: cages round three sides, all of them open, and what they were fed on in the middle. */
    static Canvas dogRun(RandomSource r) {
        Canvas c = Quarters.room(Looks.KENNELS, 35, 8, 25, r, SOUTH, NORTH);
        for (int side = 0; side < 2; side++) for (int k = 0; k < 5; k++) { // east and west, one above the other
            int z0 = 2 + k * 4;
            for (int d = 0; d < 4; d++) for (int y = 0; y < 6; y++) {
                int x = side == 0 ? d : 34 - d;
                c.put(x, y, z0 - 1, y == 3 ? ModBlocks.PLATING : ModBlocks.CELL_BARS);
                if (k == 4) c.put(x, y, z0 + 4, y == 3 ? ModBlocks.PLATING : ModBlocks.CELL_BARS);
                if (y == 3) for (int z = z0; z < z0 + 4; z++) c.put(x, y, z, ModBlocks.GRATE);
            }
            int x = side == 0 ? 3 : 31;
            for (int z = z0; z < z0 + 3; z++) for (int y = 0; y < 6; y++) if (y != 3 && (y > 3 ? r.nextInt(5) > 0 : y == 2 && r.nextInt(3) > 0 || z == z0 && r.nextBoolean())) c.put(x, y, z, ModBlocks.CELL_BARS);
            c.prop(r.nextInt(3) == 0 ? ModBlocks.GUT_PILE : ModBlocks.BONE_PILE, side == 0 ? 1 : 33, 0, z0 + r.nextInt(3), side == 0 ? EAST : WEST);
            if (r.nextBoolean()) c.prop(ModBlocks.SHACKLES, side == 0 ? 0 : 34, 1, z0 + 1, side == 0 ? EAST : WEST);
        }
        for (int z : new int[] {0, 24}) for (int x = 6; x < 30; x++) if (Math.abs(x - 17) > 3) {
            if (x % 6 == 0) c.tall(ModBlocks.LOCKER, x, 0, z, z == 0 ? SOUTH : NORTH);
            else if (x % 6 == 3) c.prop(ModBlocks.WASTE_DRUM, x, 0, z, z == 0 ? SOUTH : NORTH);
            if (x % 6 == 1) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, z, net.minecraft.world.level.block.state.properties.AttachFace.WALL, z == 0 ? SOUTH : NORTH);
        }
        for (int x = 5; x < 30; x++) c.put(x, -1, 12, ModBlocks.BLOODY_DRAIN);
        for (int i = 0; i < 9; i++) c.prop(r.nextBoolean() ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE, 7 + r.nextInt(21), 0, 5 + r.nextInt(15), Direction.Plane.HORIZONTAL.getRandomDirection(r));
        c.grow(ModBlocks.BLOOD_SPLATTER, 90, 17, 12, 9);
        c.lamps(9, 12, 6, EAST);
        c.marks.add(new Canvas.Mark("litter", new BlockPos(17, 0, 12)));
        return c;
    }

    // ------------------------------------------------------------------ the coolant plant

    /** Where the main comes together: once round the walls and over the doors, with a gate every so often and a wheel for what is between two of them. */
    static Canvas pipeHall(RandomSource r) {
        Canvas c = Quarters.room(Looks.COOLANT, 31, 9, 23, r, NORTH, SOUTH, WEST);
        List<BlockPos> ring = new ArrayList<>();
        for (Direction side : new Direction[] {NORTH, EAST, SOUTH, WEST}) { // clockwise, each wall up to its next corner
            int n = c.length(side) - 1;
            boolean door = side != EAST;
            for (int i = 0; i < n; i++) {
                int along = side == NORTH || side == EAST ? i : n - i, mid = c.length(side) / 2, off = along - mid;
                int[] p = c.on(side, along, 0);
                boolean up = door && Math.abs(off) <= 4;
                boolean first = up && (side == NORTH || side == EAST ? off == -4 : off == 4), last = up && !first && Math.abs(off) == 4;
                if (first) for (int y = 1; y <= 4; y++) ring.add(new BlockPos(p[0], y, p[1]));
                else if (last) for (int y = 4; y >= 1; y--) ring.add(new BlockPos(p[0], y, p[1]));
                else ring.add(new BlockPos(p[0], up ? 4 : 1, p[1]));
            }
        }
        int n = ring.size();
        List<Integer> low = new ArrayList<>(); // where a gate can go
        for (int i = 0; i < n; i++) {
            BlockPos at = ring.get(i), before = ring.get((i + n - 1) % n), after = ring.get((i + 1) % n);
            BlockPos a = at.subtract(before), z = after.subtract(at);
            Direction way = Direction.fromDelta(z.getX(), z.getY(), z.getZ());
            if (!a.equals(z)) c.put(at.getX(), at.getY(), at.getZ(), ModBlocks.MAIN_JOINT);
            else {
                c.put(at.getX(), at.getY(), at.getZ(), ModBlocks.GLASS_MAIN.get().defaultBlockState().setValue(Mains.Length.AXIS, way.getAxis()));
                if (at.getY() == 1) low.add(i);
            }
        }
        List<Integer> gates = new ArrayList<>();
        for (int k = 0; k < 5; k++) {
            int want = 3 + k * n / 5, best = -1;
            for (int i : low) if (low.contains((i + 1) % n) && low.contains((i + n - 1) % n) && (best < 0 || Math.abs(i - want) < Math.abs(best - want))) best = i;
            gates.add(best);
            BlockPos at = ring.get(best);
            c.put(at.getX(), 1, at.getZ(), ModBlocks.MAIN_SLUICE.get().defaultBlockState().setValue(Mains.Sluice.FACING, inward(c, at)));
        }
        for (int k = 0; k < 5; k++) { // a post with the wheel for that stretch, out in the room, and the feed over everybody's head
            int from = gates.get(k), to = gates.get((k + 1) % 5) + (k == 4 ? n : 0), want = (from + to) / 2, best = -1;
            for (int i : low) {
                int j = i < from ? i + n : i;
                BlockPos at = ring.get(i);
                if (j > from + 3 && j < to - 3 && Math.min(at.getX(), 30 - at.getX()) + Math.min(at.getZ(), 22 - at.getZ()) > 4 && (best < 0 || Math.abs(j - want) < Math.abs((best < from ? best + n : best) - want))) best = i;
            }
            BlockPos at = ring.get(best);
            Direction in = inward(c, at);
            BlockPos post = at.relative(in, 4);
            for (int y = 0; y < 3; y++) c.put(post.getX(), y, post.getZ(), y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING);
            BlockPos wheel = post.relative(in);
            c.put(wheel.getX(), 1, wheel.getZ(), ModBlocks.COOLANT_WHEEL.get().defaultBlockState().setValue(Prop.FACING, in));
            for (int i = 0; i <= 4; i++) c.put(at.relative(in, i).getX(), 3, at.relative(in, i).getZ(), ModBlocks.STEEL_PIPE);
            c.pipe(ModBlocks.STEEL_PIPE, at.getX(), 2, at.getZ(), at.getX(), 2, at.getZ());
        }
        for (int i = 0; i < n; i++) { // what it stands on
            BlockPos at = ring.get(i);
            if (at.getY() == 1 && i % 6 == 0) c.put(at.getX(), 0, at.getZ(), ModBlocks.GRATE);
        }
        for (int mx : new int[] {10, 20}) for (int x = mx - 2; x <= mx + 2; x++) for (int z = 9; z <= 13; z++) for (int y = 0; y < 5; y++) { // two tanks to stand behind
            double d = Math.hypot(x - mx, z - 11);
            if (d < 2.4) c.put(x, y, z, y == 0 || y == 4 ? ModBlocks.PLATING.get().defaultBlockState() : d > 1.4 ? b(Blocks.LIGHT_BLUE_STAINED_GLASS) : b(Blocks.BLUE_ICE));
        }
        for (int mx : new int[] {10, 20}) c.pipe(ModBlocks.STEEL_PIPE, mx, 5, 11, mx, 8, 11);
        for (int x = 8; x < 23; x++) if (c.at(x, 0, 11).isAir()) c.put(x, -1, 11, ModBlocks.GRATE);
        c.prop(ModBlocks.SUPPLY_CRATE, 15, 0, 10, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 28, 0, 11, WEST);
        c.lamps(8, 7, 7, EAST);
        BlockPos home = ring.get(low.get(0));
        c.marks.add(new Canvas.Mark("long_man", home));
        return c;
    }

    private static Direction inward(Canvas c, BlockPos at) {
        return at.getZ() == 0 ? SOUTH : at.getZ() == c.d - 1 ? NORTH : at.getX() == 0 ? EAST : WEST;
    }

    /** Lengths of the main right across under the ceilings of the rest of the floor. */
    private static void mains(String name, Canvas c) {
        if (Set.of("pipe_hall", "safe_room", "arrival", "elevator").contains(name)) return;
        record Run(int x, int z, boolean east, int long_) {}
        int y = c.h - 1;
        List<Run> all = new ArrayList<>();
        for (boolean east : new boolean[] {true, false}) for (int z = 0; z < (east ? c.d : c.w); z++) for (int x = 0; x < (east ? c.w : c.d); x++) {
            int from = x;
            while (x < (east ? c.w : c.d) && c.free(east ? x : z, y, east ? z : x) && c.free(east ? x : z, y - 1, east ? z : x)) x++;
            if (x - from < 8 || x - from > 60 || !wall(c, east ? from - 1 : z, y, east ? z : from - 1) || !wall(c, east ? x : z, y, east ? z : x)) continue;
            all.add(new Run(east ? from : z, east ? z : from, east, x - from));
        }
        java.util.Collections.shuffle(all, new java.util.Random(c.random.nextLong()));
        all.sort(java.util.Comparator.comparingInt(run -> -Math.min(run.long_, 26)));
        int most = name.equals("halls") ? 4 : 1;
        for (Run run : all) {
            if (most == 0) return;
            boolean free = true;
            for (int i = 0; i < run.long_; i++) free &= c.free(run.east ? run.x + i : run.x, y, run.east ? run.z : run.z + i);
            if (!free) continue;
            for (int i = 0; i < run.long_; i++) c.put(run.east ? run.x + i : run.x, y, run.east ? run.z : run.z + i, ModBlocks.GLASS_MAIN.get().defaultBlockState().setValue(Mains.Length.AXIS, run.east ? Direction.Axis.X : Direction.Axis.Z));
            c.marks.add(new Canvas.Mark("main", new BlockPos(run.x, y, run.z)));
            most--;
        }
    }

    private static boolean wall(Canvas c, int x, int y, int z) {
        BlockState s = c.at(x, y, z);
        return s != null && s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
}
