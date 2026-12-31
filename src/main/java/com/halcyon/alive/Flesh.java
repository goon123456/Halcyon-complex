package com.halcyon.alive;

import com.halcyon.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Where the building is alive. Nothing of it is in the world: the walls are what they always were, and a skin lies over them wherever this says so.
 * The server asks it what was shot and the client what to draw, and both get the same answer from nothing but the place and the floor.
 * Blocks of flesh are alive on any floor, and above ground too.
 */
public final class Flesh {
    /** From how much on it is there at all. The picture frays that edge, see living.fsh. */
    public static final float THERE = 0.5f;
    private static final TagKey<Block> PART = TagKey.create(Registries.BLOCK, com.halcyon.Halcyon.id("annex_walls"));

    /**
     * What it is like on one floor. No two are the same.
     * @param amount  how much of the walls it has, 0 to 1
     * @param up      how much it likes ceilings, and side walls, and down floors
     * @param size    how large its patches are, in blocks
     * @param seconds how long one breath takes
     * @param bulge   how far it stands out, 1 is a hand's breadth
     * @param veins   how much its veins stand out
     */
    public record Kind(float amount, float up, float side, float down, float size, float r, float g, float b, float seconds, float bulge, float veins) {}

    private static Kind k(double amount, double up, double side, double down, double size, double r, double g, double b, double seconds, double bulge, double veins) {
        return new Kind((float) amount, (float) up, (float) side, (float) down, (float) size, (float) r, (float) g, (float) b, (float) seconds, (float) bulge, (float) veins);
    }

    private static final Kind PLAIN = k(0, 0, 0, 0, 3, 1, 1, 1, 6, 1, .6);
    /** From the top floor down. The first three have none. */
    private static final Kind[] KINDS = {
        PLAIN, PLAIN, PLAIN,
        k(.10, .06, 0, -.10, 2.0, .95, .80, .78, 9, .5, .3),        // The maze: a stain or two under the ceiling
        k(.14, -.10, .08, -.04, 2.2, 1.05, 1.00, .95, 8, .6, .9),    // Infirmary: pale, and all veins
        k(.18, .12, -.02, -.12, 2.4, .92, .95, .85, 8, .6, .5),     // Laboratories: down out of the ceiling
        k(.22, -.12, .02, .10, 2.6, .80, 1.05, .90, 7.5, .7, .6),   // Specimen halls: up out of the drains
        k(.26, 0, .06, -.14, 1.6, .95, 1.02, .64, 9, .5, .2),       // Archive: thin and yellow, like old skin
        k(.30, -.06, .06, .02, 3.0, 1.18, .74, .70, 6.5, .9, .8),   // Surgery: raw
        k(.34, .06, .04, -.10, 3.2, .86, .82, 1.02, 7, 1, 1),       // Containment: bruised
        k(.36, .02, -.04, .06, 2.0, .98, .84, .80, 6.5, .8, .5),    // Intake
        k(.40, .10, 0, -.08, 2.8, .78, .70, .72, 8, 1, .4),         // Cell block: dark, and slow
        k(.44, -.04, .10, -.06, 1.8, 1.10, .86, .92, 5, 1.1, .7),   // The trials: quick, as if afraid
        k(.46, .02, .02, .02, 3.4, .74, .80, .84, 14, .7, .9),      // Morgue: cold, and hardly breathing
        k(.50, -.10, 0, .12, 2.4, 1.02, .76, .58, 4.5, .9, .4),     // Kennels: panting
        k(.52, .04, .06, -.08, 2.2, .90, .90, .70, 6, 1.1, .8),     // Pump station
        k(.50, .08, .02, .04, 3.6, .84, .98, 1.02, 10, 1, .7),      // Waterworks: washed out
        k(.56, 0, .08, -.10, 2.6, 1.08, .70, .60, 5.5, 1.1, 1),     // Turbine hall
        k(.58, .10, .02, -.12, 3.0, 1.20, .62, .44, 5, 1, .5),      // Foundry: scalded
        k(.62, .02, .04, 0, 3.4, .78, .86, .98, 9, 1.2, .9),        // Coolant plant
        k(.66, .06, 0, .06, 4.2, .92, .72, .62, 7, 1.3, .6),        // Excavation: great slabs of it
        k(.66, .12, -.04, -.06, 1.7, 1.00, 1.10, 1.04, 6, .9, .3),   // The webs: white and stringy
        k(.76, 0, .04, .02, 3.0, 1.22, .84, .80, 5, 1.4, .9),       // Nursery: swollen
        k(.86, .04, .04, .04, 4.0, .88, .66, .62, 7, 1.5, .8),      // Deep cavern
        k(.96, .04, .04, .04, 4.4, 1.08, .64, .60, 4, 1.6, 1),      // Core: awake
    };

    public static Kind kind(int floor) {
        return floor < 0 || floor >= KINDS.length ? PLAIN : KINDS[floor];
    }

