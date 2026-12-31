package com.halcyon.facility;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;

import com.halcyon.deco.Fan;
import com.halcyon.deco.Storage;
import com.halcyon.registry.ModBlocks;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * The small places above ground that lie on the way to a facility: what was sent to it, and what came from it and did not get far.
 * All of them are drawn as if it lay to the south, and turned to where it does. A cell with nothing in it is left as the land has it.
 * No writing: what tells the way is how things lie, the track that leads off (see RuinStructure), and the compass of whoever drove.
 */
public final class Ruins {
    public enum Kind {
        /** How wide and deep it is, how far it goes down, and how often it is the one. */
        TRUCK(13, 19, 0, 4), HOSPITAL(23, 19, 0, 3), SHAFT(13, 24, 14, 3), ROADBLOCK(19, 19, 0, 3), PIT(19, 19, 5, 2);

        final int w, d, deep, weight;
        Kind(int w, int d, int deep, int weight) { this.w = w; this.d = d; this.deep = deep; this.weight = weight; }

        static Kind any(RandomSource random) {
            int at = random.nextInt(java.util.Arrays.stream(values()).mapToInt(k -> k.weight).sum());
            for (Kind k : values()) if ((at -= k.weight) < 0) return k;
            return TRUCK;
        }
        String key() { return name().toLowerCase(Locale.ROOT); }
        static Kind of(String key) {
            for (Kind k : values()) if (k.key().equals(key)) return k;
            return null;
        }
    }

    /** In the data of a box: it holds the compass. RuinStructure makes one, because only there is it known where to. */
    static final String COMPASS = "HalcyonCompass";
    private static final int H = 9;
    private static final BlockState BARS = Blocks.IRON_BARS.defaultBlockState(), DIRT = Blocks.COARSE_DIRT.defaultBlockState();

    private final Canvas c;
    private final RandomSource r;
    /** 0 far from the facility, 1 beside it: how much of it has got here. */
    private final float near;

    private Ruins(Kind kind, RandomSource r, float near) {
        this.r = r;
        this.near = near;
        c = new Canvas(kind.w, H, kind.d, Math.max(2, kind.deep), r);
    }

    static Canvas draw(Kind kind, long seed, float near) {
        RandomSource r = RandomSource.create(seed);
        Ruins s = new Ruins(kind, r, near);
        switch (kind) {
            case TRUCK -> s.truck();
            case HOSPITAL -> s.hospital();
            case SHAFT -> s.shaft();
            case ROADBLOCK -> s.roadblock();
            case PIT -> s.pit();
        }
        s.c.join();
        return s.c;
    }

