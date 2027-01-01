package com.halcyon.client;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Pictures for the large textures, packed tighter than a .jpg of the same sharpness: blocks of 8, 16 or 32 pixels turned into
 * waves, rounded, and written with an arithmetic coder that learns as it goes. Each channel can stand on its own, because the
 * channels of a relief map have nothing to do with each other. Plain Java in both directions; the build writes, the game reads.
 */
public final class Packed {
    private static final int MAGIC = 0x48505831; // HPX1
    private static final int TOP = 32;

    private Packed() {}

    // ------------------------------------------------------------------ the coder: one yes or no at a time

    private static final float[] STRETCH = new float[4096];
    private static final int[] SQUASH = new int[4096];
    static {
        for (int i = 0; i < 4096; i++) {
            double p = (i + 0.5) / 4096;
            STRETCH[i] = (float) StrictMath.log(p / (1 - p));
            SQUASH[i] = (int) Math.clamp(Math.round(65536 / (1 + StrictMath.exp(-(i - 2048) / 170.0))), 24L, 65512L);
        }
    }

    /** What is known about the next yes or no: three guesses from different surroundings, weighed by how good they were. */
    abstract static class Coder {
        /** How likely a yes is, in the upper 22 bits, and how often it was asked, up to LIMIT, in the lower 10. */
        final int[] odds = new int[3 * SLOTS];
        final float[] weight = new float[3 * 64];
        Coder() {
            Arrays.fill(odds, 1 << 31);
            Arrays.fill(weight, 0.4f);
        }

        abstract int bit(int p, int bit);

        final int code(int a, int b, int c, int set, int bit) {
            b += SLOTS;
            c += 2 * SLOTS;
            int pa = odds[a], pb = odds[b], pc = odds[c];
            float sa = STRETCH[pa >>> 20], sb = STRETCH[pb >>> 20], sc = STRETCH[pc >>> 20];
            int w = set * 3;
            float dot = sa * weight[w] + sb * weight[w + 1] + sc * weight[w + 2];
            int at = (int) (dot * 170f) + 2048;
            int p = SQUASH[at < 0 ? 0 : at > 4095 ? 4095 : at];
            bit = bit(p, bit);
            float off = ((bit << 16) - p) * (0.02f / 65536);
            weight[w] += sa * off;
            weight[w + 1] += sb * off;
            weight[w + 2] += sc * off;
            odds[a] = learn(pa, bit);
            odds[b] = learn(pb, bit);
            odds[c] = learn(pc, bit);
            return bit;
        }

        private static int learn(int p, int bit) {
            int n = p & 1023, at = p >>> 10;
            at += (int) ((long) ((bit == 1 ? (1 << 22) - 1 : 0) - at) * RATE[n] >> 16);
            return at << 10 | (n < LIMIT ? n + 1 : n);
        }
    }

    private static final int LIMIT = 100;
    static final int SLOTS = 1 << 16;
    private static final int[] RATE = new int[LIMIT + 1];
    static { for (int i = 0; i <= LIMIT; i++) RATE[i] = (int) (32768 / (i + 1.6)); }

    static final class Writer extends Coder {
        byte[] out = new byte[1 << 16];
        int size, low = 0, high = -1;

        @Override
        int bit(int p, int bit) {
            int mid = low + (int) ((high - low & 0xFFFFFFFFL) * p >>> 16);
            if (bit == 1) high = mid; else low = mid + 1;
            while ((low ^ high) >>> 24 == 0) {
                put(high >>> 24);
                low <<= 8;
                high = high << 8 | 255;
            }
            return bit;
        }

        private void put(int b) {
            if (size == out.length) out = Arrays.copyOf(out, size * 2);
            out[size++] = (byte) b;
        }

        byte[] end() {
            for (int i = 0; i < 4; i++) put(low >>> 24 - 8 * i);
            return Arrays.copyOf(out, size);
        }
    }

    static final class Reader extends Coder {
        final byte[] in;
        int at, low = 0, high = -1, now;

        Reader(byte[] in, int at) {
            this.in = in;
            this.at = at;
            for (int i = 0; i < 4; i++) now = now << 8 | next();
        }

        private int next() { return at < in.length ? in[at++] & 255 : 0; }

