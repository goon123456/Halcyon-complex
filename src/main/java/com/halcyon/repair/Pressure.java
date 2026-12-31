package com.halcyon.repair;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Hold the wheel to let steam in and let go of it to lose some again, and keep the needle in the band until the line has filled. Too much, and it blows off:
 * half of it is gone, whoever stands there is scalded, and the band gets a little wider, so that nobody is stuck here.
 * State, in thousandths: the needle, the band's two ends, how full it is; then whether the wheel is held, and how often it has blown.
 */
final class Pressure extends Puzzle {
    private static final float[] WIDE = {.26f, .22f, .19f, .165f}, DRIFT = {.0008f, .0014f, .0020f, .0026f};
    private static final int[] LONG = {70, 90, 110, 130};
    private static final float RED = .9f;
    private final RandomSource random;
    private final float drift;
    private final int needed;
    private float needle = .05f, speed, middle = .5f, aim = .5f, wide, full;
    private int hot, blown;
    boolean held;

    Pressure(int level, RandomSource r) {
        random = r;
        wide = WIDE[level];
        drift = DRIFT[level];
        needed = LONG[level];
        middle = aim = .4f + r.nextFloat() * .25f;
    }

    @Override int[] state() {
        return new int[] {Math.round(needle * 1000), Math.round((middle - wide / 2) * 1000), Math.round((middle + wide / 2) * 1000), Math.round(full * 1000), held ? 1 : 0, blown};
    }

    @Override Said touch(int part, int value) { return Said.NOTHING; } // Repairs keeps who holds the wheel

    @Override Said tick() {
        speed = (speed + (held ? .0013f : -.0012f)) * .92f;
        needle += speed;
        if (needle < 0) { needle = 0; speed = 0; }
        if (Math.abs(aim - middle) < .01f) aim = wide / 2 + .12f + random.nextFloat() * (RED - .04f - wide - .12f);
        middle += Mth.clamp(aim - middle, -drift, drift);
        if (Math.abs(needle - middle) <= wide / 2) full = Math.min(1, full + 1f / needed);
        else full = Math.max(0, full - .25f / needed);
        hot = needle > RED ? hot + 1 : 0;
        if (needle < 1 && hot < 12) return Said.NOTHING;
        needle = .3f;
        speed = -.01f;
        hot = 0;
        blown++;
        full /= 2;
        wide = Math.min(.34f, wide + .03f);
        return Said.WRONG;
    }

    @Override boolean solved() { return full >= 1; }
    @Override void finish() { full = 1; needle = middle; held = false; }
    @Override int[] hint() { return null; }
}