    // ---- helpers
    /** Everything above the ground there is cleared, so that things can stand. */
    private void clear(int x0, int z0, int x1, int z1, int high) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = 0; y <= high; y++) if (c.at(x, y, z) == null) c.put(x, y, z, Canvas.AIR);
    }

    /** Ground that was driven and walked on. It is dug into the land, and what is left out shows the land. */
    private void trodden(int x0, int z0, int x1, int z1, float much) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (r.nextFloat() < much) c.put(x, -1, z, r.nextInt(4) == 0 ? Blocks.GRAVEL.defaultBlockState() : DIRT);
    }

    private void box(Supplier<? extends Block> block, int x, int y, int z, Direction facing, String table) {
        if (block == ModBlocks.LOCKER) c.tall(block, x, y, z, facing);
        else c.prop(block, x, y, z, facing);
        if (!(c.at(x, y, z).getBlock() instanceof Storage)) return;
        CompoundTag t = c.data(x, y, z);
        t.putString("id", "halcyon:storage");
        t.putString("LootTable", "halcyon:annex/" + table);
        t.putLong("LootTableSeed", r.nextLong() | 1);
    }

    private void compass(int x, int y, int z) {
        CompoundTag t = c.data(x, y, z);
        t.remove("LootTable");
        t.remove("LootTableSeed");
        t.putBoolean(COMPASS, true);
    }

    private void splat(Supplier<? extends Block> growth, int x, int y, int z, Direction on) {
        if (c.free(x, y, z)) c.put(x, y, z, growth.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(on), true));
    }

    /** Blood on the ground, which the canvas does not know to be solid. */
    private void bleed(int tries, int x0, int z0, int x1, int z1) {
        for (int i = 0; i < tries; i++) splat(ModBlocks.BLOOD_SPLATTER, c.between(x0, x1), 0, c.between(z0, z1), Direction.DOWN);
    }

    private int more(int least, int most) {
        return Math.round(Mth.lerp(near, least, most));
    }

    private static BlockState log(Direction.Axis axis) {
        return Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    // ---- a truck that was getting away
    private interface Spot { int[] at(int s, int y, int l); }

    /** Four wide, five high and ten long: the cab from l = 0, the bed behind it, open at the end. */
    private void body(Spot spot, BlockState paint, BlockState cloth, boolean tipped) {
        BlockState glass = Blocks.BLACK_STAINED_GLASS.defaultBlockState(), tyre = Blocks.BLACK_CONCRETE.defaultBlockState(), floor = ModBlocks.PLATING.get().defaultBlockState(), rust = ModBlocks.RUSTED_PLATING.get().defaultBlockState();
        for (int l = 0; l < 10; l++) for (int s = 0; s < 4; s++) for (int y = 0; y < 5; y++) {
            boolean side = s == 0 || s == 3;
            BlockState b = null;
            if (y == 0) b = side ? l == 1 || l == 6 || l == 8 ? tyre : null : rust;
            else if (l == 0) b = y == 1 ? side ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState() : rust : y == 2 && !side ? null : null;
            else if (l < 4) b = y == 1 ? paint : y == 4 ? null : y == 3 && l == 1 ? null : l == 1 && y == 2 || l == 3 || y == 3 ? paint : side ? s == 0 && l == 2 ? null : glass : Canvas.AIR;
            else if (l > 4) b = y == 1 ? side ? paint : floor : y == 4 ? cloth : side ? cloth : Canvas.AIR;
            if (l == 1 && y == 2 && !side) b = glass;
            boolean gone = b == cloth && r.nextInt(tipped ? 5 : 7) == 0;
            int[] p = spot.at(s, y, l);
            c.put(p[0], p[1], p[2], b == null || gone ? Canvas.AIR : b);
        }
    }

    private void truck() {
        boolean tipped = r.nextBoolean(), burning = r.nextInt(3) > 0;
        BlockState paint = (r.nextBoolean() ? Blocks.GREEN_TERRACOTTA : Blocks.CYAN_TERRACOTTA).defaultBlockState(), cloth = (r.nextBoolean() ? Blocks.GRAY_WOOL : Blocks.LIGHT_GRAY_WOOL).defaultBlockState();
        clear(1, 1, 11, 18, 6);
        trodden(2, 12, 10, 18, .6f);
        for (int z = 13; z < 19; z++) for (int x : new int[] {4, 7}) c.put(x, -1, z, Blocks.MUD.defaultBlockState()); // it braked
        // what it ran into
        c.fill(5, 0, 1, 5, 2, 1, log(Direction.Axis.Y));
        c.fill(7, 0, 0, 11, 0, 0, log(Direction.Axis.X));
        if (tipped) {
            Spot on = (s, y, l) -> new int[] {3 + y, 3 - s, 2 + l}; // its wheels to the west, and what it carried on the grass
            body(on, paint, cloth, true);
            box(ModBlocks.SUPPLY_CRATE, 5, 1, 9, SOUTH, "ruin_truck");
            c.put(5, 0, 9, cloth);
            box(ModBlocks.SUPPLY_CRATE, 9, 0, 13, EAST, "ruin_truck");
            c.prop(ModBlocks.SPECIMEN_CRATE, 6, 0, 14, WEST);
            box(ModBlocks.SUPPLY_CRATE, 9, 0, 4, NORTH, "ruin_truck");
            compass(9, 0, 4);
        } else {
            Spot on = (s, y, l) -> new int[] {4 + s, y, 2 + l};
            body(on, paint, cloth, false);
            box(ModBlocks.SUPPLY_CRATE, 5, 2, 7, EAST, "ruin_truck");
            box(ModBlocks.SUPPLY_CRATE, 6, 2, 9, WEST, "ruin_truck");
            c.stair(Looks.named("annex_plating_stairs"), 5, 0, 12, NORTH); // the tailboard
            c.stair(Looks.named("annex_plating_stairs"), 6, 0, 12, NORTH);
            // whoever drove has not got out, and will not
            c.put(6, 2, 4, ModBlocks.FLESH_BLOCK);
            box(ModBlocks.SUPPLY_CRATE, 5, 2, 4, WEST, "ruin_truck");
            compass(5, 2, 4);
            c.put(4, 1, 4, paint);
            c.put(3, 0, 4, Looks.named("annex_plating_slab"));
        }
        if (burning) {
            c.put(5, tipped ? 0 : 2, 2, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, true)); // seen from a long way off
            if (tipped) c.put(5, 1, 2, Canvas.AIR);
        }
        for (int[] at : new int[][] {{9, 7}, {10, 10}, {8, 15}, {3, 14}, {2, 9}, {10, 16}}) if (r.nextInt(3) > 0) c.prop(r.nextBoolean() ? ModBlocks.CARDBOARD_BOXES : ModBlocks.WOODEN_PALLET, at[0], 0, at[1], Direction.from2DDataValue(r.nextInt(4)));
        c.growIn(ModBlocks.FLESH_GROWTH, more(24, 90), 3, 0, 3, 8, 4, 9);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 24, 2, 0, 3, 9, 3, 12);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 50, 2, 0, 4, 9, 3, 13);
        c.flat(ModBlocks.BODY_BAG, 10, 0, 13, NORTH);
        bleed(more(10, 40), 2, 12, 10, 18);
        c.prop(ModBlocks.GUT_PILE, 7, 0, 15, NORTH);
    }

    // ---- where they were brought first
    private void tent(int x0, int z0, boolean doorSouth) {
        BlockState cloth = Blocks.WHITE_WOOL.defaultBlockState(), old = Blocks.LIGHT_GRAY_WOOL.defaultBlockState();
        for (int z = 0; z < 10; z++) for (int x = 0; x < 9; x++) {
            int in = Math.min(x, 8 - x), top = 2 + Math.min(in, 3);
            boolean end = z == (doorSouth ? 0 : 9);
            for (int y = 0; y <= top; y++) {
                boolean skin = y == top || in == 0 || end;
                c.put(x0 + x, y, z0 + z, !skin || r.nextInt(y == top ? 14 : 11) == 0 ? Canvas.AIR : r.nextInt(3) == 0 ? old : cloth);
            }
            c.put(x0 + x, -1, z0 + z, r.nextInt(5) == 0 ? Blocks.PODZOL.defaultBlockState() : DIRT);
        }
        int open = doorSouth ? z0 + 9 : z0;
        for (int z : new int[] {z0, z0 + 9}) if (z == open) c.fill(x0 + 4, 0, z, x0 + 4, 4, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        for (int x : new int[] {1, 2, 6, 7}) for (int y = 0; y < 3; y++) if (r.nextInt(5) > 0 && c.free(x0 + x, y, open)) c.put(x0 + x, y, open, cloth);
        c.fill(x0 + 1, 4, z0 + 4, x0 + 7, 4, z0 + 4, Canvas.AIR);
        for (int x = 1; x < 8; x++) if (2 + Math.min(Math.min(x, 8 - x), 3) == 4) c.put(x0 + x, 4, z0 + 4, cloth);
    }

    private void hospital() {
        clear(0, 0, 22, 18, 7);
        trodden(2, 1, 20, 17, .35f);
        tent(1, 2, true);
        tent(13, 2, true);
        // the first is as it was left
        for (int z : new int[] {5, 8}) for (int x : new int[] {2, 8}) if (r.nextInt(4) > 0) c.flat(ModBlocks.GURNEY, x, 0, z, SOUTH); else c.flat(ModBlocks.BODY_BAG, x, 0, z, SOUTH);
        c.tall(ModBlocks.IV_STAND, 3, 0, 5, EAST);
        c.tall(ModBlocks.IV_STAND, 7, 0, 8, WEST);
        c.prop(ModBlocks.STEEL_TABLE, 4, 0, 3, SOUTH);
        c.prop(ModBlocks.STEEL_TABLE, 5, 0, 3, SOUTH);
        c.prop(ModBlocks.SURGICAL_TRAY, 4, 1, 3, SOUTH);
        c.prop(ModBlocks.LAB_GLASSWARE, 5, 1, 3, SOUTH);
        box(ModBlocks.SUPPLY_CRATE, 6, 0, 3, SOUTH, "ruin_medical");
        box(ModBlocks.FILING_CABINET, 3, 0, 3, SOUTH, "ruin_medical");
        // and in the second they were laid too close to each other
        for (int[] at : new int[][] {{17, 0, 4}, {18, 0, 4}, {17, 0, 5}, {17, 1, 4}, {18, 0, 5}, {16, 0, 5}, {17, 1, 5}, {18, 1, 5}, {17, 2, 4}}) c.put(at[0], at[1], at[2], ModBlocks.FLESH_BLOCK);
        c.put(17, 3, 4, Canvas.AIR);
        for (int x : new int[] {15, 19}) c.flat(ModBlocks.GURNEY, x, 0, 5, x == 15 ? NORTH : SOUTH);
        c.flat(ModBlocks.GURNEY, 17, 0, 7, SOUTH);
        c.tall(ModBlocks.HANGING_BODY_BAG, 16, 1, 7, SOUTH);
        c.prop(ModBlocks.GUT_PILE, 16, 0, 8, NORTH);
        box(ModBlocks.LOCKER, 14, 0, 9, EAST, "ruin_medical");
        c.growIn(ModBlocks.FLESH_GROWTH, more(60, 260), 14, 0, 3, 20, 4, 10);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 40, 14, 0, 3, 20, 2, 11);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 14, 2, 0, 3, 8, 2, 11);
        bleed(26, 2, 4, 8, 14);
        bleed(60, 14, 4, 20, 15);
        // laid out in a row, and the last of them has gone
        for (int x = 3; x <= 13; x += 2) c.flat(x < 13 ? ModBlocks.BODY_BAG : ModBlocks.GURNEY, x, 0, 15, NORTH);
        bleed(14, 12, 14, 15, 18);
        c.fill(11, 0, 13, 11, 4, 13, BARS); // a floodlight
        c.on(ModBlocks.BROKEN_LIGHT, 11, 5, 13, AttachFace.FLOOR, EAST);
        c.fill(11, 0, 1, 11, 1, 1, ModBlocks.STAINED_CONCRETE);
        c.sign(0, 11, 1, 0, NORTH);
        for (int[] at : new int[][] {{8, 14}, {15, 16}, {20, 14}, {2, 13}}) c.prop(r.nextBoolean() ? ModBlocks.TRASH_BAGS : ModBlocks.WARNING_CONE, at[0], 0, at[1], Direction.from2DDataValue(r.nextInt(4)));
        c.prop(ModBlocks.WASTE_DRUM, 11, 0, 8, NORTH);
        c.prop(ModBlocks.WASTE_DRUM, 11, 0, 9, NORTH);
    }

    // ---- where it breathes
    private void shaft() {
        int bottom = -12, m = 6, n = 6; // the middle of the shaft
        clear(1, 1, 11, 11, 7);
        trodden(1, 1, 11, 11, .4f);
        for (int x = 2; x <= 10; x++) for (int z = 2; z <= 10; z++) if (r.nextInt(12) > 0) c.put(x, -1, z, r.nextInt(3) == 0 ? ModBlocks.STAINED_CONCRETE : ModBlocks.CONCRETE);
        // the housing, burst open on the side one comes from
        for (int x = m - 2; x <= m + 2; x++) for (int z = n - 2; z <= n + 2; z++) for (int y = 0; y <= 4; y++) {
            boolean side = Math.abs(x - m) == 2 || Math.abs(z - n) == 2;
            if (!side && y < 4) continue;
            boolean broken = z < n && x > m - 2 && y > 0 && r.nextInt(4) > 0 || z == n - 2 && Math.abs(x - m) < 2 || r.nextInt(14) == 0 && y > 1;
            c.put(x, y, z, broken ? Canvas.AIR : y == 4 ? r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING.get().defaultBlockState() : ModBlocks.PLATING.get().defaultBlockState() : (y == 1 ? ModBlocks.HAZARD_CONCRETE : r.nextInt(3) == 0 ? ModBlocks.CONCRETE : ModBlocks.STAINED_CONCRETE).get().defaultBlockState());
        }
        c.put(m, 2, n + 2, ModBlocks.VENT_FAN.get().defaultBlockState().setValue(Fan.FACING, SOUTH));
        for (int[] at : new int[][] {{4, 2}, {8, 1}, {7, 2}, {9, 3}, {3, 3}}) if (r.nextInt(4) > 0) c.put(at[0], 0, at[1], r.nextBoolean() ? ModBlocks.STAINED_CONCRETE : Looks.named("stained_annex_concrete_slab"));
        c.sign(4, m + 1, 1, n + 3, SOUTH);
        // the way down
        for (int y = bottom + 3; y < 0; y++) for (int x = m - 2; x <= m + 2; x++) for (int z = n - 2; z <= n + 2; z++) {
            boolean side = Math.abs(x - m) == 2 || Math.abs(z - n) == 2;
            c.put(x, y, z, !side ? Canvas.AIR : r.nextInt(3) == 0 ? ModBlocks.CONCRETE.get().defaultBlockState() : ModBlocks.STAINED_CONCRETE.get().defaultBlockState());
        }
        // where it widened, before the roof came down
        for (int y = bottom - 1; y <= bottom + 3; y++) for (int x = m - 4; x <= m + 4; x++) for (int z = n - 4; z <= n + 5; z++) {
            boolean side = Math.abs(x - m) == 4 || z == n - 4 || z == n + 5, shaft = Math.abs(x - m) < 2 && Math.abs(z - n) < 2;
            if (y == bottom - 1) c.put(x, y, z, r.nextInt(3) == 0 ? ModBlocks.RUSTED_PLATING : ModBlocks.PLATING);
            else if (side || y == bottom + 3 && !shaft) c.put(x, y, z, r.nextInt(3) == 0 ? ModBlocks.CONCRETE : ModBlocks.STAINED_CONCRETE);
            else c.put(x, y, z, Canvas.AIR);
        }
        for (int x = m - 3; x <= m - 1; x++) for (int z = n - 3; z <= n + 4; z++) for (int y = 0; y < 3 - (x - m + 3) - r.nextInt(2); y++) c.put(x, bottom + y, z, (r.nextInt(3) == 0 ? Blocks.COBBLESTONE : r.nextBoolean() ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE).defaultBlockState());
        c.fill(m + 2, bottom, n - 1, m + 2, 2, n - 1, ModBlocks.CONCRETE); // the ladder needs a wall all the way, and to be the first thing one steps onto
        c.fill(m + 1, bottom, n - 1, m + 1, 2, n - 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, WEST));
        box(ModBlocks.SUPPLY_CRATE, m + 3, bottom, n - 3, WEST, "ruin_shaft");
        c.flat(ModBlocks.BODY_BAG, m + 2, bottom, n - 3, WEST);
        c.on(ModBlocks.BROKEN_LIGHT, m, bottom + 2, n + 3, AttachFace.CEILING, EAST);
        // and one duct that still leads on, towards it, for as long as it was not crushed
        for (int z = n + 5; z <= n + 13; z++) c.put(m + 2, bottom, z, r.nextInt(3) == 0 ? ModBlocks.RUSTED_VENT_DUCT : ModBlocks.VENT_DUCT);
        c.on(ModBlocks.BROKEN_VENT_COVER, m + 2, bottom, n + 4, AttachFace.WALL, NORTH);
        for (int x = m; x <= m + 4; x++) for (int z = n + 14; z <= n + 17; z++) for (int y = bottom - 1; y <= bottom + 2; y++) {
            boolean side = x == m || x == m + 4 || z == n + 14 || z == n + 17 || y == bottom - 1 || y == bottom + 2;
            if (z == n + 14 && x == m + 2 && y == bottom) c.put(x, y, z, ModBlocks.RUSTED_VENT_DUCT);
            else c.put(x, y, z, side ? (r.nextInt(4) == 0 ? ModBlocks.FLESH_BLOCK : ModBlocks.STAINED_CONCRETE).get().defaultBlockState() : Canvas.AIR);
        }
        box(ModBlocks.SPECIMEN_CRATE, m + 1, bottom, n + 16, EAST, "ruin_shaft");
        c.prop(ModBlocks.BONE_PILE, m + 3, bottom, n + 16, NORTH);
        c.growIn(ModBlocks.FLESH_GROWTH, 40, m + 1, bottom, n + 15, m + 3, bottom + 1, n + 16);
        c.growIn(ModBlocks.FLESH_GROWTH, more(60, 200), m - 3, bottom, n - 3, m + 3, bottom + 2, n + 4);
        c.growIn(ModBlocks.LACQUER_GROWTH, more(30, 120), m - 1, bottom, n - 1, m + 1, 3, n + 1);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 20, m - 1, -6, n - 1, m + 1, 3, n + 1);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 30, m - 3, bottom, n - 3, m + 3, bottom + 1, n + 4);
        bleed(8, m - 1, 1, m + 1, n - 2);
    }

    // ---- as far as anyone was let through
    private void roadblock() {
        clear(1, 0, 17, 18, 7);
        for (int x = 5; x <= 11; x++) for (int z = 0; z < 19; z++) {
            int k = r.nextInt(9);
            if (k == 0 || (x == 5 || x == 11) && r.nextBoolean() || (z < 2 || z > 16) && r.nextBoolean()) continue; // the land is taking it back
            c.put(x, -1, z, x == 8 && z % 5 < 2 ? Blocks.YELLOW_TERRACOTTA.defaultBlockState() : k < 3 ? Blocks.GRAVEL.defaultBlockState() : k == 3 ? Blocks.TUFF.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState());
        }
        // two rows of barriers. What broke through them came from the south
        for (int x = 3; x <= 13; x++) if (x < 7 || x > 9) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 10, NORTH);
        for (int x : new int[] {4, 5, 11, 12}) c.prop(ModBlocks.CONCRETE_BARRIER, x, 0, 5, NORTH);
        for (int[] at : new int[][] {{7, 8}, {9, 7}, {8, 4}}) c.prop(ModBlocks.CONCRETE_BARRIER, at[0], 0, at[1], r.nextBoolean() ? EAST : NORTH);
        for (int[] at : new int[][] {{6, 12}, {10, 13}, {7, 2}, {10, 3}}) c.prop(ModBlocks.WARNING_CONE, at[0], 0, at[1], NORTH);
        // the booth
        int x0 = 13, z0 = 12;
        for (int x = x0 - 1; x <= x0 + 3; x++) for (int z = z0 - 1; z <= z0 + 4; z++) for (int y = -1; y <= 3; y++) {
            boolean side = x == x0 - 1 || x == x0 + 3 || z == z0 - 1 || z == z0 + 4;
            c.put(x, y, z, y == -1 || y == 3 ? r.nextInt(16) == 0 && y == 3 ? Canvas.AIR : ModBlocks.PLATING.get().defaultBlockState() : !side ? Canvas.AIR : y == 1 && (z > z0 && z < z0 + 3 || x > x0 - 1 && x < x0 + 3 && z < z0) ? r.nextInt(3) == 0 ? Blocks.GLASS_PANE.defaultBlockState() : Canvas.AIR
                    : r.nextInt(4) == 0 ? ModBlocks.STAINED_CONCRETE.get().defaultBlockState() : ModBlocks.CONCRETE.get().defaultBlockState());
        }
        for (int y = 0; y < 2; y++) c.put(x0 - 1, y, z0 + 3, Canvas.AIR);
        box(ModBlocks.LOCKER, x0 + 2, 0, z0 + 3, WEST, "guard");
        box(ModBlocks.FILING_CABINET, x0 + 2, 0, z0, WEST, "ruin_truck");
        if (r.nextInt(3) == 0) compass(x0 + 2, 0, z0);
        c.prop(ModBlocks.STEEL_TABLE, x0, 0, z0, NORTH);
        c.prop(ModBlocks.LAB_MONITOR, x0, 1, z0, SOUTH);
        c.stair(Looks.named("annex_plating_stairs"), x0, 0, z0 + 1, SOUTH);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 30, x0, 0, z0, x0 + 2, 2, z0 + 3);
        c.growIn(ModBlocks.BLOODY_HANDPRINTS, 20, x0 - 2, 0, z0 - 2, x0 + 2, 2, z0 + 4);
        // signs for those who came this way
        for (int x : new int[] {3, 13}) {
            c.fill(x, 0, 2, x, 2, 2, ModBlocks.STAINED_CONCRETE);
            c.sign(x == 3 ? 1 : 4, x, 2, 1, NORTH);
        }
        c.fill(3, 0, 13, 3, 5, 13, BARS);
        c.put(3, 5, 13, ModBlocks.PLATING);
        c.on(ModBlocks.BROKEN_LIGHT, 3, 5, 12, AttachFace.WALL, NORTH);
        box(ModBlocks.SUPPLY_CRATE, 2, 0, 9, EAST, "guard");
        // the one thing they did stop, or it stopped by itself to eat
        for (int[] at : new int[][] {{8, 0, 9}, {8, 0, 10}, {7, 0, 10}, {8, 1, 10}}) c.put(at[0], at[1], at[2], ModBlocks.FLESH_BLOCK);
        c.prop(ModBlocks.GUT_PILE, 9, 0, 9, NORTH);
        c.prop(ModBlocks.BONE_PILE, 7, 0, 11, WEST);
        c.flat(ModBlocks.BODY_BAG, 4, 0, 7, NORTH);
        if (near > .4f) c.flat(ModBlocks.BODY_BAG, 5, 0, 7, NORTH);
        c.growIn(ModBlocks.FLESH_GROWTH, more(20, 90), 5, 0, 7, 11, 2, 12);
        for (int z = 10; z < 19; z++) for (int x = 7; x <= 9; x++) if (r.nextInt(3) > 0) splat(ModBlocks.BLOOD_SPLATTER, x, 0, z, Direction.DOWN); // it was dragged here, or dragged itself
    }

    // ---- and where they put what was left
    private void pit() {
        int m = 9;
        clear(1, 1, 17, 17, 6);
        for (int x = 1; x < 18; x++) for (int z = 1; z < 18; z++) {
            double far = Math.hypot(x - m, z - m) + r.nextDouble() * .7;
            int down = far < 4.6 ? 3 : far < 5.6 ? 2 : far < 6.6 ? 1 : 0; // steps, or nobody would get out
            if (far > 8.4) continue;
            for (int y = -down; y < 0; y++) c.put(x, y, z, Canvas.AIR);
            int k = r.nextInt(6);
            c.put(x, -down - 1, z, down == 0 ? k < 4 ? DIRT : k == 4 ? Blocks.GRAVEL.defaultBlockState() : Blocks.GRAY_CONCRETE_POWDER.defaultBlockState() : down < 3 ? k < 3 ? DIRT : Blocks.BLACK_CONCRETE_POWDER.defaultBlockState()
                    : k < 2 ? Blocks.COAL_BLOCK.defaultBlockState() : k < 4 ? Blocks.BLACK_CONCRETE_POWDER.defaultBlockState() : k == 4 ? Blocks.BONE_BLOCK.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
            c.put(x, -down - 2, z, Blocks.DIRT.defaultBlockState());
        }
        // it did not burn. It grew together
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 4; y++) if (Math.hypot(x, z) + y * .75 + r.nextDouble() * .5 < 2.7) c.put(m + x, y - 3, m + z, r.nextInt(7) == 0 ? Blocks.BONE_BLOCK.defaultBlockState() : ModBlocks.FLESH_BLOCK.get().defaultBlockState());
        // an arm of it, over the rim and on towards where it came from
        for (int i = 0; i < 8; i++) {
            int z = m + 2 + i, x = m + (i > 3 ? 1 : 0), y = i < 3 ? -3 + i / 2 : i < 4 ? -2 : i < 5 ? -1 : 0;
            if (c.at(x, y, z) != null) c.put(x, y, z, ModBlocks.FLESH_BLOCK);
        }
        box(ModBlocks.SPECIMEN_CRATE, m - 3, -3, m, WEST, "ruin_shaft");
        for (int[] at : new int[][] {{m + 3, m - 2}, {m - 2, m - 3}, {m - 2, m + 3}, {m + 3, m + 1}}) if (r.nextInt(5) > 0) c.flat(ModBlocks.BODY_BAG, at[0], -3, at[1], EAST);
        for (int i = 0; i < 7; i++) c.prop(r.nextInt(3) == 0 ? ModBlocks.GUT_PILE : ModBlocks.BONE_PILE, c.between(m - 4, m + 4), -3, c.between(m - 4, m + 4), Direction.from2DDataValue(r.nextInt(4)));
        c.put(m - 1, -3, m - 4, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, true));
        // what they had brought to burn it with
        box(ModBlocks.SUPPLY_CRATE, 2, 0, 5, EAST, "ruin_truck");
        c.prop(ModBlocks.WASTE_DRUM, 2, 0, 7, NORTH);
        c.prop(ModBlocks.WASTE_DRUM, 3, 0, 4, NORTH);
        c.tall(ModBlocks.GAS_CYLINDERS, 2, 0, 8, EAST);
        c.flat(ModBlocks.GURNEY, 15, 0, 5, SOUTH);
        c.flat(ModBlocks.BODY_BAG, 16, 0, 8, NORTH);
        c.growIn(ModBlocks.FLESH_GROWTH, more(120, 320), 3, -3, 3, 15, 1, 17);
        c.growIn(ModBlocks.BLOOD_SPLATTER, 80, 3, -3, 3, 15, 0, 15);
    }

    // ---- check
    /** For commands: draws that many of each, and says what is wrong with them. */
    public static int test(int many) {
        int wrong = 0;
        for (Kind kind : Kind.values()) {
            int boxes = 0;
            for (int i = 0; i < many; i++) {
                Canvas c = draw(kind, i * 7919L + kind.ordinal(), i / (float) many);
                int here = 0;
                for (int y = -c.deep; y <= c.h; y++) for (int z = 0; z < c.d; z++) for (int x = 0; x < c.w; x++) {
                    BlockState s = c.at(x, y, z);
                    if (s == null || !(s.getBlock() instanceof Storage store) || store.newBlockEntity(BlockPos.ZERO, s) == null || !c.data.containsKey(new BlockPos(x, y, z))) continue;
                    here++;
                    boolean any = false; // from some side one can get at it
                    for (Direction side : Direction.values()) {
                        BlockState o = c.at(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
                        any |= side != Direction.DOWN && (o == null ? y >= 0 : o.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty());
                    }
                    if (!any || c.at(x, y + 1, z) != null && c.at(x, y + 1, z).isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !any) { wrong++; com.halcyon.Halcyon.LOGGER.info("RUIN {} {}: nobody gets at the box at {} {} {}", kind.key(), i, x, y, z); }
                }
                for (BlockPos at : c.data.keySet()) if (!(c.at(at.getX(), at.getY(), at.getZ()).getBlock() instanceof Storage)) { wrong++; com.halcyon.Halcyon.LOGGER.info("RUIN {} {}: the box at {} is gone", kind.key(), i, at.toShortString()); }
                if (here < 2) { wrong++; com.halcyon.Halcyon.LOGGER.info("RUIN {} {}: only {} boxes", kind.key(), i, here); }
                boxes += here;
            }
            com.halcyon.Halcyon.LOGGER.info("RUIN {}: {} drawn, {} boxes each", kind.key(), many, boxes / (float) many);
        }
        com.halcyon.Halcyon.LOGGER.info("RUIN {} things wrong", wrong);
        return wrong;
    }
}
