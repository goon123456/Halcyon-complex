package com.halcyon.client;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.SectionPos;

/** Which parts of the world have become different, so that what is made out of them is made again then and not all the time. */
public final class Changes {
    private static final LongOpenHashSet fresh = new LongOpenHashSet();
    /** Goes up with every block that changes and every part of the world that comes or goes, but not with the light. */
    private static int blocks;

    private Changes() {}

    /** A block, or the light, in one section. Light and shapes reach over its edges. */
    public static void on(int x, int y, int z, boolean block) {
        if (block) blocks++;
        if (fresh.size() > 20000) fresh.clear(); // nobody is reading: everything is looked at again now and then anyway
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) fresh.add(SectionPos.asLong(x + i, y + j, z + k));
    }

    static int blocks() { return blocks; }

    /** Whether something is different there since it was last asked. */
    static boolean take(long section) { return fresh.remove(section); }

    static void clear() { fresh.clear(); }
}
