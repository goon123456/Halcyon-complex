package com.halcyon.facility;

import static com.halcyon.facility.Quarters.RUBBISH;
import static com.halcyon.facility.Quarters.room;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Fan;
import com.halcyon.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The gardens. They grew food for everyone down here, until it was easier to feed the plants than the people. */
final class Gardens {
    private Gardens() {}

    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState(), CARPET = Blocks.MOSS_CARPET.defaultBlockState(), SOIL = Blocks.PODZOL.defaultBlockState(), DIRT = Blocks.ROOTED_DIRT.defaultBlockState(),
            WATER = Blocks.WATER.defaultBlockState(), LEAF = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), BLOOM = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

    /** Whatever will stand on soil in the dark. */
    private static void plant(Canvas c, int x, int y, int z) {
        if (!c.free(x, y, z)) return;
        RandomSource r = c.random;
        switch (r.nextInt(12)) {
            case 0, 1 -> { if (c.free(x, y + 1, z)) for (int i = 0; i < 2; i++) c.put(x, y + i, z, Blocks.LARGE_FERN.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, i == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)); }
            case 2, 3, 4 -> c.put(x, y, z, Blocks.FERN.defaultBlockState());
            case 5 -> c.put(x, y, z, Blocks.AZALEA.defaultBlockState());
            case 6 -> c.put(x, y, z, Blocks.DEAD_BUSH.defaultBlockState());
            case 7 -> c.put(x, y, z, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(BlockStateProperties.AGE_3, 2 + r.nextInt(2)));
            case 8 -> c.put(x, y, z, Blocks.FLOWERING_AZALEA.defaultBlockState());
            case 9 -> c.put(x, y, z, Blocks.TORCHFLOWER.defaultBlockState());
            default -> c.put(x, y, z, Blocks.SHORT_GRASS.defaultBlockState());
        }
    }

    /** What has come through the ceiling, and in places still gives light. */
    private static void hang(Canvas c, int count, int top) {
        RandomSource r = c.random;
        for (int i = 0; i < count; i++) {
            int x = r.nextInt(c.w), z = r.nextInt(c.d), long_ = 1 + r.nextInt(3);
            if (!c.free(x, top, z)) continue;
            BlockState over = c.at(x, top + 1, z);
            if (over == null || !over.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) continue;
            if (r.nextInt(3) > 0) { c.put(x, top, z, Blocks.HANGING_ROOTS.defaultBlockState()); continue; }
            for (int y = top; y > top - long_ && y > 2; y--) {
                if (!c.free(x, y, z)) break;
                boolean end = y == top - long_ + 1 || y == 3 || !c.free(x, y - 1, z);
                c.put(x, y, z, (end ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState().setValue(BlockStateProperties.BERRIES, r.nextInt(4) == 0));
                if (end) break;
            }
        }
    }

    /** Moss over the floor, thickest round one place. */
    private static void creep(Canvas c, int x0, int z0, double far) {
        for (int x = 0; x < c.w; x++) for (int z = 0; z < c.d; z++) {
            double d = Math.hypot(x - x0, z - z0) / far + c.random.nextDouble() * .5;
            BlockState floor = c.at(x, -1, z);
            if (d > 1 || floor == null || floor.isAir() || !floor.getFluidState().isEmpty() || !c.free(x, 0, z)) continue;
            c.put(x, -1, z, MOSS);
            if (c.random.nextInt(5) == 0) plant(c, x, 0, z); else if (c.random.nextInt(4) == 0) c.put(x, 0, z, CARPET);
        }
    }

    private static void bed(Canvas c, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean rim = x == x0 || x == x1 || z == z0 || z == z1;
            c.put(x, 0, z, rim ? ModBlocks.PLATING.get().defaultBlockState() : c.random.nextInt(4) == 0 ? DIRT : SOIL);
            if (!rim && c.random.nextInt(5) > 0) plant(c, x, 1, z);
        }
    }

    /** A hall of beds under glass, and in the middle the tree. What hangs from it is not fruit. */
    static Canvas greenhouse(RandomSource r) {
        Canvas c = room(Looks.GARDEN, 37, 12, 27, r, NORTH, SOUTH, EAST, WEST);
        for (int x : new int[] {2, 26}) for (int z : new int[] {2, 8, 16, 22}) bed(c, x, z, x + 8, z + 2);
        for (int x = 0; x < 37; x += 6) { // ribs, and panes between them that light up behind
            for (int y = 0; y < 12; y++) for (int z : new int[] {0, 26}) if (Math.abs(x - 18) > 2) c.put(x, y, z, ModBlocks.PLATING);
            for (int z = 0; z < 27; z++) c.put(x, 11, z, ModBlocks.RUSTED_PLATING);
        }
        for (int x = 0; x < 37; x++) for (int z = 0; z < 27; z++) if (x % 6 != 0) c.put(x, 11, z, r.nextInt(9) == 0 ? Canvas.AIR : (r.nextInt(5) == 0 ? Blocks.GREEN_STAINED_GLASS : Blocks.LIGHT_GRAY_STAINED_GLASS).defaultBlockState());
        for (int x = 3; x < 37; x += 6) for (int z = 3; z < 27; z += 5) c.on(r.nextInt(5) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, 10, z, AttachFace.CEILING, EAST);
        for (int x : new int[] {6, 30}) for (int z : new int[] {6, 20}) { c.fill(x, 7, z, x, 10, z, Blocks.CHAIN.defaultBlockState()); c.put(x, 6, z, ModBlocks.PLATING); c.on(ModBlocks.FLUORESCENT_LIGHT, x, 5, z, AttachFace.CEILING, EAST); }
        for (int x : new int[] {0, 12, 24, 36}) for (int z : new int[] {1, 25}) c.on(r.nextInt(5) == 0 ? ModBlocks.FLICKERING_LIGHT : ModBlocks.FLUORESCENT_LIGHT, x, 4, z, AttachFace.WALL, z == 1 ? SOUTH : NORTH);
        for (int z : new int[] {6, 20}) for (int x : new int[] {0, 36}) c.on(ModBlocks.FLUORESCENT_LIGHT, x, 4, z, AttachFace.WALL, x == 0 ? EAST : WEST);
        // the tree
        for (int x = 13; x <= 23; x++) for (int z = 8; z <= 18; z++) if (Math.hypot(x - 18, z - 13) < 5.6) { c.put(x, -1, z, r.nextInt(3) == 0 ? MOSS : SOIL); if (Math.hypot(x - 18, z - 13) > 2.6 && r.nextInt(3) == 0) plant(c, x, 0, z); }
        for (int y = 0; y < 9; y++) for (int x = 16; x <= 20; x++) for (int z = 11; z <= 15; z++) {
            double wide = y == 0 ? 2.3 : y < 2 ? 1.6 : y < 6 ? 1.1 : 1.5;
            if (Math.hypot(x - 18, z - 13) <= wide) c.put(x, y, z, r.nextInt(3) == 0 ? Blocks.STRIPPED_MANGROVE_WOOD.defaultBlockState() : ModBlocks.FLESH_BLOCK.get().defaultBlockState());
        }
        for (int arm = 0; arm < 7; arm++) { // its branches
            double turn = arm * Math.PI * 2 / 7 + r.nextDouble() * .5, x = 18, z = 13, y = 6 + r.nextInt(2);
            int n = 5 + r.nextInt(4);
            for (int i = 0; i < n; i++) {
                x += Math.cos(turn); z += Math.sin(turn); y = Math.min(9, y + r.nextDouble() * .6);
                int bx = (int) Math.round(x), by = (int) Math.round(y), bz = (int) Math.round(z);
                c.put(bx, by, bz, r.nextInt(3) == 0 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Blocks.STRIPPED_MANGROVE_WOOD.defaultBlockState());
                if (i > 1) for (int k = 0; k < 7; k++) { int lx = bx + r.nextInt(5) - 2, ly = Math.min(10, by + r.nextInt(3)), lz = bz + r.nextInt(5) - 2; if (c.free(lx, ly, lz)) c.put(lx, ly, lz, r.nextInt(5) == 0 ? BLOOM : LEAF); }
                if (i > 2 && i % 2 == 1 && c.free(bx, by - 1, bz) && c.free(bx, by - 2, bz)) c.tall(ModBlocks.HANGING_BODY_BAG, bx, by - 2, bz, r.nextBoolean() ? NORTH : EAST);
            }
        }
        c.grow(ModBlocks.FLESH_GROWTH, 90, 18, 13, 4);
        c.grow(ModBlocks.BLOOD_SPLATTER, 50, 18, 13, 4);
        hang(c, 40, 10);
        for (int x : new int[] {13, 14, 22, 23}) c.prop(ModBlocks.SUPPLY_CRATE, x, 0, 1, SOUTH);
        for (int x : new int[] {13, 23}) c.tall(ModBlocks.LOCKER, x, 0, 25, NORTH);
        creep(c, 18, 13, 15);
        c.litter(6, List.of(ModBlocks.BODY_BAG, ModBlocks.WARNING_CONE, ModBlocks.GUT_PILE, ModBlocks.BONE_PILE));
        return c;
    }

    /** Trays one over the other, with a lamp under each. */
    static Canvas racks(RandomSource r) {
        Canvas c = room(Looks.GARDEN, 21, 5, 15, r, NORTH, EAST);
        for (int z : new int[] {3, 7, 11}) for (int x = 2; x <= 17; x++) {
            if (x == 9 || x == 10) continue;
            boolean post = x == 2 || x == 8 || x == 11 || x == 17;
            for (int y = 0; y < 5; y++) {
                if (post) c.put(x, y, z, y == 0 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.PLATING);
                else if (y % 2 == 0) c.put(x, y, z, y == 4 ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(6) == 0 ? DIRT : MOSS);
                else if (r.nextInt(5) > 0) c.put(x, y, z, switch (r.nextInt(6)) { case 0 -> Blocks.AZALEA.defaultBlockState(); case 1 -> Blocks.RED_MUSHROOM.defaultBlockState(); case 2 -> Blocks.TORCHFLOWER.defaultBlockState(); case 3 -> Blocks.CRIMSON_FUNGUS.defaultBlockState(); default -> Blocks.FERN.defaultBlockState(); });
            }
        }
        for (int z : new int[] {1, 5, 9, 13}) for (int x = 2; x < 20; x += 5) c.lamp(x, 4, z, EAST);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 4, 0, 20, 4, 0);
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 0, 14, 0, 4, 14);
        for (int z : new int[] {5, 6, 9}) c.prop(ModBlocks.FILING_CABINET, 0, 0, z, EAST);
        for (int x : new int[] {6, 7}) c.prop(ModBlocks.SUPPLY_CRATE, x, 0, 14, NORTH);
        c.prop(ModBlocks.STEEL_TABLE, 14, 0, 14, NORTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 14, 1, 14, NORTH);
        c.prop(ModBlocks.GUT_PILE, 9, 0, 7, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 40, 9, 7, 2);
        creep(c, 9, 7, 7);
        hang(c, 16, 4);
        c.litter(4, RUBBISH);
        return c;
    }

    /** Where the power of the floor comes from: the lamps for all of this had their own supply. */
    static Canvas switchroom(RandomSource r) {
        Canvas c = room(Looks.PLANT, 15, 5, 11, r, SOUTH);
        for (int x : new int[] {1, 2, 4, 5, 9, 10, 12, 13}) c.tall(ModBlocks.SERVER_RACK, x, 0, 0, SOUTH);
        for (int x = 1; x < 14; x += 2) c.prop(ModBlocks.FUSE_BOX, x, 2, 0, SOUTH);
        c.prop(ModBlocks.CONTROL_CONSOLE, 7, 0, 3, SOUTH);
        for (int x : new int[] {5, 6, 8, 9}) c.prop(ModBlocks.STEEL_TABLE, x, 0, 3, SOUTH);
        c.prop(ModBlocks.LAB_MONITOR, 6, 1, 3, SOUTH);
        c.prop(ModBlocks.LAB_MONITOR, 8, 1, 3, SOUTH);
        for (int x : new int[] {0, 14}) c.pipe(ModBlocks.STEEL_PIPE, x, 0, 2, x, 4, 2);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 4, 2, 14, 4, 2);
        for (int x : new int[] {3, 7, 11}) c.put(x, 3, 0, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(Fan.FACING, SOUTH));
        c.prop(ModBlocks.CABLE_SPOOL, 13, 0, 8, WEST);
        c.prop(ModBlocks.CABLE_SPOOL, 13, 0, 9, WEST);
        c.lamps(4, 4, 4, EAST);
        c.sign(0, 0, 2, 6, EAST);
        c.flat(ModBlocks.BODY_BAG, 3, 0, 7, EAST);
        c.grow(ModBlocks.BLOOD_SPLATTER, 20, 4, 6, 1.6);
        creep(c, 14, 10, 6);
        return c;
    }

    /** Basins for fish. There are still ripples now and then. */
    static Canvas fishery(RandomSource r) {
        Canvas c = room(Looks.WET, 19, 5, 19, 5, r, NORTH, WEST);
        for (int x0 : new int[] {2, 11}) for (int z0 : new int[] {2, 11}) {
            c.fill(x0 - 1, -5, z0 - 1, x0 + 6, -1, z0 + 6, ModBlocks.GRIMY_TILES);
            c.fill(x0, -4, z0, x0 + 5, -1, z0 + 5, Canvas.AIR);
            c.fill(x0, -4, z0, x0 + 5, -2, z0 + 5, WATER);
            for (int i = 0; i < 9; i++) { int x = x0 + r.nextInt(6), z = z0 + r.nextInt(6); if (r.nextInt(3) > 0) c.put(x, -1, z, Blocks.LILY_PAD.defaultBlockState()); }
            for (int i = 0; i < 6; i++) c.put(x0 + r.nextInt(6), -4, z0 + r.nextInt(6), r.nextInt(3) == 0 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Blocks.SEAGRASS.defaultBlockState());
            for (int y = -4; y < 0; y++) c.put(x0, y, z0 + 2, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, EAST).setValue(BlockStateProperties.WATERLOGGED, y < -1));
        }
        for (int z = 0; z < 19; z++) for (int x : new int[] {8, 9}) if (r.nextInt(6) > 0) c.put(x, -1, z, ModBlocks.GRATE);
        for (int x : new int[] {4, 13}) c.pipe(ModBlocks.RUSTED_PIPE, x, 4, 0, x, 4, 18);
        for (int z : new int[] {4, 13}) for (int x : new int[] {3, 14}) c.pipe(ModBlocks.STEEL_PIPE, x + 1 - (x == 14 ? 2 : 0) + (x == 14 ? 0 : 0), 0, z, x + 1 - (x == 14 ? 2 : 0), 3, z);
        for (int x : new int[] {2, 9, 16}) for (int z : new int[] {2, 9, 16}) c.lamp(x, 4, z, EAST);
        c.tall(ModBlocks.HANGING_BODY_BAG, 9, 3, 13, NORTH);
        c.put(9, 4, 13, Blocks.CHAIN.defaultBlockState());
        for (int z : new int[] {15, 16, 17}) c.tall(ModBlocks.LOCKER, 18, 0, z, WEST);
        for (int x : new int[] {5, 6}) c.prop(ModBlocks.SUPPLY_CRATE, x, 0, 18, NORTH);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 9, 9, 3);
        c.grow(ModBlocks.FLESH_GROWTH, 40, 16, 16, 3);
        hang(c, 14, 4);
        return c;
    }

    /** They found out what makes things grow. One bed for each of them, and a sign with a number. */
    static Canvas orchard(RandomSource r) {
        Canvas c = room(Looks.GARDEN, 27, 7, 21, r, SOUTH, WEST);
        for (int row = 0; row < 3; row++) for (int k = 0; k < 6; k++) {
            int x = 2 + k * 4, z = 2 + row * 6;
            for (int i = 0; i < 3; i++) for (int j = 0; j < 4; j++) {
                boolean rim = i == 0 && k == 0 || j == 0 || j == 3;
                c.put(x + i, 0, z + j, rim ? ModBlocks.PLATING.get().defaultBlockState() : r.nextInt(3) == 0 ? DIRT : SOIL);
            }
            switch (r.nextInt(5)) {
                case 0 -> c.flat(ModBlocks.BODY_BAG, x + 1, 1, z + 1, NORTH);
                case 1 -> { c.put(x + 1, 1, z + 1, ModBlocks.FLESH_BLOCK); c.prop(ModBlocks.BONE_PILE, x + 1, 1, z + 2, NORTH); }
                case 2 -> { // a young one, that has not done with whoever is under it
                    for (int y = 1; y < 4; y++) c.put(x + 1, y, z + 1, y == 1 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : Blocks.STRIPPED_MANGROVE_WOOD.defaultBlockState());
                    for (int i = 0; i < 16; i++) { int lx = x + r.nextInt(3), ly = 3 + r.nextInt(3), lz = z + r.nextInt(3); if (c.free(lx, ly, lz)) c.put(lx, ly, lz, r.nextInt(3) == 0 ? BLOOM : LEAF); }
                }
                case 3 -> { plant(c, x + 1, 1, z + 1); plant(c, x + 1, 1, z + 2); }
                default -> { c.prop(ModBlocks.GUT_PILE, x + 1, 1, z + 1, NORTH); plant(c, x + 1, 1, z + 2); }
            }
            if (k < 5) plant(c, x + 2, 1, z + 1 + r.nextInt(2));
        }
        for (int x = 3; x < 27; x += 4) for (int z : new int[] {0, 7, 13, 19}) c.lamp(x, 6, z, EAST);
        for (int z : new int[] {6, 12}) for (int x = 3; x < 25; x += 4) if (r.nextInt(3) > 0) c.sign(3, x, 0, z, SOUTH);
        c.pipe(ModBlocks.STEEL_PIPE, 0, 5, 4, 26, 5, 4);
        c.pipe(ModBlocks.RUSTED_PIPE, 0, 5, 10, 26, 5, 10);
        c.put(13, 5, 10, ModBlocks.BURST_PIPE);
        for (int z : new int[] {8, 9}) c.prop(ModBlocks.SUPPLY_CRATE, 26, 0, z, WEST);
        for (int z : new int[] {14, 15}) c.prop(ModBlocks.FILING_CABINET, 26, 0, z, WEST);
        c.grow(ModBlocks.FLESH_GROWTH, 90, 13, 10, 6);
        c.grow(ModBlocks.BLOOD_SPLATTER, 60, 13, 10, 6);
        hang(c, 30, 6);
        return c;
    }

    /** What was left over went in here. Under the grate something still turns. */
    static Canvas compost(RandomSource r) {
        Canvas c = room(Looks.PLANT, 15, 6, 13, 5, r, NORTH);
        c.fill(2, -5, 3, 12, -1, 11, ModBlocks.RUSTED_PLATING);
        c.fill(3, -4, 4, 11, -1, 10, Canvas.AIR);
        for (int x = 3; x <= 11; x++) for (int z = 4; z <= 10; z++) {
            int high = (int) (2.6 - Math.hypot(x - 7, z - 7) * .45 + r.nextDouble());
            for (int y = 0; y <= Math.max(0, high); y++) c.put(x, -4 + y, z, r.nextInt(3) == 0 ? ModBlocks.FLESH_BLOCK.get().defaultBlockState() : r.nextBoolean() ? Blocks.MUD.defaultBlockState() : SOIL);
            int top = -3 + Math.max(0, high);
            if (top < 0 && r.nextInt(3) == 0) c.prop(r.nextInt(3) == 0 ? ModBlocks.BODY_BAG.get() instanceof com.halcyon.deco.Pair ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE : r.nextBoolean() ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE, x, top, z, Direction.from2DDataValue(r.nextInt(4)));
        }
        for (int y = -4; y < 0; y++) c.put(3, y, 7, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, EAST));
        c.fill(7, -1, 3, 7, -1, 11, ModBlocks.GRATE);
        for (int x = 2; x <= 12; x++) for (int z : new int[] {3, 11}) if (x != 7) c.bars(x, 0, z, x, 0, z);
        for (int z = 4; z <= 10; z++) for (int x : new int[] {2, 12}) if (!(x == 2 && z == 7)) c.bars(x, 0, z, x, 0, z);
        c.fill(5, 5, 7, 9, 5, 7, ModBlocks.RUSTED_PLATING); // the hopper it came down
        c.fill(6, 4, 6, 8, 4, 8, ModBlocks.RUSTED_PLATING);
        c.put(7, 4, 7, ModBlocks.GRATE);
        c.prop(ModBlocks.MEAT_HOOK, 5, 4, 7, NORTH);
        for (int z : new int[] {1, 11}) for (int x : new int[] {2, 7, 12}) c.lamp(x, 5, z, EAST);
        for (int z : new int[] {5, 6, 7}) c.prop(ModBlocks.WASTE_DRUM, 14, 0, z, WEST);
        c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, 11, EAST);
        c.tall(ModBlocks.LOCKER, 0, 0, 3, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 50, 7, 7, 3);
        c.grow(ModBlocks.BLOOD_SPLATTER, 40, 7, 3, 2.6);
        return c;
    }

    /** Nobody planted these. They give the only light that does not need a fuse. */
    static Canvas cellar(RandomSource r) {
        Canvas c = room(Looks.PLANT, 19, 7, 17, r, NORTH, EAST);
        for (int x = 0; x < 19; x++) for (int z = 0; z < 17; z++) if (r.nextInt(4) > 0) c.put(x, -1, z, r.nextInt(5) == 0 ? Blocks.MUD.defaultBlockState() : Blocks.MYCELIUM.defaultBlockState());
        for (int[] at : new int[][] {{4, 5, 5, 2}, {14, 4, 4, 1}, {9, 11, 5, 3}, {15, 13, 3, 2}, {3, 13, 3, 1}}) {
            int x0 = at[0] + r.nextInt(2), z0 = at[1], high = at[2], wide = at[3];
            boolean red = r.nextBoolean();
            for (int y = 0; y < high; y++) c.put(x0, y, z0, Blocks.MUSHROOM_STEM.defaultBlockState().setValue(HugeMushroomBlock.UP, false).setValue(HugeMushroomBlock.DOWN, false));
            for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) if (Math.abs(x) + Math.abs(z) < wide * 2 || wide == 1) c.put(x0 + x, high, z0 + z, x == 0 && z == 0 || r.nextInt(7) == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : (red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK).defaultBlockState());
        }
        for (int i = 0; i < 40; i++) { int x = r.nextInt(19), z = r.nextInt(17); if (c.clear(x, z) && c.at(x, -1, z).is(Blocks.MYCELIUM)) c.put(x, 0, z, (r.nextInt(3) == 0 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).defaultBlockState()); }
        for (int x : new int[] {3, 9, 15}) for (int z : new int[] {2, 8, 14}) c.lamp(x, 6, z, NORTH);
        for (int z : new int[] {8, 9}) c.prop(ModBlocks.SUPPLY_CRATE, 0, 0, z, EAST);
        c.prop(ModBlocks.CARDBOARD_BOXES, 0, 0, 10, EAST);
        for (int x : new int[] {13, 14}) c.tall(ModBlocks.METAL_SHELF, x, 0, 16, NORTH);
        c.flat(ModBlocks.BODY_BAG, 8, 0, 5, EAST); // they do well on this
        c.put(11, 0, 6, ModBlocks.FLESH_BLOCK);
        c.grow(ModBlocks.FLESH_GROWTH, 60, 10, 6, 3);
        c.grow(ModBlocks.LACQUER_GROWTH, 30, 16, 14, 2);
        return c;
    }

    /** Hidden. Somebody went to sleep among the flowers, and was let. */
    static Canvas bower(RandomSource r) {
        Canvas c = room(Looks.GARDEN, 11, 5, 11, r, NORTH);
        c.fill(0, -1, 0, 10, -1, 10, MOSS);
        for (int x = 0; x < 11; x++) for (int z = 0; z < 11; z++) {
            double d = Math.hypot(x - 5, z - 6);
            if (d > 4.6 && r.nextInt(3) > 0 && c.clear(x, z)) for (int y = 0; y < 1 + r.nextInt(5); y++) c.put(x, y, z, r.nextInt(3) == 0 ? BLOOM : LEAF);
            else if (d > 1.8 && c.clear(x, z) && r.nextInt(3) > 0) c.put(x, 0, z, (switch (r.nextInt(5)) { case 0 -> Blocks.TORCHFLOWER; case 1 -> Blocks.POPPY; case 2 -> Blocks.RED_TULIP; case 3 -> Blocks.PINK_PETALS; default -> Blocks.ALLIUM; }).defaultBlockState());
        }
        c.put(5, 0, 7, ModBlocks.FLESH_BLOCK);
        c.flat(ModBlocks.BODY_BAG, 5, 0, 5, NORTH);
        c.prop(ModBlocks.BONE_PILE, 6, 0, 6, NORTH);
        c.prop(ModBlocks.SUPPLY_CRATE, 3, 0, 6, EAST);
        c.prop(ModBlocks.SPECIMEN_CRATE, 7, 0, 7, WEST);
        c.put(5, 4, 6, Blocks.SPORE_BLOSSOM.defaultBlockState());
        for (int[] at : new int[][] {{2, 3}, {8, 3}, {3, 9}, {8, 8}}) if (c.free(at[0], 4, at[1])) c.put(at[0], 4, at[1], Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true));
        c.on(ModBlocks.FLUORESCENT_LIGHT, 5, 4, 3, AttachFace.CEILING, EAST);
        c.grow(ModBlocks.FLESH_GROWTH, 30, 5, 7, 1.4);
        return c;
    }
}
