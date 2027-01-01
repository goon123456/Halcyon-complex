package com.halcyon.client;

import com.halcyon.client.Packed.Coder;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The .hmdl files of the creatures, packed to less than half. The triangles are written by walking from each to the one beside
 * it, so that the corners they share cost next to nothing, and every new corner only as what it is off from where one would
 * expect it. Places are rounded to 1/16384 of a block, which is a sixteenth of a millimetre, and turns to 1/32767.
 *
 * <p>Writing and reading are one walk, as in {@link Packed}: whoever reads passes nothing and gets back what was written.
 */
public final class PackedMesh {
    private static final int MAGIC = 0x48504D31; // HPM1
    private static final int HMDL = 0x4C444D48;
    private static final float PLACE = 16384, UV = 32768, TURN = 32767, NORMAL = 1023;

    private final Coder coder;
    private final boolean writing;

    private PackedMesh(Coder coder, boolean writing) {
        this.coder = coder;
        this.writing = writing;
    }

    // ------------------------------------------------------------------ numbers

    private boolean yes(int kind, int near, boolean value) {
        int at = 50000 + kind * 64;
        return coder.code(at + Math.min(near, 31), at + 32, at + 32, 20 + kind, value ? 1 : 0) == 1;
    }

    /** Any number, small ones cheaply. kind below 24, near 0 to 15: how large it will be at a guess. */
    private int number(int kind, int near, int value) {
        int zig = value << 1 ^ value >> 31, size = 32 - Integer.numberOfLeadingZeros(zig), base = kind * 1024, k = 0;
        for (; k < 32; k++) if (coder.code(base + near * 33 + k, base + 600 + k, base + 600 + k, kind & 15, size > k ? 1 : 0) == 0) break;
        if (k < 2) return k == 0 ? 0 : -1;
        int got = 1;
        for (int b = k - 2; b >= 0; b--) {
            int bit = zig >> b & 1;
            // the highest two and the sign are worth learning, the rest is noise
            if (b >= k - 3 || b == 0) bit = coder.code(base + 640 + k * 8 + (b == 0 ? 6 : got & 3), base + 640 + k * 8 + (b == 0 ? 7 : 4), base + 640 + k * 8 + (b == 0 ? 7 : 4), 16 + (b == 0 ? 1 : 0), bit);
            else bit = coder.bit(32768, bit);
            got = got << 1 | bit;
        }
        return got >>> 1 ^ -(got & 1);
    }

    private static int size(int n) { return Math.min(15, 32 - Integer.numberOfLeadingZeros(Math.abs(n))); }

    // ------------------------------------------------------------------ the corners

    /** A place with its direction and the bones that hold it: 3 of place, 2 of direction, then bones and weights. */
    private final List<int[]> points = new ArrayList<>();
    /** What the file calls a vertex: the point, u, v. */
    private final List<int[]> corners = new ArrayList<>();
    /** The latest corner of each point, and of each corner the one its point had before. */
    private int[] latest = new int[1024], earlier = new int[1024], count = new int[1024];
    private final int[] off = new int[8];

    private int guessed(int kind, int which, int guess, int value) {
        int d = number(kind, off[which], value - guess);
        off[which] = size(d) + off[which] + 1 >> 1;
        return guess + d;
    }

    private static int[] fold(float x, float y, float z) {
        float sum = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (sum < 1e-9f) return new int[] {0, 0};
        x /= sum;
        y /= sum;
        if (z < 0) {
            float a = (1 - Math.abs(y)) * (x < 0 ? -1 : 1), b = (1 - Math.abs(x)) * (y < 0 ? -1 : 1);
            x = a;
            y = b;
        }
        return new int[] {Math.round(x * NORMAL), Math.round(y * NORMAL)};
    }

