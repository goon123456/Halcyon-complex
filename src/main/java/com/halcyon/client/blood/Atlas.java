package com.halcyon.client.blood;

import net.minecraft.util.RandomSource;

/** Where each shape sits in blood.png, in pixels. The layout is made by art/blood/bake.py. */
record Atlas(int x, int y, int w, int h) {
    private static final float SIZE = 2048;

    static Atlas splat(RandomSource r) { return new Atlas(r.nextInt(4) * 512, 0, 512, 512); }
    /** Travelled toward +u. */
    static Atlas fan(RandomSource r) { return new Atlas(r.nextInt(2) * 512, 512, 512, 512); }
    static Atlas spatter(RandomSource r) { return new Atlas(1024 + r.nextInt(2) * 512, 512, 512, 512); }
    static Atlas pool(RandomSource r) { return new Atlas(r.nextInt(2) * 512, 1024, 512, 512); }
    /** Runs toward +v. */
    static Atlas run(RandomSource r) { return new Atlas(1024 + r.nextInt(4) * 128, 1024, 128, 512); }
    static Atlas wound(RandomSource r) { return new Atlas(1536 + r.nextInt(2) * 256, 1024 + r.nextInt(2) * 256, 256, 256); }
    static Atlas drop(RandomSource r) { return new Atlas(r.nextInt(4) * 128, 1536 + r.nextInt(2) * 128, 128, 128); }
    /** Travelled toward +u. */
    static Atlas streak(RandomSource r) { return new Atlas(r.nextInt(4) * 128, 1792 + r.nextInt(2) * 128, 128, 128); }
    static Atlas print(boolean left, boolean paw) { return new Atlas(left ? 768 : 512, paw ? 1792 : 1536, 256, 256); }
    static Atlas strand(RandomSource r) { return new Atlas(1024 + r.nextInt(2) * 256, 1536 + r.nextInt(2) * 256, 256, 256); }
    static Atlas mist(RandomSource r) { return new Atlas(1536 + r.nextInt(2) * 256, 1536 + r.nextInt(2) * 256, 256, 256); }

    /** From -1..1 across the shape to texture coordinates, a pixel in from the edge. */
    float u(float a) { return (x + 1 + (a * 0.5f + 0.5f) * (w - 2)) / SIZE; }
    float v(float b) { return (y + 1 + (b * 0.5f + 0.5f) * (h - 2)) / SIZE; }
}
