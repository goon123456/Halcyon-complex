package com.halcyon.client;

import java.util.Arrays;
import java.util.Random;

/**
 * Takes a cheerful tune and makes it one that should not be heard: the same notes, but the major ones flattened into minor, slowed on a tape that sags,
 * followed by itself an octave down, a semitone out and backwards, in a very large empty place. It knows nothing of the game: tools/HearMusic.java runs it on a file.
 */
public final class Curdle {
    /** Fills left and right with up to n samples of the tune. Returns how many there were, 0 at its end. */
    public interface Source {
        int read(float[] left, float[] right, int n) throws java.io.IOException;
    }

    private static final double SPEED = 0.76;
    private static final int TAIL = 11; // seconds of echo after the last note

    private final Source source;
    private final double sr;
    private final Random random;
    private final Minor minor;
    private final Shift under, sour;
    private final Room room;
    private final Backwards backwards;
    private final double[] drone = new double[5];
    private final double tonic;
    private final Drift wow, tone, sourness, wind, dread;
    private double sag, sagTo, sagIn;
    private double dullL, dullR, dullL2, dullR2, lowL, lowR, windL, windR, windL2, windR2, blockL, blockR;
    private final float[] late;
    private int lateAt;
    private double groanAge = 99, groanIn, groanF, groanSide;
    private final double[] groan = new double[5];
    // the tape: the last few samples, read between
    private final float[] tapeL = new float[4], tapeR = new float[4];
    private double head;
    private long played, end = -1;

    /** tonic: 0 (C) to 11, with a fraction if the tune is not at concert pitch, or NaN if its key is not known, and it keeps its own notes. */
    public Curdle(Source source, float sampleRate, double tonic, boolean major, long seed) {
        this.source = source;
        sr = sampleRate;
        random = new Random(seed);
        minor = new Minor(tonic, major);
        under = new Shift(0.5, 0.19);
        sour = new Shift(Math.pow(2, 1.0 / 12), 0.13);
        room = new Room();
        backwards = new Backwards(2.6);
        this.tonic = 32.703 * Math.pow(2, (Double.isNaN(tonic) ? 0 : tonic) / 12) * SPEED;
        wow = new Drift(0.45);
        tone = new Drift(0.05);
        sourness = new Drift(0.06);
        wind = new Drift(0.09);
        dread = new Drift(0.04);
        late = new float[(int) (sr * 0.62) * 2];
        sagIn = 14 + random.nextDouble() * 20;
        groanIn = 18 + random.nextDouble() * 30;
    }

