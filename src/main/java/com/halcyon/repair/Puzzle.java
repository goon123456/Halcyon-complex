package com.halcyon.repair;

import net.minecraft.util.RandomSource;

/** One panel that somebody has to get right. The server has the only real one; the players' games show its state and say what they touch. */
abstract class Puzzle {
    enum Said { NOTHING, MOVED, WRONG }

    /** Everything that has to be shown, laid out the way client/Machines reads it. */
    abstract int[] state();
    /** Someone touched part of it. Called with anything a client may send. */
    abstract Said touch(int part, int value);
    /** A twentieth of a second with somebody in front of it. */
    Said tick() { return Said.NOTHING; }
    abstract boolean solved();
    /** Touches that solve it from here, one after the other, for the checks: {part, value}. Null if it takes a feeling for it. */
    abstract int[] hint();

    /** Makes it right at once, for one that was put right before. */
    void finish() {
        for (int[] next; !solved() && (next = hint()) != null; ) touch(next[0], next[1]);
        for (int i = 0; i < 100 && !solved(); i++) tick();
    }

    /** level is 0 for the first ones people meet and 3 for the worst. */
    static Puzzle make(Repairs.Game game, int level, RandomSource random) {
        return switch (game) {
            case PIPES -> new Pipes(level, random);
            case PRESSURE -> new Pressure(level, random);
            case BREAKERS -> new Breakers(level, random);
            case SIGNAL -> new Signal(level, random);
        };
    }
}