        @Override
        int bit(int p, int bit) {
            int mid = low + (int) ((high - low & 0xFFFFFFFFL) * p >>> 16);
            if (Integer.compareUnsigned(now, mid) <= 0) {
                bit = 1;
                high = mid;
            } else {
                bit = 0;
                low = mid + 1;
            }
            while ((low ^ high) >>> 24 == 0) {
                low <<= 8;
                high = high << 8 | 255;
                now = now << 8 | next();
            }
            return bit;
        }
    }

    // ------------------------------------------------------------------ one channel

    private static final float[][] WAVES = new float[6][];
    static {
        for (int s = 3; s <= 5; s++) {
            int n = 1 << s;
            WAVES[s] = new float[n * n];
            for (int k = 0; k < n; k++) for (int x = 0; x < n; x++)
                WAVES[s][k * n + x] = (float) (StrictMath.cos(Math.PI * (2 * x + 1) * k / (2 * n)) * Math.sqrt((k == 0 ? 1.0 : 2.0) / n));
        }
    }

    /** The same walk over the blocks for reading and writing, so that both always learn the same. */
    private static final class Channel {
        final int w, h, cells;
        final int[] last;           // the rounded waves of every block, where the block is
        final byte[] shape;         // the size of the block over each 8 by 8 pixels
        final byte[] wide, tall;    // and how far its waves reach
        final int[] mean;
        final Coder coder;

        Channel(int w, int h, Coder coder) {
            this.w = w;
            this.h = h;
            this.coder = coder;
            cells = w / 8;
            last = new int[w * h];
            shape = new byte[cells * (h / 8)];
            wide = new byte[shape.length];
            tall = new byte[shape.length];
            mean = new int[shape.length];
        }

        private static int few(int n) { return n < 5 ? n : n < 7 ? 5 : n < 10 ? 6 : n < 15 ? 7 : n < 25 ? 8 : 9; }

        /** How far waves reach, 0 to n, as a number in halves of halves. */
        private int reach(int which, int s, int left, int up, int other, int value) {
            int lo = 0, hi = (1 << s), node = 1;
            int l = few(left), u = few(up), base = 60000 + which * 2000 + (s - 3) * 600;
            // first whether there is anything, then bit by bit
            int any = coder.code(base + Math.min(5, l) * 6 + Math.min(5, u), base + few(left + up >> 1), base + few(other) + (left == 0 ? 10 : 0) + (up == 0 ? 20 : 0), 48 + which, value > 0 ? 1 : 0);
            if (any == 0) return 0;
            value--;
            int got = 0, guess = few(left + up + 1 >> 1);
            for (int b = s - 1; b >= 0; b--) {
                int bit = coder.code(base + 50 + node + (guess << 5), base + 50 + node + (few(other) << 5), base + 50 + node, 50 + which, value >> b & 1);
                got = got << 1 | bit;
                node = node << 1 | bit;
            }
            return got + 1;
        }

