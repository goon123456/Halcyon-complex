package com.halcyon.repair;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * Switch on the ones that together take exactly the load that is wanted. Go over it and the main one trips, and all of them are off again.
 * State: how many, the load wanted, the load there is, which are on (a bit each), and what each one takes.
 */
final class Breakers extends Puzzle {
    private static final int[] MANY = {5, 6, 7, 8}, USED = {2, 3, 3, 4};
    private final int[] amps;
    private final int wanted, answer;
    private int on;

    Breakers(int level, RandomSource r) {
        List<Integer> sizes = new ArrayList<>();
        for (int a = 1; a <= (level < 2 ? 9 : 15); a++) sizes.add(a * 5);
        amps = new int[MANY[level]];
        for (int i = 0; i < amps.length; i++) amps[i] = sizes.remove(r.nextInt(sizes.size()));
        int bits = 0, load = 0;
        while (Integer.bitCount(bits) < USED[level]) bits |= 1 << r.nextInt(amps.length);
        for (int i = 0; i < amps.length; i++) load += (bits >> i & 1) * amps[i];
        answer = bits;
        wanted = load;
    }

    private int load() {
        int load = 0;
        for (int i = 0; i < amps.length; i++) load += (on >> i & 1) * amps[i];
        return load;
    }

    @Override int[] state() {
        int[] s = new int[4 + amps.length];
        s[0] = amps.length; s[1] = wanted; s[2] = load(); s[3] = on;
        System.arraycopy(amps, 0, s, 4, amps.length);
        return s;
    }

    @Override Said touch(int part, int value) {
        if (part < 0 || part >= amps.length) return Said.NOTHING;
        on ^= 1 << part;
        if (load() <= wanted) return Said.MOVED;
        on = 0;
        return Said.WRONG;
    }

    @Override boolean solved() { return load() == wanted; }

    @Override int[] hint() {
        int wrong = on & ~answer, left = answer & ~on;
        return wrong != 0 ? new int[] {Integer.numberOfTrailingZeros(wrong), 0} : left != 0 ? new int[] {Integer.numberOfTrailingZeros(left), 0} : null;
    }
}
