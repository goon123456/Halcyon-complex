package com.halcyon.facility;

import static com.halcyon.facility.Quarters.room;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.puzzle.CableEntity;
import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

/** The rooms that are one puzzle each. What is where in them is measured from the block that keeps track of it, see com.halcyon.puzzle. */
public final class PuzzleRooms {
    private PuzzleRooms() {}

    /** A reel with a live cable on one side, its socket on the other, and in between the posts that it has to go round. */
    static Canvas cable(RandomSource r) {
        Canvas c = room(Looks.PLANT, 21, 5, 19, r, SOUTH);
        // wherever the cable may go stays bare, but for what is flat on the floor
        c.put(3, 0, 0, Canvas.facing(ModBlocks.CABLE_REEL, SOUTH));
        c.marks.add(new Canvas.Mark("cable", new BlockPos(3, 0, 0)));
        c.put(17, 1, 0, Canvas.facing(ModBlocks.CABLE_SOCKET, SOUTH));
        c.put(17, 0, 0, Canvas.AIR);
        List<int[]> posts = posts(r);
        for (int tries = 0; tries < 30 && plan(posts).way().isEmpty(); tries++) posts = posts(r);
        for (int i = 0; i < posts.size(); i++) {
            int x = posts.get(i)[0], z = posts.get(i)[1];
            boolean bad = i >= 5;
            c.put(x, 0, z, Canvas.facing(bad ? ModBlocks.BURNT_POST : ModBlocks.CABLE_POST, Direction.from2DDataValue(r.nextInt(4))));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx == 0 && dz == 0 || bad && r.nextInt(3) > 0) c.put(x + dx, -1, z + dz, bad ? Blocks.BLACK_CONCRETE.defaultBlockState() : ModBlocks.HAZARD_CONCRETE.get().defaultBlockState());
            if (bad) c.grow(ModBlocks.BLOOD_SPLATTER, 10, x, z, 1.1);
        }
        for (int y = 2; y < 5; y++) { c.put(3, y, 0, ModBlocks.STEEL_PIPE); c.put(17, y, 0, ModBlocks.STEEL_PIPE); }
        c.pipe(ModBlocks.STEEL_PIPE, 4, 4, 0, 16, 4, 0);
        for (int x : new int[] {7, 8, 12, 13}) c.tall(ModBlocks.SERVER_RACK, x, 0, 0, SOUTH);
        for (int x : new int[] {9, 10, 11}) c.prop(ModBlocks.FUSE_BOX, x, 1, 0, SOUTH);
        for (int z : new int[] {3, 4}) c.prop(ModBlocks.CABLE_SPOOL, 0, 0, z, EAST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 12, EAST);
        c.tall(ModBlocks.LOCKER, 20, 0, 8, WEST);
        c.tall(ModBlocks.LOCKER, 20, 0, 9, WEST);
        c.prop(ModBlocks.WASTE_DRUM, 20, 0, 15, WEST);
        c.flat(ModBlocks.BODY_BAG, 0, 0, 16, SOUTH);
        c.prop(ModBlocks.TRASH_BAGS, 20, 0, 17, WEST);
        c.lamps(4, 5, 5, EAST);
        return c;
    }

    private static List<int[]> posts(RandomSource r) {
        List<int[]> posts = new ArrayList<>();
        for (int far = 4; posts.size() < 8; far = 3) for (int tries = 0; tries < 400 && posts.size() < 8; tries++) {
            int x = 3 + r.nextInt(15), z = 4 + r.nextInt(11), near = far;
            if (posts.stream().allMatch(p -> Math.hypot(p[0] - x, p[1] - z) >= near)) posts.add(new int[] {x, z});
        }
        return posts;
    }

    /** The last three are burnt. */
    private static CableEntity plan(List<int[]> posts) {
        List<CableEntity.Post> all = new ArrayList<>();
        for (int i = 0; i < posts.size(); i++) all.add(new CableEntity.Post(posts.get(i)[0] + .5, posts.get(i)[1] + .5, i >= 5));
        return CableEntity.plan(new BlockPos(3, 0, 0), Canvas.facing(ModBlocks.CABLE_REEL, SOUTH), all, new Vec3(17.5, 1.45, .38));
    }

    /** For the checks: how many of so many rooms can be done at the first try, and whether all can in the end. */
    public static String tryOut(int many) {
        int first = 0, last = 0;
        long began = System.nanoTime(), worst = 0;
        double most = 0;
        for (int i = 0; i < many; i++) {
            RandomSource r = RandomSource.create(i);
            List<int[]> posts = posts(r);
            long at = System.nanoTime();
            boolean can = !plan(posts).way().isEmpty();
            if (can) first++;
            for (int tries = 0; tries < 30 && !can; tries++) can = !plan(posts = posts(r)).way().isEmpty();
            if (can) last++;
            worst = Math.max(worst, System.nanoTime() - at);
            most = Math.max(most, plan(posts).most());
        }
        return String.format("cable rooms %d, at once %d, in the end %d, %d ms each, %d at worst, longest cable %.0f", many, first, last, (System.nanoTime() - began) / many / 1000000, worst / 1000000, most);
    }

    /** Where people were put together out of what was left of others. */
    static Canvas fitting(RandomSource r) {
        Canvas c = room(Looks.LAB, 21, 5, 13, r, SOUTH);
        int belt = 2;
        c.put(1, 0, 6, Canvas.facing(ModBlocks.FITTING_CONSOLE, SOUTH));
        c.marks.add(new Canvas.Mark("fitting", new BlockPos(1, 0, 6)));
        for (int x = 3; x <= 16; x++) c.put(x, 0, belt, Canvas.facing(ModBlocks.FITTING_BELT, SOUTH));
        // the hatch that the trunks come out of
        for (int z = 1; z <= 3; z++) for (int y = 0; y < 5; y++) for (int x = 0; x <= 2; x++) if (!(x > 0 && z == belt && y < 3)) c.put(x, y, z, y == 3 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING);
        for (int x = 1; x <= 2; x++) { c.put(x, 0, belt, Canvas.facing(ModBlocks.FITTING_BELT, SOUTH)); }
        c.put(0, 1, belt, Blocks.BLACK_CONCRETE.defaultBlockState());
        // three presses on their gantries, and what works them in front
        for (int x : new int[] {6, 9, 12}) {
            c.put(x, 4, belt, ModBlocks.PLATING);
            c.put(x, 4, belt - 1, ModBlocks.HAZARD_CONCRETE);
            c.put(x, 4, belt - 2, ModBlocks.PLATING);
            for (int y = 0; y < 4; y++) c.put(x, y, 0, ModBlocks.RUSTED_PIPE);
            c.put(x, 0, 4, Canvas.facing(ModBlocks.FITTING_BUTTON, SOUTH));
            c.put(x - 1, 0, 4, Canvas.facing(ModBlocks.FITTING_CRANK, SOUTH));
        }
        // the arch that looks at them, and the hole for those it does not like
        for (int y = 0; y < 5; y++) for (int z : new int[] {1, 3}) if (z == 1 || y > 2) c.put(15, y, z, y == 3 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING); // open in front, so that everybody sees who stands there
        c.put(15, 4, belt, ModBlocks.PLATING);
        for (int x = 17; x <= 19; x++) for (int z = 1; z <= 3; z++) for (int y = 0; y < 5; y++) {
            boolean mouth = z == belt && x < 19;
            if (mouth && y > 0) c.put(x, y, z, Canvas.AIR);
            else c.put(x, y, z, mouth ? Blocks.BLACK_CONCRETE.defaultBlockState() : (y == 0 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.RUSTED_PLATING).get().defaultBlockState());
        }
        for (int x = 17; x <= 18; x++) for (int y = 1; y < 3; y++) c.put(x, y, 3, ModBlocks.CELL_BARS); // so that everybody can see in
        c.growIn(ModBlocks.BLOOD_SPLATTER, 60, 16, 0, 4, 20, 2, 7);
        // the one that is as it should be, behind glass
        for (int x = 3; x <= 4; x++) {
            c.put(x, 0, 0, ModBlocks.PLATING);
            c.put(x, 4, 0, ModBlocks.PLATING);
            for (int y = 1; y < 4; y++) c.put(x, y, -1, Blocks.BLACK_CONCRETE.defaultBlockState());
        }
        for (int y = 0; y < 5; y++) { c.put(2, y, 0, ModBlocks.PLATING); c.put(5, y, 0, ModBlocks.PLATING); }
        c.put(3, 3, 0, Canvas.AIR);
        c.put(4, 3, 0, Canvas.AIR);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 9, EAST);
        c.tall(ModBlocks.METAL_SHELF, 0, 0, 10, EAST);
        c.flat(ModBlocks.GURNEY, 17, 0, 11, WEST);
        c.flat(ModBlocks.BODY_BAG, 5, 0, 12, EAST);
        c.flat(ModBlocks.BODY_BAG, 5, 0, 11, EAST);
        for (int z : new int[] {8, 9}) c.tall(ModBlocks.LOCKER, 20, 0, z, WEST);
        c.prop(ModBlocks.SPECIMEN_CRATE, 20, 0, 6, WEST);
        for (int x : new int[] {14, 15}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 12, NORTH);
        c.prop(ModBlocks.GUT_PILE, 14, 1, 12, NORTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 15, 1, 12, NORTH);
        for (int x : new int[] {4, 8, 11, 14}) c.put(x, -1, 3, r.nextBoolean() ? ModBlocks.BLOODY_DRAIN : ModBlocks.DRAIN);
        for (int x = 2; x < 21; x += 4) for (int z : new int[] {5, 9}) c.lamp(x, 4, z, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 10, 4, 3.4);
        return c;
    }

    /** They were taught one hymn, and it is all that is left in them. */
    static Canvas choir(RandomSource r) {
        Canvas c = room(Looks.CELL, 15, 7, 15, r, SOUTH);
        for (int x = 1; x <= 13; x++) for (int y = 0; y < 4; y++) c.put(x, y, -1, y == 0 || y == 3 ? ModBlocks.PLATING : ModBlocks.PADDED_WALL);
        for (int i = 0; i < 5; i++) c.put(3 + 2 * i, 1, 0, Canvas.facing(ModBlocks.CHOIR_HEAD, SOUTH));
        c.put(7, 0, 6, Canvas.facing(ModBlocks.CHOIR_ORGAN, SOUTH));
        c.marks.add(new Canvas.Mark("choir", new BlockPos(7, 0, 6)));
        for (int x = 1; x <= 13; x++) for (int z = 0; z <= 6; z++) if (x < 2 || x > 12 || z == 6 && x != 7) c.put(x, -1, z, ModBlocks.HAZARD_CONCRETE);
        for (int x = 2; x <= 12; x++) for (int z = 1; z < 6; z++) if (r.nextInt(3) == 0) c.put(x, -1, z, ModBlocks.BLOODY_TILES);
        for (int z : new int[] {9, 11, 13}) for (int x = 2; x < 13; x++) if (Math.abs(x - 7) > 1 && r.nextInt(6) > 0) c.stair(Looks.named("annex_concrete_stairs"), x, 0, z, SOUTH);
        c.flat(ModBlocks.BODY_BAG, 0, 0, 8, SOUTH);
        c.prop(ModBlocks.BONE_PILE, 14, 0, 7, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 14, 0, 10, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 12, EAST);
        for (int z : new int[] {2, 5}) for (int x : new int[] {0, 14}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 3, z, AttachFace.WALL, x == 0 ? EAST : WEST);
        for (int x : new int[] {3, 7, 11}) for (int z : new int[] {9, 13}) c.lamp(x, 6, z, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 60, 7, 3, 2.6);
        c.growIn(ModBlocks.SCRATCHED_TALLIES, 30, 0, 0, 7, 14, 2, 14);
        return c;
    }
}