        /** One block; its waves are in q when writing, and are put there when reading. */
        void block(int bx, int by, int s, int[] q) {
            int n = 1 << s, cell = by / 8 * cells + bx / 8;
            boolean hasLeft = bx > 0, hasUp = by > 0;
            int lw = hasLeft ? wide[cell - 1] : 0, lt = hasLeft ? tall[cell - 1] : 0, uw = hasUp ? wide[cell - cells] : 0, ut = hasUp ? tall[cell - cells] : 0;
            int ls = hasLeft ? shape[cell - 1] : s, us = hasUp ? shape[cell - cells] : s;
            lw = s >= ls ? lw << s - ls : lw >> ls - s;
            lt = s >= ls ? lt << s - ls : lt >> ls - s;
            uw = s >= us ? uw << s - us : uw >> us - s;
            ut = s >= us ? ut << s - us : ut >> us - s;
            int guess = hasLeft ? hasUp ? mean[cell - 1] + mean[cell - cells] >> 1 : mean[cell - 1] : hasUp ? mean[cell - cells] : 0;
            guess = Math.round(guess * (n / 32f));
            q[0] -= guess;
            int mw = 0, mh = 0;
            for (int v = 0; v < n; v++) for (int u = 0; u < n; u++) if (q[v * n + u] != 0) {
                mw = Math.max(mw, u + 1);
                mh = Math.max(mh, v + 1);
            }
            mw = reach(0, s, lw, uw, lt + ut >> 1, mw);
            if (mw > 0) mh = reach(1, s, lt, ut, mw, mh); else mh = 0;
            if (mw == 0) q[0] = 0;
            boolean sameLeft = bx >= n && ls == s, sameUp = by >= n && us == s;
            int size = s - 3;
            for (int v = mh - 1; v >= 0; v--) for (int u = mw - 1; u >= 0; u--) {
                int i = v * n + u, at = (by + v) * w + bx + u;
                int r = u + 1 < mw ? Math.abs(q[i + 1]) : 0, d = v + 1 < mh ? Math.abs(q[i + n]) : 0;
                int rr = u + 2 < mw ? Math.abs(q[i + 2]) : 0, dd = v + 2 < mh ? Math.abs(q[i + 2 * n]) : 0, x = u + 1 < mw && v + 1 < mh ? Math.abs(q[i + n + 1]) : 0;
                int around = 2 * (r + d) + rr + dd + 2 * x, beside = (sameLeft ? Math.abs(last[at - n]) : r) * 2 + (sameUp ? Math.abs(last[at - n * w]) : d) * 2;
                if (sameLeft && u + 1 < n) beside += Math.abs(last[at - n + 1]);
                if (sameUp && v + 1 < n) beside += Math.abs(last[at - n * w + w]);
                int sum = few(around), side = few(beside), where = Math.min(11, (u + v) * 8 >> s);
                if (u + v < 3) where = 12 + u + v;
                int a = (size * 16 + where) * 10 + sum, b = (size * 10 + side) * 10 + few(r + d + x), c = size * 1024 + v * 32 + u;
                int value = q[i], big = Math.abs(value), k = 0;
                int set = size * 4 + Math.min(3, sum >> 1);
                while (k < 14) {
                    int level = Math.min(k, 5);
                    int more = coder.code(level * 480 + a, level * 300 + b, 4000 + Math.min(level, 2) * 9216 + c * 3 + (sum == 0 ? 0 : sum < 4 ? 1 : 2), set + Math.min(k, 2) * 12, big > k ? 1 : 0);
                    if (more == 0) break;
                    k++;
                }
                if (k == 14) { // large ones are rare: how long, then the bits
                    int rest = big - 13, length = 31 - Integer.numberOfLeadingZeros(Math.max(1, rest)), l = 0;
                    while (coder.bit(32768, l < length ? 1 : 0) == 1) l++;
                    int got = 1;
                    for (int z = l - 1; z >= 0; z--) got = got << 1 | coder.bit(32768, rest >> z & 1);
                    k = got + 13;
                }
                if (k > 0 && coder.bit(32768, value < 0 ? 1 : 0) == 1) k = -k;
                q[i] = k;
                last[at] = k;
            }
            q[0] += guess;
            int m = Math.round(q[0] * (32f / n));
            for (int y = 0; y < n / 8; y++) for (int x = 0; x < n / 8; x++) {
                int to = cell + y * cells + x;
                shape[to] = (byte) s;
                wide[to] = (byte) mw;
                tall[to] = (byte) mh;
                mean[to] = m;
            }
            reachW = Math.max(1, mw);
            reachH = Math.max(1, mh);
        }
        int reachW, reachH;

        int split(int bx, int by, int s, int split) {
            int cell = by / 8 * cells + bx / 8, l = bx > 0 ? shape[cell - 1] : s, u = by > 0 ? shape[cell - cells] : s;
            int near = (l < s ? 1 : 0) + (u < s ? 1 : 0);
            int base = 59000 + s * 20;
            return coder.code(base + near, base + (l - 3) * 3 + (u - 3) % 3, base, 52 + s, split);
        }
    }

    /** The picture is cut into strips, each on its own, so that several can be read at once. */
    private static final int STRIP = 512;

    private static void read(byte[] in, int at, int w, int h, float step, float[] into, int from) {
        Channel c = new Channel(w, h, new Reader(in, at));
        int[] q = new int[TOP * TOP];
        float[] half = new float[TOP * TOP], row = new float[TOP];
        for (int y = 0; y < h; y += TOP) for (int x = 0; x < w; x += TOP) readTree(c, x, y, 5, q, half, row, step, into, from);
    }