    public final int floor;
    public final Kind kind;
    /** Rooms that it keeps out of. */
    private final List<BoundingBox> calm;

    public Flesh(int floor, List<BoundingBox> calm) {
        this.floor = floor;
        this.calm = calm;
        kind = kind(floor);
    }

    // ---- where
    private static float at(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 29) * 0x94D049BB133111EBL;
        return (h >>> 40) / (float) (1 << 24);
    }

    private static float noise(double x, double y, double z) {
        int i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        float u = (float) Mth.smoothstep(x - i), v = (float) Mth.smoothstep(y - j), w = (float) Mth.smoothstep(z - k);
        return Mth.lerp(w, Mth.lerp(v, Mth.lerp(u, at(i, j, k), at(i + 1, j, k)), Mth.lerp(u, at(i, j + 1, k), at(i + 1, j + 1, k))),
                Mth.lerp(v, Mth.lerp(u, at(i, j, k + 1), at(i + 1, j, k + 1)), Mth.lerp(u, at(i, j + 1, k + 1), at(i + 1, j + 1, k + 1))));
    }

    /** How much of it there is by itself at a corner of the blocks, for a face that looks that way. Blocks of flesh are not asked about. */
    public float cover(int x, int y, int z, Direction out) {
        if (kind.amount <= 0) return 0;
        double s = 1 / kind.size;
        float n = noise(x * s + floor * 19, y * s, z * s) * 0.62f + noise(x * s * 2.3 + 7, y * s * 2.3 + floor * 11, z * s * 2.3) * 0.38f; // mostly between 0.2 and 0.8
        float wide = noise(x * 0.055 + 31, floor * 5, z * 0.055); // whole parts of a floor have more of it than others
        float likes = out == Direction.DOWN ? kind.up : out == Direction.UP ? kind.down : kind.side;
        float c = THERE + (n + likes + (wide - 0.5f) * 0.42f - (0.87f - 0.52f * kind.amount - 0.2f * kind.amount * kind.amount * kind.amount)) * 2.6f;
        for (BoundingBox box : calm) {
            double dx = Math.max(Math.max(box.minX() - x, x - box.maxX() - 1), 0), dz = Math.max(Math.max(box.minZ() - z, z - box.maxZ() - 1), 0);
            c -= Math.max(0, 1.6f - (float) Math.sqrt(dx * dx + dz * dz) * 0.4f);
        }
        return Mth.clamp(c, 0, 1);
    }

    /** The same, with what the blocks round that corner add to it. The map keeps what blocks of flesh were found, by corner. */
    public float corner(BlockGetter level, int x, int y, int z, Direction out, @Nullable Long2FloatOpenHashMap known) {
        long key = BlockPos.asLong(x, y, z);
        float own = known == null ? -1 : known.getOrDefault(key, -1);
        if (own < 0) {
            own = 0;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < 8 && own == 0; i++) if (level.getBlockState(pos.set(x - (i & 1), y - (i >> 1 & 1), z - (i >> 2))).is(ModBlocks.FLESH_BLOCK)) own = 1;
            if (known != null) known.put(key, own);
        }
        return own > 0 ? 1 : cover(x, y, z, out);
    }

    /** Whether it lies on blocks of that kind at all. */
    public static boolean holds(BlockState state) { return state.is(PART); }

    /** Whether it can lie on this side of a block. */
    public static boolean carries(BlockGetter level, BlockPos pos, BlockState state, Direction out) {
        if (state.isAir() || !state.is(PART) || !state.isSolidRender(level, pos)) return false;
        BlockPos front = pos.relative(out);
        return !level.getBlockState(front).isSolidRender(level, front);
    }

    /** Whether it is there, at a point on a side of a block. */
    public boolean lives(BlockGetter level, BlockPos pos, Direction out, net.minecraft.world.phys.Vec3 at) {
        if (!carries(level, pos, level.getBlockState(pos), out)) return false;
        Direction.Axis n = out.getAxis();
        double u = n == Direction.Axis.X ? at.y - pos.getY() : at.x - pos.getX(), v = n == Direction.Axis.Z ? at.y - pos.getY() : at.z - pos.getZ();
        u = Mth.clamp(u, 0, 1);
        v = Mth.clamp(v, 0, 1);
        float sum = 0;
        for (int i = 0; i < 4; i++) {
            int a = i & 1, b = i >> 1, off = out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            int x = pos.getX() + (n == Direction.Axis.X ? off : a), y = pos.getY() + (n == Direction.Axis.Y ? off : n == Direction.Axis.X ? a : b), z = pos.getZ() + (n == Direction.Axis.Z ? off : b);
            sum += corner(level, x, y, z, out, null) * (float) ((a == 1 ? u : 1 - u) * (b == 1 ? v : 1 - v));
        }
        return sum > THERE;
    }

    /** Where in a breath the whole floor is, 0 to 1. Everybody sees the same one. */
    public double breath(double gameTime) {
        double t = gameTime / (kind.seconds * 20);
        return t - Math.floor(t);
    }
}