    /** Fills both with the next n samples. Returns how many there were, 0 when it is over. */
    public int read(float[] left, float[] right, int n) throws java.io.IOException {
        double dt = 1 / sr;
        for (int i = 0; i < n; i++) {
            if (end >= 0 && played >= end) return i;
            // ---- the tape
            if ((sagIn -= dt) <= 0) { // now and then the motor nearly gives up
                sagTo = sagTo > 0 ? 0 : 0.07 + random.nextDouble() * 0.12;
                sagIn = sagTo > 0 ? 1.3 + random.nextDouble() * 1.6 : 18 + random.nextDouble() * 34;
            }
            sag += (sagTo - sag) * dt * 1.4;
            double t = played * dt;
            head += SPEED * (1 - sag) * (1 + 0.0065 * wow.next() + 0.0009 * Math.sin(t * 2 * Math.PI * 5.3));
            while (head >= 1) {
                head--;
                for (int k = 0; k < 3; k++) {
                    tapeL[k] = tapeL[k + 1];
                    tapeR[k] = tapeR[k + 1];
                }
                boolean more = minor.next();
                tapeL[3] = more ? minor.l : 0;
                tapeR[3] = more ? minor.r : 0;
                if (!more && end < 0) end = played + (long) (TAIL * sr);
            }
            double l = between(tapeL, head), r = between(tapeR, head);

            // ---- dulled, as if from another room
            double cut = 1 - Math.exp(-2 * Math.PI * (2300 * Math.pow(2, 0.75 * tone.next())) * dt);
            dullL += (l - dullL) * cut;
            dullR += (r - dullR) * cut;
            dullL2 += (dullL - dullL2) * cut;
            dullR2 += (dullR - dullR2) * cut;

            // ---- what follows it
            under.next(dullL2, dullR2);
            lowL += (under.l - lowL) * 0.075;
            lowR += (under.r - lowR) * 0.075;
            late[lateAt] = (float) dullL2;
            late[lateAt + 1] = (float) dullR2;
            lateAt = (lateAt + 2) % late.length;
            sour.next(late[lateAt], late[lateAt + 1]);
            double wrong = Math.max(0, 0.32 + 0.55 * sourness.next());
            backwards.next(dullL2, dullR2);

            // ---- the place itself: a floor that hums a semitone against itself, and air
            double in = Math.min(1, t / 7) * (end < 0 ? 1 : Math.max(0, Math.min(1, (end - played) * dt / 6)));
            double hum = 0, d = 0.55 + 0.45 * dread.next();
            double[] at = {1, 1.0595, 2, 2.997, 1.4983};
            double[] of = {0.5, 0.30 * d, 0.34, 0.09 * d, 0.22};
            for (int k = 0; k < 5; k++) {
                drone[k] = (drone[k] + tonic * at[k] * (1 - sag * 0.5) * dt) % 1;
                hum += Math.sin(2 * Math.PI * drone[k]) * of[k];
            }
            double air = 1 - Math.exp(-2 * Math.PI * (330 * Math.pow(2, 0.9 * wind.next())) * dt);
            windL += (random.nextFloat() - 0.5 - windL) * air;
            windR += (random.nextFloat() - 0.5 - windR) * air;
            windL2 += (windL - windL2) * air * 0.35;
            windR2 += (windR - windR2) * air * 0.35;
            double call = groan(dt, end < 0);

            double wetL = dullL2 * 0.55 + sour.l * wrong + backwards.l * 0.50 + lowL * 0.3 + call * (1 - groanSide) + (windL - windL2) * 0.10 * in;
            double wetR = dullR2 * 0.55 + sour.r * wrong + backwards.r * 0.50 + lowR * 0.3 + call * groanSide + (windR - windR2) * 0.10 * in;
            room.next(wetL, wetR);

            double outL = dullL2 * 0.62 + lowL * 0.55 + room.l * 0.50 + (hum * 0.030 * d + (windL - windL2) * 0.10) * in;
            double outR = dullR2 * 0.62 + lowR * 0.55 + room.r * 0.50 + (hum * 0.030 * d + (windR - windR2) * 0.10) * in;
            // what is too low to hear only eats loudness
            blockL += (outL - blockL) * 2 * Math.PI * 24 * dt;
            blockR += (outR - blockR) * 2 * Math.PI * 24 * dt;
            left[i] = (float) Math.tanh((outL - blockL) * 1.15);
            right[i] = (float) Math.tanh((outR - blockR) * 1.15);
            played++;
        }
        return n;
    }

    /** Something large, a long way off, every minute or so. */
    private double groan(double dt, boolean more) {
        if ((groanIn -= dt) <= 0 && more) {
            groanIn = 38 + random.nextDouble() * 55;
            groanAge = 0;
            groanF = tonic * (random.nextBoolean() ? 4 : 2.8284) * (0.97 + random.nextDouble() * 0.06);
            groanSide = 0.2 + random.nextDouble() * 0.6;
        }
        if (groanAge > 5) return 0;
        groanAge += dt;
        double u = groanAge / 5, out = 0, bend = 1 + 0.10 * Math.sin(Math.PI * Math.min(1, u * 1.6)) - 0.22 * u;
        double[] at = {1, 1.51, 2.24, 2.96, 4.13};
        for (int k = 0; k < 5; k++) {
            groan[k] = (groan[k] + groanF * at[k] * bend * dt) % 1;
            out += Math.sin(2 * Math.PI * groan[k] + 1.6 * Math.sin(2 * Math.PI * groan[0])) / (1 + k * 1.4);
        }
        return out * 0.075 * Math.pow(Math.sin(Math.PI * Math.min(1, u)), 2);
    }

    private static double between(float[] y, double x) {
        double a = 0.5 * (y[3] - y[0]) + 1.5 * (y[1] - y[2]), b = y[0] - 2.5 * y[1] + 2 * y[2] - 0.5 * y[3], c = 0.5 * (y[2] - y[0]);
        return ((a * x + b) * x + c) * x + y[1];
    }

    /** Wanders between about -1 and 1, turning rate times a second. */
    private final class Drift {
        private final double step;
        private double u = 1, from, to;