    private static void readTree(Channel c, int x, int y, int s, int[] q, float[] half, float[] row, float step, float[] into, int from) {
        int n = 1 << s;
        if (s > 3 && c.split(x, y, s, 0) == 1) {
            for (int i = 0; i < 4; i++) readTree(c, x + (i & 1) * n / 2, y + (i >> 1) * n / 2, s - 1, q, half, row, step, into, from);
            return;
        }
        Arrays.fill(q, 0, n * n, 0);
        c.block(x, y, s, q);
        float[] waves = WAVES[s];
        int mw = c.reachW, mh = c.reachH;
        for (int v = 0; v < mh; v++) { // along the rows
            Arrays.fill(row, 0, n, 0);
            for (int u = 0; u < mw; u++) {
                int k = q[v * n + u];
                if (k == 0) continue;
                float f = (k > 0 ? k - back(k, u + v) : k + back(-k, u + v)) * step * FINE[s][v * n + u];
                int o = u * n;
                for (int i = 0; i < n; i++) row[i] += f * waves[o + i];
            }
            System.arraycopy(row, 0, half, v * n, n);
        }
        for (int j = 0; j < n; j++) {
            Arrays.fill(row, 0, n, 0);
            for (int v = 0; v < mh; v++) {
                float f = waves[v * n + j];
                int o = v * n;
                for (int i = 0; i < n; i++) row[i] += f * half[o + i];
            }
            System.arraycopy(row, 0, into, from + (y + j) * c.w + x, n);
        }
    }

    private static final float LOW = 0.3f, SPAN = 0.35f;
    /** Broad waves are rounded finer than narrow ones: in smooth places the eye sees those, and there are few of them. */
    private static final float[][] FINE = new float[6][];
    static {
        for (int s = 3; s <= 5; s++) {
            int n = 1 << s;
            FINE[s] = new float[n * n];
            for (int v = 0; v < n; v++) for (int u = 0; u < n; u++)
                FINE[s][v * n + u] = LOW + (1 - LOW) * (float) Math.min(1, Math.sqrt((u * u + v * v) / (double) (n * n)) / SPAN);
        }
    }

    private static final float BACK = 0.06f;
    /** Small waves are more often rounded up than down. */
    private static float back(int k, int place) { return place == 0 ? 0 : k == 1 ? BACK : BACK / 3; }

    // ------------------------------------------------------------------ writing

    private static final float DEAD = 0.08f, DEAD2 = 0.03f;

    private static byte[] write(float[] in, int from, int w, int h, float step) {
        Writer writer = new Writer();
        Channel c = new Channel(w, h, writer);
        for (int y = 0; y < h; y += TOP) for (int x = 0; x < w; x += TOP) writeTree(c, in, from, x, y, best(in, from, w, x, y, 5, step), step);
        return writer.end();
    }

    private static final class Block {
        int s;
        float cost;
        float[] waves;
        Block[] parts;
    }

    private static Block best(float[] in, int from, int w, int x, int y, int s, float step) {
        int n = 1 << s;
        Block b = new Block();
        b.s = s;
        b.waves = new float[n * n];
        float[] half = new float[n * n], t = WAVES[s];
        for (int j = 0; j < n; j++) for (int k = 0; k < n; k++) {
            float f = 0;
            for (int i = 0; i < n; i++) f += in[from + (y + j) * w + x + i] * t[k * n + i];
            half[j * n + k] = f;
        }
        for (int k = 0; k < n; k++) for (int j = 0; j < n; j++) {
            float f = t[k * n + j];
            for (int i = 0; i < n; i++) b.waves[k * n + i] += f * half[j * n + i];
        }
        b.cost = 3;
        for (int i = 1; i < n * n; i++) {
            float a = Math.abs(b.waves[i]) / (step * FINE[s][i]);
            b.cost += a < 0.5f ? a * a * 2.2f : 0.55f + 2.6f * (float) Math.log(1 + a - 0.5f) ;
        }
        if (s > 3) {
            Block[] parts = new Block[4];
            float cost = 1;
            for (int i = 0; i < 4; i++) cost += (parts[i] = best(in, from, w, x + (i & 1) * n / 2, y + (i >> 1) * n / 2, s - 1, step)).cost;
            if (cost < b.cost) {
                b.cost = cost;
                b.parts = parts;
            }
        }
        return b;
    }

