package com.halcyon.facility;

import com.halcyon.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What Weavers do to a place. For any room or hallway that is finished otherwise: nothing in it is moved, and no way in and no middle is blocked. */
public final class Webs {
    private Webs() {}

    /** thick: 0 to 1, from a corner here and there to all of it. */
    static void dress(Canvas c, RandomSource r, float thick) {
        if (thick <= 0) return;
        for (int y = 0; y < c.h; y++) for (int z = 0; z < c.d; z++) for (int x = 0; x < c.w; x++) {
            if (!c.free(x, y, z)) continue;
            int edges = (x == 0 || x == c.w - 1 ? 1 : 0) + (z == 0 || z == c.d - 1 ? 1 : 0) + (y == c.h - 1 ? 1 : 0) + (y == 0 ? 1 : 0);
            float want = edges == 0 ? 0.05f : edges == 1 ? 0.16f : edges == 2 ? 0.55f : 0.95f; // corners first
            if (r.nextFloat() < want * thick * (y == 0 && edges == 1 ? 0.8f : 1)) sheet(c, r, x, y, z);
        }
        int floor = c.w * c.d;
        for (int i = 0, many = Math.round(thick * floor / 34f); i < many; i++) { // whoever was here
            int x = r.nextInt(c.w), z = r.nextInt(c.d), y = c.h - 2;
            boolean wall = x == 0 || z == 0 || x == c.w - 1 || z == c.d - 1;
            if (y < 2 && !(wall && y >= 0 && c.clear(x, z))) continue; // not where anybody would walk into their head
            clear(c, x, y, z);
            clear(c, x, y + 1, z);
            BlockState above = c.at(x, y + 2, z);
            if (above != null && !above.isAir()) c.tall(ModBlocks.COCOON, x, y, z, Direction.from2DDataValue(r.nextInt(4)));
        }
        for (int i = 0, many = Math.round(thick * floor / 42f); i < many; i++) { // and whoever is next
            int x = r.nextInt(c.w), z = r.nextInt(c.d);
            if (Math.min(Math.min(x, z), Math.min(c.w - 1 - x, c.d - 1 - z)) > 2) continue;
            clear(c, x, 0, z);
            BlockState under = c.at(x, -1, z);
            if (c.clear(x, z) && under != null && !under.isAir()) c.prop(ModBlocks.EGG_SAC, x, 0, z, Direction.from2DDataValue(r.nextInt(4)));
        }
    }

    /** Silk gives way to what hangs in it. */
    private static void clear(Canvas c, int x, int y, int z) {
        BlockState was = c.at(x, y, z);
        if (was != null && was.is(ModBlocks.SPIDER_SILK.get())) c.put(x, y, z, Canvas.AIR);
    }

    private static void sheet(Canvas c, RandomSource r, int x, int y, int z) {
        BlockState state = ModBlocks.SPIDER_SILK.get().defaultBlockState();
        boolean any = false;
        for (Direction side : Direction.values()) {
            BlockState next = c.at(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
            if (next == null || !next.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) || side == Direction.DOWN && r.nextInt(3) != 0) continue;
            state = state.setValue(MultifaceBlock.getFaceProperty(side), true);
            any = true;
        }
        if (any) c.put(x, y, z, state);
    }
}
