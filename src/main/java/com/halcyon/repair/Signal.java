package com.halcyon.repair;

import net.minecraft.util.RandomSource;

/**
 * Turn the dials until one trace lies on the other, and leave it there for a second. The dials are how often it swings, how far, and, later on, where it starts.
 * State: how many dials, where each one is, where each one should be, both 0 to 100, and how far it has locked on, in hundredths.
 */
final class Signal extends Puzzle {
    static final int DIALS = 3, LOCK = 25;
    private static final int[] CLOSE = {7, 6, 6, 5};
    private final int[] at = new int[DIALS], want = new int[DIALS];
    private final int dials, close;
    private int locked;

    Signal(int level, RandomSource r) {
        dials = level == 0 ? 2 : 3;
        close = CLOSE[level];
        for (int i = 0; i < DIALS; i++) {
            want[i] = 12 + r.nextInt(77);
            do at[i] = r.nextInt(101); while (Math.abs(at[i] - want[i]) < 25);
            if (i >= dials) at[i] = want[i];
        }
    }

    private boolean close() {
        for (int i = 0; i < dials; i++) if (Math.abs(at[i] - want[i]) > close) return false;
        return true;
    }

    @Override int[] state() {
        return new int[] {dials, at[0], at[1], at[2], want[0], want[1], want[2], locked * 100 / LOCK};
    }

    @Override Said touch(int part, int value) {
        if (part < 0 || part >= dials || value < 0 || value > 100 || at[part] == value) return Said.NOTHING;
        at[part] = value;
        return Said.MOVED;
    }

    @Override Said tick() {
        locked = close() ? locked + 1 : Math.max(0, locked - 3);
        return Said.NOTHING;
    }

    @Override boolean lively() { return true; }
    @Override boolean solved() { return locked >= LOCK; }

    @Override int[] hint() {
        for (int i = 0; i < dials; i++) if (Math.abs(at[i] - want[i]) > 1) return new int[] {i, want[i]};
        return null;
    }
}
