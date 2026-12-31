package com.halcyon.client;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Makes a mesh with fewer triangles out of a creature's own vertices, for when it is further off. It pulls corners together where that changes the shape
 * least, never opens a seam of the texture, and leaves the vertices as they are: only which of them are joined is new.
 */
final class Coarser {
    /** @param index the triangles of every group  @param used every vertex that is still in one of them  @param triangles how many are left */
    record Level(Map<String, int[]> index, int[] used, int triangles) {}
    private record Pull(double cost, int from, int to, int a, int b) implements Comparable<Pull> {
        @Override public int compareTo(Pull o) { return Double.compare(cost, o.cost); }
    }

    private static final int LEAST = 240;

    private final float[] vertex;
    private final int[] place; // of every vertex, the first one that is at the same point
    private final int[] corner; // three vertices a triangle, or -1 where it is gone
    private final String[] group;
    private final int[] of;
    private final IntArrayList[] round;
    private final double[][] bend;
    private final boolean[] fixed;
    private final int[] stamp;
    private final PriorityQueue<Pull> next = new PriorityQueue<>();
    private int left;

    private Coarser(float[] vertex, Map<String, int[]> groups) {
        this.vertex = vertex;
        int n = vertex.length / 8;
        place = new int[n];
        record At(float x, float y, float z) {}
        Map<At, Integer> first = new HashMap<>(n * 2);
        for (int i = 0; i < n; i++) {
            Integer had = first.putIfAbsent(new At(vertex[i * 8] + 0f, vertex[i * 8 + 1] + 0f, vertex[i * 8 + 2] + 0f), i);
            place[i] = had == null ? i : had;
        }
        int total = groups.values().stream().mapToInt(i -> i.length).sum(), at = 0, g = 0;
        corner = new int[total];
        of = new int[total / 3];
        group = groups.keySet().toArray(new String[0]);
        round = new IntArrayList[n];
        bend = new double[n][];
        fixed = new boolean[n];
        stamp = new int[n];
        int[] whose = new int[n];
        for (String name : group) {
            g++;
            for (int i : groups.get(name)) {
                corner[at] = i;
                of[at / 3] = g - 1;
                int p = place[i];
                if (whose[p] != 0 && whose[p] != g) fixed[p] = true; // where two groups meet they have to go on meeting
                whose[p] = g;
                if (round[p] == null) { round[p] = new IntArrayList(8); bend[p] = new double[10]; }
                round[p].add(at++ / 3);
            }
        }
        for (int t = 0; t < of.length; t++) {
            int a = p(t, 0), b = p(t, 1), c = p(t, 2);
            if (a == b || b == c || c == a) { corner[t * 3] = -1; continue; }
            left++;
            double[] m = normal(a, b, c);
            double area = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
            if (area < 1e-14) continue;
            for (int k = 0; k < 3; k++) { m[k] /= area; }
            for (int k = 0; k < 3; k++) plane(bend[p(t, k)], m, p(t, k), area);
        }
        for (int t = 0; t < of.length; t++) if (corner[t * 3] >= 0) for (int k = 0; k < 3; k++) { // seams of the texture and open rims keep their line
            int a = corner[t * 3 + k], b = corner[t * 3 + (k + 1) % 3], pa = place[a], pb = place[b];
            boolean whole = false;
            for (int o : round[pa]) if (o != t && corner[o * 3] >= 0) for (int j = 0; j < 3; j++) if (corner[o * 3 + j] == b && corner[o * 3 + (j + 1) % 3] == a) whole = true;
            if (whole) continue;
            double[] m = normal(p(t, 0), p(t, 1), p(t, 2)), e = {x(pb, 0) - x(pa, 0), x(pb, 1) - x(pa, 1), x(pb, 2) - x(pa, 2)};
            double[] s = {m[1] * e[2] - m[2] * e[1], m[2] * e[0] - m[0] * e[2], m[0] * e[1] - m[1] * e[0]};
            double size = Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]), long2 = e[0] * e[0] + e[1] * e[1] + e[2] * e[2];
            if (size < 1e-14) continue;
            for (int j = 0; j < 3; j++) s[j] /= size;
            plane(bend[pa], s, pa, long2);
            plane(bend[pb], s, pa, long2);
        }
        for (int p = 0; p < n; p++) if (round[p] != null) offer(p);
    }

    private float x(int v, int axis) { return vertex[v * 8 + axis]; }
    private int p(int t, int k) { return place[corner[t * 3 + k]]; }

    private double[] normal(int a, int b, int c) {
        double ux = x(b, 0) - x(a, 0), uy = x(b, 1) - x(a, 1), uz = x(b, 2) - x(a, 2), vx = x(c, 0) - x(a, 0), vy = x(c, 1) - x(a, 1), vz = x(c, 2) - x(a, 2);
        return new double[] {uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx};
    }

    private void plane(double[] q, double[] m, int on, double weight) {
        double d = -(m[0] * x(on, 0) + m[1] * x(on, 1) + m[2] * x(on, 2)), a = m[0], b = m[1], c = m[2];
        double[] add = {a * a, a * b, a * c, a * d, b * b, b * c, b * d, c * c, c * d, d * d};
        for (int i = 0; i < 10; i++) q[i] += add[i] * weight;
    }

    private double cost(int from, int to) {
        double x = x(to, 0), y = x(to, 1), z = x(to, 2), sum = 0;
        for (int i = 0; i < 2; i++) {
            double[] q = bend[i == 0 ? from : to];
            sum += q[0] * x * x + 2 * q[1] * x * y + 2 * q[2] * x * z + 2 * q[3] * x + q[4] * y * y + 2 * q[5] * y * z + 2 * q[6] * y + q[7] * z * z + 2 * q[8] * z + q[9];
        }
        double dx = x - x(from, 0), dy = y - x(from, 1), dz = z - x(from, 2), far = dx * dx + dy * dy + dz * dz;
        return Math.max(sum, 0) + far * far * 1e-3; // on what is flat the short ones go first
    }

    private IntArrayList beside(int p) {
        IntArrayList found = new IntArrayList();
        for (int t : round[p]) if (corner[t * 3] >= 0) for (int k = 0; k < 3; k++) if (p(t, k) != p && !found.contains(p(t, k))) found.add(p(t, k));
        return found;
    }

    /** The cheapest way each corner can go. */
    private void offer(int p) {
        if (fixed[p]) return;
        for (int q : beside(p)) next.add(new Pull(cost(p, q), p, q, stamp[p], stamp[q]));
    }

    private boolean pull(int from, int to) {
        int[] was = new int[8], is = new int[8];
        int known = 0, gone = 0;
        for (int t : round[from]) {
            if (corner[t * 3] < 0) continue;
            int a = -1, b = -1;
            for (int k = 0; k < 3; k++) { if (p(t, k) == from) a = corner[t * 3 + k]; if (p(t, k) == to) b = corner[t * 3 + k]; }
            if (b < 0) continue;
            gone++;
            boolean had = false;
            for (int i = 0; i < known; i++) if (was[i] == a) had = true;
            if (!had && known < 8) { was[known] = a; is[known++] = b; }
        }
        int common = 0;
        IntArrayList mine = beside(from), theirs = beside(to);
        for (int q : mine) if (theirs.contains(q)) common++;
        if (gone == 0 || common != gone) return false; // it would fold up on itself
        for (int t : round[from]) {
            if (corner[t * 3] < 0 || p(t, 0) == to || p(t, 1) == to || p(t, 2) == to) continue;
            int[] now = new int[3];
            boolean maps = false;
            for (int k = 0; k < 3; k++) {
                now[k] = p(t, k);
                if (now[k] != from) continue;
                now[k] = to;
                for (int i = 0; i < known; i++) if (was[i] == corner[t * 3 + k]) maps = true;
            }
            if (!maps) return false; // across a seam of the texture
            double[] m = normal(p(t, 0), p(t, 1), p(t, 2)), n = normal(now[0], now[1], now[2]);
            double dot = m[0] * n[0] + m[1] * n[1] + m[2] * n[2], a = m[0] * m[0] + m[1] * m[1] + m[2] * m[2], b = n[0] * n[0] + n[1] * n[1] + n[2] * n[2];
            if (dot <= 0.3 * Math.sqrt(a * b)) return false;
        }
        for (int t : round[from]) {
            if (corner[t * 3] < 0) continue;
            if (p(t, 0) == to || p(t, 1) == to || p(t, 2) == to) { corner[t * 3] = -1; left--; continue; }
            for (int k = 0; k < 3; k++) if (p(t, k) == from) for (int i = 0; i < known; i++) if (was[i] == corner[t * 3 + k]) { corner[t * 3 + k] = is[i]; break; }
            round[to].add(t);
        }
        round[from].clear();
        round[to].removeIf(t -> corner[t * 3] < 0);
        for (int i = 0; i < 10; i++) bend[to][i] += bend[from][i];
        stamp[from]++;
        stamp[to]++;
        offer(to);
        for (int q : beside(to)) if (!fixed[q]) next.add(new Pull(cost(q, to), q, to, stamp[q], stamp[to]));
        return true;
    }

    private Level level() {
        IntArrayList[] lists = new IntArrayList[group.length];
        Arrays.setAll(lists, i -> new IntArrayList());
        boolean[] in = new boolean[place.length];
        for (int t = 0; t < of.length; t++) if (corner[t * 3] >= 0) for (int k = 0; k < 3; k++) {
            lists[of[t]].add(corner[t * 3 + k]);
            in[corner[t * 3 + k]] = true;
        }
        Map<String, int[]> index = new LinkedHashMap<>();
        for (int i = 0; i < group.length; i++) index.put(group[i], lists[i].toIntArray());
        IntArrayList used = new IntArrayList();
        for (int i = 0; i < in.length; i++) if (in[i]) used.add(i);
        return new Level(index, used.toIntArray(), left);
    }

    /** Each has about half of the one before it, as far as that goes. */
    static Level[] levels(float[] vertex, Map<String, int[]> groups, int most) {
        Coarser c = new Coarser(vertex, groups);
        java.util.List<Level> made = new java.util.ArrayList<>();
        for (int want = c.left / 2; made.size() < most && want >= LEAST; want /= 2) {
            while (c.left > want && !c.next.isEmpty()) {
                Pull p = c.next.poll();
                if (c.stamp[p.from] != p.a || c.stamp[p.to] != p.b || c.round[p.from].isEmpty()) continue;
                c.pull(p.from, p.to);
            }
            if (c.left > want * 1.6) break;
            made.add(c.level());
        }
        return made.toArray(new Level[0]);
    }
}