        Drift(double rate) {
            step = rate * 2 / sr;
            to = random.nextDouble() * 2 - 1;
        }

        double next() {
            if ((u += step) >= 1) {
                u = 0;
                from = to;
                to = random.nextDouble() * 2 - 1;
            }
            return from + (to - from) * u * u * (3 - 2 * u);
        }
    }

    /** The same sound at another pitch, by two heads that take turns running along a loop of it. */
    private final class Shift {
        private final float[] bufL, bufR;
        private final double ratio, size;
        private int at;
        private double lag;
        double l, r;

        Shift(double ratio, double seconds) {
            this.ratio = ratio;
            size = seconds * sr;
            bufL = new float[(int) size + 8];
            bufR = new float[(int) size + 8];
        }

        void next(double inL, double inR) {
            bufL[at] = (float) inL;
            bufR[at] = (float) inR;
            lag = ((lag + 1 - ratio) % size + size) % size;
            l = r = 0;
            for (int h = 0; h < 2; h++) {
                double back = (lag + h * size / 2) % size, w = Math.sin(Math.PI * back / size);
                w *= w;
                int k = (int) back;
                double f = back - k;
                int a = Math.floorMod(at - k - 1, bufL.length), b = Math.floorMod(at - k - 2, bufL.length);
                l += w * (bufL[a] * (1 - f) + bufL[b] * f);
                r += w * (bufR[a] * (1 - f) + bufR[b] * f);
            }
            at = (at + 1) % bufL.length;
        }
    }

    /** What was just played, turned round, in overlapping pieces. */
    private final class Backwards {
        private final int size;
        private final float[] bufL, bufR;
        private long n;
        double l, r;

        Backwards(double seconds) {
            size = (int) (seconds * sr) & ~1;
            bufL = new float[size * 2];
            bufR = new float[size * 2];
        }

        void next(double inL, double inR) {
            int len = size * 2;
            bufL[(int) (n % len)] = (float) inL;
            bufR[(int) (n % len)] = (float) inR;
            l = r = 0;
            for (int h = 0; h < 2; h++) {
                long into = (n + h * size / 2) % size;
                double w = Math.sin(Math.PI * into / size);
                w *= w;
                long from = n - 2 * into; // starts at now and runs the other way
                if (from < 0) continue;
                l += w * bufR[(int) (from % len)];
                r += w * bufL[(int) (from % len)];
            }
            n++;
        }
    }

    /** Eight long echoes that feed one another and lose their highs. */
    private final class Room {
        private static final double[] LENGTHS = {0.0637, 0.0791, 0.0953, 0.1129, 0.1307, 0.1511, 0.1753, 0.1987};
        private final float[][] lines = new float[8][];
        private final int[] at = new int[8];
        private final double[] gain = new double[8], damp = new double[8], y = new double[8];
        private final float[] before = new float[(int) (sr * 0.045) * 2];
        private int b;
        double l, r;

        Room() {
            for (int k = 0; k < 8; k++) {
                lines[k] = new float[(int) (LENGTHS[k] * sr)];
                gain[k] = Math.pow(10, -3 * LENGTHS[k] / 7.5);
            }
        }

        void next(double inL, double inR) {
            double pL = before[b], pR = before[b + 1];
            before[b] = (float) inL;
            before[b + 1] = (float) inR;
            b = (b + 2) % before.length;
            double sum = 0;
            for (int k = 0; k < 8; k++) {
                damp[k] += (lines[k][at[k]] - damp[k]) * 0.34;
                y[k] = damp[k] * gain[k];
                sum += y[k];
            }
            sum *= 0.25;
            for (int k = 0; k < 8; k++) {
                lines[k][at[k]] = (float) (y[k] - sum + (k % 2 == 0 ? pL : pR) * 0.42);
                at[k] = (at[k] + 1) % lines[k].length;
            }
            l = y[0] - y[2] + y[4] - y[6] + 0.4 * (y[1] - y[5]);
            r = y[1] - y[3] + y[5] - y[7] + 0.4 * (y[0] - y[4]);
        }
    }