    private static float[] unfold(int a, int b) {
        float x = a / NORMAL, y = b / NORMAL, z = 1 - Math.abs(x) - Math.abs(y);
        if (z < 0) {
            float u = (1 - Math.abs(y)) * (x < 0 ? -1 : 1), v = (1 - Math.abs(x)) * (y < 0 ? -1 : 1);
            x = u;
            y = v;
        }
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / l, y / l, z / l};
    }

    /** A point nobody had yet, beside a and b and across from c; they are -1 where there is none. */
    private int point(int a, int b, int c, int[] value) {
        int[] p = new int[13], pa = a < 0 ? p : points.get(a), pb = b < 0 ? pa : points.get(b), pc = c < 0 ? null : points.get(c);
        for (int i = 0; i < 3; i++) p[i] = guessed(pc == null ? 1 : 0, i, pc == null ? pa[i] : pa[i] + pb[i] - pc[i], value == null ? 0 : value[i]);
        int[] n = {0, 0};
        if (a >= 0) {
            float[] u = unfold(pa[3], pa[4]), v = unfold(pb[3], pb[4]);
            n = fold(u[0] + v[0], u[1] + v[1], u[2] + v[2]);
        }
        for (int i = 0; i < 2; i++) p[3 + i] = guessed(2, 3 + i, n[i], value == null ? 0 : value[3 + i]);
        int[] like = null;
        if (a >= 0) {
            if (yes(0, 0, value != null && Arrays.equals(value, 5, 13, pa, 5, 13))) like = pa;
            else if (b >= 0 && yes(0, 1, value != null && Arrays.equals(value, 5, 13, pb, 5, 13))) like = pb;
        }
        if (like != null) System.arraycopy(like, 5, p, 5, 8);
        else for (int i = 0; i < 4; i++) {
            p[5 + i] = pa[5 + i];
            if (!yes(1 + i, a < 0 ? 1 : 0, value != null && value[5 + i] == pa[5 + i])) p[5 + i] = number(3, i, value == null ? 0 : value[5 + i]);
            int guess = p[5 + i] == pa[5 + i] && a >= 0 ? pa[9 + i] + (pb[5 + i] == p[5 + i] ? pb[9 + i] : pa[9 + i]) >> 1 : 0;
            p[9 + i] = guess + number(4, i + (guess == 0 ? 4 : 0), value == null ? 0 : value[9 + i] - guess);
        }
        int at = points.size();
        if (at == latest.length) {
            latest = Arrays.copyOf(latest, at * 2);
            count = Arrays.copyOf(count, at * 2);
        }
        latest[at] = -1;
        count[at] = 0;
        points.add(p);
        return points.size() - 1;
    }

    /** Which of the corners at a point: the one expected, another one it has, or a new one. */
    private int corner(int point, int expected, int gu, int gv, boolean straight, int[] value, Map<Long, Integer> made) {
        int is = value == null ? -1 : made.getOrDefault((long) value[0] << 32 | value[1] & 0xFFFFFFFFL, -1), tried = 0;
        if (expected >= 0) {
            if (yes(5, 0, is == expected)) return expected;
            tried = 1;
        }
        for (int i = latest[point]; i >= 0; i = earlier[i]) {
            if (i == expected) continue;
            if (yes(6, tried * 4 + Math.min(3, count[point]), is == i)) return i;
            tried = Math.min(7, tried + 1);
        }
        int[] c = {point, guessed(straight ? 5 : 6, 5, gu, value == null ? 0 : value[0]), guessed(straight ? 5 : 6, 6, gv, value == null ? 0 : value[1])};
        int at = corners.size();
        if (at == earlier.length) earlier = Arrays.copyOf(earlier, at * 2);
        earlier[at] = latest[point];
        latest[point] = at;
        count[point]++;
        corners.add(c);
        return at;
    }

    // ------------------------------------------------------------------ the triangles

    /** The sides of triangles that were walked over, each from one point to another. */
    private static final class Sides {
        final long[] in;

        Sides(int most) { in = new long[Integer.highestOneBit(Math.max(4, most)) * 4]; }

        private int find(long side) {
            int i = (int) ((side + 1) * 0x9E3779B97F4A7C15L >>> 40) & in.length - 1;
            while (in[i] != 0 && in[i] != side + 1) i = i + 1 & in.length - 1;
            return i;
        }

        boolean contains(long side) { return in[find(side)] != 0; }
        void add(long side) { in[find(side)] = side + 1; }
    }

    private static long side(int a, int b) { return (long) a << 32 | b; }

    /** For writing: the points, the corners and the triangles as they should become. */
    private record Given(int[][] points, int[][] corners, int[] index) {}

    private int[] triangles(int count, Given given, int[] pointNow, List<Map<Long, Integer>> made) {
        int[] out = new int[count * 3];
        int done = 0, next = 0;
        boolean[] gone = new boolean[count];
        Map<Long, List<Integer>> beside = new HashMap<>();
        if (writing) for (int t = 0; t < count; t++) for (int k = 0; k < 3; k++)
            beside.computeIfAbsent(side(given.corners[given.index[t * 3 + k]][0], given.corners[given.index[t * 3 + (k + 1) % 3]][0]), x -> new ArrayList<>(2)).add(t);
        Sides sides = new Sides(count * 3);
        int[] gates = new int[count * 15 + 5]; // five numbers each, the latest last: from corner, to corner, the corner across; for writing also the two points as given
        int open = 0;
        while (done < count) {
            boolean walk = open > 0;
            if (walk) open -= 5;
            int[] tri = new int[3], is = new int[3]; // is: the corners as given
            if (!walk) {
                if (writing) {
                    while (gone[next]) next++;
                    gone[next] = true;
                    System.arraycopy(given.index, next * 3, is, 0, 3);
                }
                int[] p = {-1, -1, -1};
                for (int k = 0; k < 3; k++) {
                    int old = writing ? pointNow[given.corners[is[k]][0]] : 0, near = k == 0 ? points.size() - 1 : p[k - 1];
                    if (yes(7, k, old < 0)) p[k] = point(near, k == 2 ? p[0] : -1, -1, writing ? given.points[given.corners[is[k]][0]] : null);
                    else p[k] = near + number(7, k, old - near);
                    if (writing) pointNow[given.corners[is[k]][0]] = p[k];
                    int[] from = k == 0 ? corners.isEmpty() ? new int[3] : corners.getLast() : corners.get(tri[k - 1]);
                    tri[k] = corner(p[k], -1, from[1], from[2], false, uv(given, is[k]), at(made, p[k]));
                    note(made, p[k], given, is[k], tri[k]);
                }
            } else {
                int a = gates[open], b = gates[open + 1], c = gates[open + 2], ga = gates[open + 3], gb = gates[open + 4], pa = corners.get(a)[0], pb = corners.get(b)[0];
                if (sides.contains(side(pb, pa))) continue;
                int t = -1, first = 0;
                if (writing) for (int x : beside.getOrDefault(side(gb, ga), List.of())) if (!gone[x]) { t = x; break; }
                if (!yes(8, 0, t >= 0)) continue;
                int pd = -1;
                if (writing) {
                    gone[t] = true;
                    while (given.corners[given.index[t * 3 + first]][0] != gb || given.corners[given.index[t * 3 + (first + 1) % 3]][0] != ga) first++;
                    for (int k = 0; k < 3; k++) is[k] = given.index[t * 3 + (first + k) % 3];
                    pd = pointNow[given.corners[is[2]][0]];
                }
                int[] cc = corners.get(c);
                if (yes(9, 0, pd < 0)) pd = point(pa, pb, cc[0], writing ? given.points[given.corners[is[2]][0]] : null);
                else {
                    int rank = 0, got = -1;
                    for (int o = open - 5; o >= 0; o -= 5) {
                        for (int k = 0; k < 2; k++) {
                            int p = corners.get(gates[o + k])[0];
                            if (p == pa || p == pb) continue;
                            if (yes(10, rank, p == pd)) { got = p; break; }
                            rank++;
                        }
                        if (got >= 0 || rank > 14) break;
                    }
                    pd = got >= 0 ? got : pa + number(8, 0, pd - pa);
                }
                if (writing) pointNow[given.corners[is[2]][0]] = pd;
                int[] ca = corners.get(a), cb = corners.get(b);
                tri[0] = corner(pb, b, cb[1], cb[2], false, uv(given, is[0]), at(made, pb));
                note(made, pb, given, is[0], tri[0]);
                tri[1] = corner(pa, a, ca[1], ca[2], false, uv(given, is[1]), at(made, pa));
                note(made, pa, given, is[1], tri[1]);
                boolean straight = tri[0] == b && tri[1] == a;
                int[] u = corners.get(tri[0]), v = corners.get(tri[1]);
                tri[2] = corner(pd, -1, straight ? u[1] + v[1] - cc[1] : u[1] + v[1] >> 1, straight ? u[2] + v[2] - cc[2] : u[2] + v[2] >> 1, straight, uv(given, is[2]), at(made, pd));
                note(made, pd, given, is[2], tri[2]);
            }
            for (int k = 0; k < 3; k++) {
                int a = tri[k], b = tri[(k + 1) % 3];
                sides.add(side(corners.get(a)[0], corners.get(b)[0]));
                gates[open++] = a;
                gates[open++] = b;
                gates[open++] = tri[(k + 2) % 3];
                gates[open++] = writing ? given.corners[is[k]][0] : 0;
                gates[open++] = writing ? given.corners[is[(k + 1) % 3]][0] : 0;
            }
            System.arraycopy(tri, 0, out, done++ * 3, 3);
        }
        return out;
    }

    private int[] uv(Given given, int corner) { return writing ? new int[] {given.corners[corner][1], given.corners[corner][2]} : null; }

    private Map<Long, Integer> at(List<Map<Long, Integer>> made, int point) {
        if (!writing) return Map.of();
        while (made.size() <= point) made.add(new HashMap<>(2));
        return made.get(point);
    }

    private void note(List<Map<Long, Integer>> made, int point, Given given, int corner, int now) {
        if (writing) at(made, point).put((long) given.corners[corner][1] << 32 | given.corners[corner][2] & 0xFFFFFFFFL, now);
    }

    // ------------------------------------------------------------------ the movements

    private void clip(float[] data, int frames, int wide) {
        int[] now = new int[wide], before = new int[wide], near = new int[wide];
        for (int f = 0; f < frames; f++) for (int i = 0; i < wide; i++) {
            float scale = i < 3 ? PLACE * 4 : TURN;
            int guess = f < 2 ? now[i] : 2 * now[i] - before[i], kind = i < 3 ? 9 : f == 0 ? 10 : 11;
            int d = number(kind, near[i], writing ? Math.round(data[f * wide + i] * scale) - guess : 0);
            near[i] = size(d) + near[i] + 1 >> 1;
            before[i] = now[i];
            now[i] = guess + d;
            data[f * wide + i] = now[i] / scale;
        }
    }

    // ------------------------------------------------------------------ the file

    private static void name(ByteBuffer in, ByteBuffer out) {
        short n = in.getShort();
        out.putShort(n);
        for (int i = 0; i < n; i++) out.put(in.get());
    }

    /** From an .hmdl; what comes out begins with everything that is not worth packing. */
    public static byte[] pack(byte[] hmdl) {
        ByteBuffer in = ByteBuffer.wrap(hmdl).order(ByteOrder.LITTLE_ENDIAN), head = ByteBuffer.allocate(hmdl.length + 64).order(ByteOrder.LITTLE_ENDIAN);
        if (in.getInt() != HMDL) throw new IllegalArgumentException("not a creature file");
        head.putInt(MAGIC).putInt(hmdl.length);
        int bones = in.getInt();
        head.putInt(bones);
        for (int i = 0; i < bones; i++) {
            name(in, head);
            for (int k = 0; k < 14; k++) head.put(in.get());
        }
        int vertices = in.getInt();
        Map<List<Integer>, Integer> known = new HashMap<>();
        List<int[]> points = new ArrayList<>();
        int[][] corners = new int[vertices][];
        for (int i = 0; i < vertices; i++) {
            float[] f = new float[8];
            for (int k = 0; k < 8; k++) f[k] = in.getFloat();
            int[] n = fold(f[3], f[4], f[5]), p = {Math.round(f[0] * PLACE), Math.round(f[1] * PLACE), Math.round(f[2] * PLACE), n[0], n[1], 0, 0, 0, 0, 0, 0, 0, 0};
            for (int k = 0; k < 8; k++) p[5 + k] = in.get() & 255;
            Integer old = known.putIfAbsent(Arrays.stream(p).boxed().toList(), points.size());
            if (old == null) points.add(p);
            corners[i] = new int[] {old == null ? points.size() - 1 : old, Math.round(f[6] * UV), Math.round(f[7] * UV)};
        }
        Packed.Writer writer = new Packed.Writer();
        PackedMesh mesh = new PackedMesh(writer, true);
        int[] now = new int[points.size()];
        Arrays.fill(now, -1);
        List<Map<Long, Integer>> made = new ArrayList<>();
        int groups = in.getInt();
        head.putInt(groups);
        for (int g = 0; g < groups; g++) {
            name(in, head);
            int count = in.getInt();
            head.putInt(count);
            int[] index = new int[count * 3];
            for (int i = 0; i < index.length; i++) index[i] = in.getInt();
            mesh.triangles(count, new Given(points.toArray(int[][]::new), corners, index), now, made);
        }
        int clips = in.getInt();
        head.putInt(clips);
        for (int c = 0; c < clips; c++) {
            name(in, head);
            head.putFloat(in.getFloat()).put(in.get()).putFloat(in.getFloat());
            int frames = in.getInt(), wide = 3 + 4 * bones;
            head.putInt(frames);
            float[] data = new float[frames * wide];
            for (int i = 0; i < data.length; i++) data[i] = in.getFloat();
            mesh.clip(data, frames, wide);
        }
        byte[] body = writer.end();
        return ByteBuffer.allocate(head.position() + body.length).put(head.array(), 0, head.position()).put(body).array();
    }

    /** An .hmdl again. Its corners are in another order, and so are the triangles of each group. */
    public static byte[] unpack(byte[] packed) throws IOException {
        ByteBuffer head = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        if (head.getInt() != MAGIC) throw new IOException("not a packed creature file");
        ByteBuffer out = ByteBuffer.allocate(head.getInt() + 64).order(ByteOrder.LITTLE_ENDIAN);
        // first past the head, which says how much of everything there is
        int start = head.position(), bones = head.getInt();
        for (int i = 0; i < bones; i++) skip(head, 14);
        int groupsAt = head.position(), groups = head.getInt();
        for (int g = 0; g < groups; g++) skip(head, 4);
        int clipsAt = head.position(), clips = head.getInt();
        for (int c = 0; c < clips; c++) skip(head, 13);
        PackedMesh mesh = new PackedMesh(new Packed.Reader(packed, head.position()), false);

        head.position(start);
        out.putInt(HMDL).putInt(head.getInt());
        for (int i = 0; i < bones; i++) {
            name(head, out);
            for (int k = 0; k < 14; k++) out.put(head.get());
        }
        head.position(groupsAt + 4);
        int[][] index = new int[groups][];
        int[] namesAt = new int[groups];
        for (int g = 0; g < groups; g++) {
            namesAt[g] = head.position();
            skip(head, 0);
            index[g] = mesh.triangles(head.getInt(), null, null, null);
        }
        out.putInt(mesh.corners.size());
        for (int[] c : mesh.corners) {
            int[] p = mesh.points.get(c[0]);
            for (int k = 0; k < 3; k++) out.putFloat(p[k] / PLACE);
            for (float n : unfold(p[3], p[4])) out.putFloat(n);
            out.putFloat(c[1] / UV).putFloat(c[2] / UV);
            for (int k = 0; k < 8; k++) out.put((byte) p[5 + k]);
        }
        out.putInt(groups);
        for (int g = 0; g < groups; g++) {
            head.position(namesAt[g]);
            name(head, out);
            out.putInt(index[g].length / 3);
            for (int i : index[g]) out.putInt(i);
        }
        head.position(clipsAt);
        out.putInt(head.getInt());
        for (int c = 0; c < clips; c++) {
            name(head, out);
            out.putFloat(head.getFloat()).put(head.get()).putFloat(head.getFloat());
            int frames = head.getInt(), wide = 3 + 4 * bones;
            out.putInt(frames);
            float[] data = new float[frames * wide];
            mesh.clip(data, frames, wide);
            for (float f : data) out.putFloat(f);
        }
        return Arrays.copyOf(out.array(), out.position());
    }

    private static void skip(ByteBuffer in, int more) {
        in.position(in.position() + 2 + in.getShort(in.position()) + more);
    }
}
