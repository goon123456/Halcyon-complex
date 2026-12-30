package com.halcyon.compat;

import java.util.Random;

/** Makes a voice sound as if it came through a small radio: no lows, no highs, driven too hard, and hiss that eats into it as the signal gets worse. */
final class RadioTone {
    private static final double RATE = 48000;
    private static final double[] HISS = {0.006, 0.022, 0.05, 0.09}, LOST = {0, 0, 0.10, 0.28};

    /** A second-order filter. */
    private static final class Pass {
        final double b0, b1, b2, a1, a2;
        double x1, x2, y1, y2;

        Pass(double hertz, double q, boolean high) {
            double w = 2 * Math.PI * hertz / RATE, c = Math.cos(w), al = Math.sin(w) / (2 * q), a0 = 1 + al;
            double k = high ? (1 + c) / 2 : (1 - c) / 2;
            b0 = b2 = k / a0;
            b1 = (high ? -2 : 2) * k / a0;
            a1 = -2 * c / a0;
            a2 = (1 - al) / a0;
        }

        double next(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            return y1 = y;
        }
    }

    private final Pass[] voice = {new Pass(380, 0.8, true), new Pass(380, 0.8, true), new Pass(2900, 0.9, false), new Pass(2900, 0.8, false)};
    private final Pass[] hiss = {new Pass(700, 0.7, true), new Pass(4200, 0.7, false)};
    private final Random random = new Random();
    private final int poor;
    private double gate = 1, open = 1;
    private int left;

    RadioTone(int poor) {
        this.poor = poor;
    }

    short[] apply(short[] in) {
        short[] out = new short[in.length];
        for (int i = 0; i < in.length; i++) {
            if (left-- <= 0) { // every 30 to 120 ms the signal may drop out, or come back
                open = random.nextDouble() < LOST[poor] ? 0.12 : 1;
                left = 1440 + random.nextInt(4320);
            }
            gate += (open - gate) * 0.004;
            double v = in[i] / 32768.0;
            for (Pass p : voice) v = p.next(v);
            v = Math.tanh(v * 4) * 0.55;
            double n = random.nextGaussian();
            for (Pass p : hiss) n = p.next(n);
            out[i] = (short) (Math.clamp(v * gate + n * HISS[poor] * (2 - gate), -1, 1) * 32767);
        }
        return out;
    }
}