    /** Finds every note that is sounding, and pushes the ones that make the tune a happy one down a semitone. */
    private final class Minor {
        private static final int WINDOW = 8192, SIZE = 16384, HOP = 2048;
        private final int[] down = new int[12]; // by semitones above C
        private final boolean idle;
        private final double tuning;
        private final float[] inL = new float[WINDOW], inR = new float[WINDOW], newL = new float[HOP], newR = new float[HOP];
        private final double[] outL = new double[SIZE], outR = new double[SIZE], window = new double[WINDOW];
        private final double[] re = new double[SIZE], im = new double[SIZE], cos = new double[SIZE / 2], sin = new double[SIZE / 2];
        private final double[] lr = new double[SIZE / 2 + 1], li = new double[SIZE / 2 + 1], rr = new double[SIZE / 2 + 1], ri = new double[SIZE / 2 + 1], mag = new double[SIZE / 2 + 1];
        private final double[] lr2 = new double[SIZE / 2 + 1], li2 = new double[SIZE / 2 + 1], rr2 = new double[SIZE / 2 + 1], ri2 = new double[SIZE / 2 + 1];
        private double[] turned = new double[SIZE / 2 + 1], turning = new double[SIZE / 2 + 1];
        private int at = HOP, flush = -1;
        float l, r;

        Minor(double tonic, boolean major) {
            idle = Double.isNaN(tonic);
            tuning = idle ? 0 : tonic - Math.rint(tonic);
            if (!idle) for (int k : major ? new int[] {4, 9, 11} : new int[] {2, 9}) down[Math.floorMod((int) Math.rint(tonic) + k, 12)] = 1; // to natural minor, or, if it was sad already, lower still
            for (int i = 0; i < WINDOW; i++) window[i] = Math.sqrt(0.5 - 0.5 * Math.cos(2 * Math.PI * (i + 0.5) / WINDOW));
            for (int i = 0; i < SIZE / 2; i++) {
                cos[i] = Math.cos(2 * Math.PI * i / SIZE);
                sin[i] = -Math.sin(2 * Math.PI * i / SIZE);
            }
        }

        boolean next() throws java.io.IOException {
            if (at >= HOP) {
                if (flush == 0) return false;
                int got = 0;
                while (flush < 0 && got < HOP) {
                    int k = fill(got);
                    if (k == 0) flush = WINDOW / HOP + 1;
                    got += k;
                }
                Arrays.fill(newL, got, HOP, 0);
                Arrays.fill(newR, got, HOP, 0);
                if (flush > 0) flush--;
                if (!idle) hop();
                at = 0;
            }
            l = idle ? newL[at] : (float) outL[at];
            r = idle ? newR[at] : (float) outR[at];
            at++;
            return true;
        }

        private final float[] partL = new float[HOP], partR = new float[HOP];

        private int fill(int got) throws java.io.IOException {
            int k = source.read(partL, partR, HOP - got);
            System.arraycopy(partL, 0, newL, got, k);
            System.arraycopy(partR, 0, newR, got, k);
            return k;
        }

        private void hop() {
            System.arraycopy(inL, HOP, inL, 0, WINDOW - HOP);
            System.arraycopy(inR, HOP, inR, 0, WINDOW - HOP);
            System.arraycopy(newL, 0, inL, WINDOW - HOP, HOP);
            System.arraycopy(newR, 0, inR, WINDOW - HOP, HOP);
            Arrays.fill(re, 0);
            Arrays.fill(im, 0);
            for (int i = 0; i < WINDOW; i++) { // left and right as one complex sound, with the middle of the window at 0 so that neighbouring bins agree
                int to = (i - WINDOW / 2 + SIZE) % SIZE;
                re[to] = inL[i] * window[i];
                im[to] = inR[i] * window[i];
            }
            fft();
            int half = SIZE / 2;
            for (int k = 0; k <= half; k++) {
                int m = (SIZE - k) % SIZE;
                lr[k] = 0.5 * (re[k] + re[m]);
                li[k] = 0.5 * (im[k] - im[m]);
                rr[k] = 0.5 * (im[k] + im[m]);
                ri[k] = -0.5 * (re[k] - re[m]);
                mag[k] = Math.sqrt(lr[k] * lr[k] + li[k] * li[k] + rr[k] * rr[k] + ri[k] * ri[k]);
            }
            Arrays.fill(lr2, 0);
            Arrays.fill(li2, 0);
            Arrays.fill(rr2, 0);
            Arrays.fill(ri2, 0);
            double bin = sr / SIZE;
            int start = 0, peak = -1;
            for (int k = 3; k <= half - 3; k++) {
                if (!(mag[k] > mag[k - 1] && mag[k] >= mag[k + 1] && mag[k] > mag[k - 2] && mag[k] >= mag[k + 2] && mag[k] > mag[k - 3] && mag[k] >= mag[k + 3])) continue;
                if (peak >= 0) {
                    int low = peak;
                    for (int j = peak; j < k; j++) if (mag[j] < mag[low]) low = j;
                    move(start, low, peak, bin);
                    start = low;
                }
                peak = k;
            }
            move(start, half + 1, Math.max(peak, 0), bin);
            double[] swap = turned;
            turned = turning;
            turning = swap;
            for (int k = 0; k <= half; k++) { // back to one sound, conjugated so that the same transform undoes itself
                double a = lr2[k] - ri2[k], b = li2[k] + rr2[k], c = lr2[k] + ri2[k], d = -li2[k] + rr2[k];
                re[k] = a;
                im[k] = -b;
                if (k > 0 && k < half) {
                    re[SIZE - k] = c;
                    im[SIZE - k] = -d;
                }
            }
            fft();
            System.arraycopy(outL, HOP, outL, 0, SIZE - HOP);
            System.arraycopy(outR, HOP, outR, 0, SIZE - HOP);
            Arrays.fill(outL, SIZE - HOP, SIZE, 0);
            Arrays.fill(outR, SIZE - HOP, SIZE, 0);
            double scale = 1.0 / SIZE / (WINDOW / 2.0 / HOP);
            for (int i = 0; i < WINDOW; i++) {
                int from = (i - WINDOW / 2 + SIZE) % SIZE;
                outL[i] += re[from] * window[i] * scale;
                outR[i] -= im[from] * window[i] * scale;
            }
        }

