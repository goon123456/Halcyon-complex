package com.halcyon.item;

/** What somebody's own radio is doing, packed into one number for their screen. 0 is a radio that is off, or none. */
public final class RadioState {
    private RadioState() {}

    static int of(int channel, boolean sending, boolean receiving, int poor) {
        return channel | (sending ? 16 : 0) | (receiving ? 32 : 0) | poor << 6;
    }

    public static int channel(int state) {
        return state & 15;
    }

    public static boolean sending(int state) {
        return (state & 16) != 0;
    }

    public static boolean receiving(int state) {
        return (state & 32) != 0;
    }

    public static int poor(int state) {
        return state >> 6;
    }
}
