package com.halcyon.repair;

import net.minecraft.util.RandomSource;

/** One panel that somebody has to get right. The server has the only real one; the players' screens show its state and say what they touch. */
abstract class Puzzle {
    enum Said { NOTHING, MOVED, WRONG }

    /** Everything that a screen has to know, laid out the way client/RepairScreen reads it. */
    abstract int[] state();
    /** Someone touched part of it. Called with anything a client may send. */
    abstract Said touch(int part, int value);
    /** A twentieth of a second with somebody in front of it. */
    Said tick() { return Said.NOTHING; }
    /** Whether tick changes what the screen shows without anybody touching it. */
    boolean lively() { return false; }
    abstract boolean solved();
    /** Touches that solve it from here, one after the other, for the checks: {part, value}. Null if it takes a feeling for it. */
    abstract int[] hint();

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