        /** The bins from start to stop are one partial, loudest at peak. */
        private void move(int start, int stop, int peak, double bin) {
            double a = Math.log(mag[Math.max(peak - 1, 0)] + 1e-12), b = Math.log(mag[peak] + 1e-12), c = Math.log(mag[Math.min(peak + 1, SIZE / 2)] + 1e-12);
            double curve = a - 2 * b + c, f = (peak + (Math.abs(curve) > 1e-9 ? Math.max(-0.5, Math.min(0.5, 0.5 * (a - c) / curve)) : 0)) * bin;
            int note = f > 40 && f < 3200 ? (int) Math.round(69 + 12 * Math.log(f / 440) / Math.log(2) - tuning) : 0;
            double by = f > 40 && f < 3200 && down[Math.floorMod(note, 12)] == 1 ? f * (Math.pow(2, -1.0 / 12) - 1) : 0;
            double turn = by == 0 ? 0 : (turned[peak] + 2 * Math.PI * by * HOP / sr) % (2 * Math.PI);
            Arrays.fill(turning, start, stop, turn);
            double shift = by / bin, cs = Math.cos(turn), sn = Math.sin(turn);
            int whole = (int) Math.floor(shift);
            double part = shift - whole;
            for (int k = start; k < stop; k++)
                for (int s = 0; s < 2; s++) {
                    double w = s == 0 ? 1 - part : part;
                    int to = k + whole + s;
                    if (w == 0 || to < 0 || to > SIZE / 2) continue;
                    lr2[to] += w * (lr[k] * cs - li[k] * sn);
                    li2[to] += w * (lr[k] * sn + li[k] * cs);
                    rr2[to] += w * (rr[k] * cs - ri[k] * sn);
                    ri2[to] += w * (rr[k] * sn + ri[k] * cs);
                }
        }

        private void fft() {
            for (int i = 1, j = 0; i < SIZE; i++) {
                int bit = SIZE >> 1;
                for (; (j & bit) != 0; bit >>= 1) j ^= bit;
                j ^= bit;
                if (i < j) {
                    double x = re[i];
                    re[i] = re[j];
                    re[j] = x;
                    x = im[i];
                    im[i] = im[j];
                    im[j] = x;
                }
            }
            for (int len = 2; len <= SIZE; len <<= 1)
                for (int i = 0, step = SIZE / len; i < SIZE; i += len)
                    for (int k = 0; k < len / 2; k++) {
                        int a = i + k, b = a + len / 2;
                        double c = cos[k * step], s = sin[k * step], x = re[b] * c - im[b] * s, y = re[b] * s + im[b] * c;
                        re[b] = re[a] - x;
                        im[b] = im[a] - y;
                        re[a] += x;
                        im[a] += y;
                    }
        }
    }
}