    private static void writeTree(Channel c, float[] in, int from, int x, int y, Block b, float step) {
        int n = 1 << b.s;
        if (b.s > 3) c.split(x, y, b.s, b.parts == null ? 0 : 1);
        if (b.parts != null) {
            for (int i = 0; i < 4; i++) writeTree(c, in, from, x + (i & 1) * n / 2, y + (i >> 1) * n / 2, b.parts[i], step);
            return;
        }
        int[] q = new int[n * n];
        for (int i = 0; i < q.length; i++) {
            float a = Math.abs(b.waves[i]) / (step * FINE[b.s][i]);
            int k = i == 0 ? Math.round(a) : (int) (a + 0.5f - (a < 1.5f ? DEAD + (i / n + i % n) * 0.1f / n : DEAD2));
            q[i] = b.waves[i] < 0 ? -k : k;
        }
        c.block(x, y, b.s, q);
    }

    // ------------------------------------------------------------------ the picture

    private static final float R3 = (float) Math.sqrt(1 / 3.0), R2 = (float) Math.sqrt(0.5), R6 = (float) Math.sqrt(1 / 6.0);

    /** @param rgb 0xRRGGBB, colour: whether the channels belong together, steps: how coarse each channel is rounded */
    public static byte[] pack(int[] rgb, int w, int h, boolean colour, float[] steps) {
        int pw = w + 31 & ~31, ph = h + 31 & ~31, strips = (ph + STRIP - 1) / STRIP;
        float[][] planes = new float[3][pw * ph];
        for (int y = 0; y < ph; y++) for (int x = 0; x < pw; x++) {
            int c = rgb[Math.min(y, h - 1) * w + Math.min(x, w - 1)], i = y * pw + x;
            float r = (c >> 16 & 255) - 128, g = (c >> 8 & 255) - 128, b = (c & 255) - 128;
            planes[0][i] = colour ? (r + g + b) * R3 : r;
            planes[1][i] = colour ? (r - b) * R2 : g;
            planes[2][i] = colour ? (2 * g - r - b) * R6 : b;
        }
        byte[][] parts = new byte[3 * strips][];
        IntStream.range(0, parts.length).parallel().forEach(i -> {
            int p = i / strips, top = i % strips * STRIP;
            parts[i] = write(planes[p], top * pw, pw, Math.min(STRIP, ph - top), steps[p]);
        });
        int size = 21 + 4 * parts.length;
        for (byte[] part : parts) size += part.length;
        java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(size).putInt(MAGIC).putShort((short) w).putShort((short) h).put((byte) (colour ? 1 : 0));
        for (float step : steps) out.putFloat(step);
        for (byte[] part : parts) out.putInt(part.length);
        for (byte[] part : parts) out.put(part);
        return out.array();
    }

    public static final class Size { public int width, height; }

    /** Red, green, blue and 255 for every pixel. */
    public static byte[] unpack(byte[] in, Size size) {
        java.nio.ByteBuffer head = java.nio.ByteBuffer.wrap(in);
        if (head.getInt() != MAGIC) throw new IllegalArgumentException("not a packed picture");
        int w = head.getShort(), h = head.getShort(), pw = w + 31 & ~31, ph = h + 31 & ~31, strips = (ph + STRIP - 1) / STRIP;
        size.width = w;
        size.height = h;
        boolean colour = head.get() == 1;
        float[] steps = {head.getFloat(), head.getFloat(), head.getFloat()};
        int[] at = new int[3 * strips + 1];
        at[0] = 21 + 12 * strips;
        for (int i = 0; i < 3 * strips; i++) at[i + 1] = at[i] + head.getInt();
        byte[] out = new byte[w * h * 4];
        IntStream.range(0, strips).parallel().forEach(s -> {
            int high = Math.min(STRIP, ph - s * STRIP);
            float[][] p = new float[3][pw * high];
            for (int k = 0; k < 3; k++) read(in, at[k * strips + s], pw, high, steps[k], p[k], 0);
            for (int y = 0; y < high && s * STRIP + y < h; y++) for (int x = 0, i = y * pw, o = (s * STRIP + y) * w * 4; x < w; x++, i++, o += 4) {
                float r = p[0][i], g = p[1][i], b = p[2][i];
                if (colour) {
                    float l = r * R3, c = g * R2, d = b * R6;
                    r = l + c - d;
                    g = l + 2 * d;
                    b = l - c - d;
                }
                out[o] = clip(r);
                out[o + 1] = clip(g);
                out[o + 2] = clip(b);
                out[o + 3] = -1;
            }
        });
        return out;
    }

    private static byte clip(float f) {
        int i = (int) (f + 128.5f);
        return (byte) (i < 0 ? 0 : i > 255 ? 255 : i);
    }
}
