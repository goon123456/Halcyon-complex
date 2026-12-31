package com.halcyon.repair;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * Turn the pieces until water gets from the left to every outlet on the right. Which way a piece is open is one bit each: north 1, east 2, south 4, west 8.
 * State: width, height, the row it comes in at, how many outlets, their rows, and then every tile, with 16 added if it has seized.
 */
public final class Pipes extends Puzzle {
    private static final int[][] SIZES = {{4, 3, 1}, {5, 4, 2}, {6, 4, 2}, {6, 5, 3}};
    public static final int SEIZED = 16;
    private static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};
    private final int w, h, in;
    private final int[] out, tiles, answer;

    Pipes(int level, RandomSource r) {
        w = SIZES[level][0];
        h = SIZES[level][1];
        in = r.nextInt(h);
        List<Integer> rows = new ArrayList<>();
        while (rows.size() < SIZES[level][2]) { int row = r.nextInt(h); if (!rows.contains(row)) rows.add(row); }
        out = rows.stream().mapToInt(i -> i).sorted().toArray();
        // a random tree over all of the tiles; what lies between the ends is the answer
        int[] parent = new int[w * h], tree = new int[w * h];
        Arrays.fill(parent, -1);
        List<Integer> open = new ArrayList<>(List.of(in * w));
        parent[in * w] = in * w;
        while (!open.isEmpty()) {
            int pick = r.nextFloat() < .7f ? open.size() - 1 : r.nextInt(open.size()), at = open.get(pick);
            List<Integer> free = new ArrayList<>();
            for (int d = 0; d < 4; d++) { int to = next(w, h, at, d); if (to >= 0 && parent[to] < 0) free.add(to); }
            if (free.isEmpty()) { open.remove(pick); continue; }
            int to = free.get(r.nextInt(free.size()));
            parent[to] = at;
            open.add(to);
        }
        tree[in * w] |= 8;
        for (int row : out) {
            int at = row * w + w - 1;
            tree[at] |= 2;
            for (; parent[at] != at; at = parent[at]) for (int d = 0; d < 4; d++) if (next(w, h, at, d) == parent[at]) { tree[at] |= 1 << d; tree[parent[at]] |= 1 << (d + 2) % 4; }
        }
        answer = tree.clone();
        tiles = tree;
        List<Integer> used = new ArrayList<>();
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i] != 0) used.add(i);
            else if (r.nextFloat() < .6f) { tiles[i] = r.nextInt(5) < 2 ? 5 : r.nextInt(6) == 0 ? 7 : 3; answer[i] = 0; } // leads nowhere
        }
        do for (int i = 0; i < tiles.length; i++) for (int turns = r.nextInt(4); turns > 0; turns--) tiles[i] = turn(tiles[i]); while (solved());
        for (int k = 0; k < level && !used.isEmpty(); k++) { // some have seized, but the right way round
            int i = used.remove(r.nextInt(used.size())), was = tiles[i];
            tiles[i] = answer[i] | SEIZED;
            if (solved()) tiles[i] = was;
        }
    }

    public static int next(int w, int h, int at, int d) {
        int x = at % w + DX[d], y = at / w + DY[d];
        return x < 0 || y < 0 || x >= w || y >= h ? -1 : y * w + x;
    }

    public static int turn(int mask) {
        return (mask << 1 | mask >> 3) & 15;
    }

    /** How many tiles the water has gone through to get to each, or -1 where it does not. */
    public static int[] flow(int w, int h, int in, int[] tiles) {
        int[] far = new int[w * h], queue = new int[w * h];
        Arrays.fill(far, -1);
        int from = 0, to = 0;
        if ((tiles[in * w] & 8) != 0) { far[in * w] = 0; queue[to++] = in * w; }
        while (from < to) {
            int at = queue[from++];
            for (int d = 0; d < 4; d++) {
                int n = next(w, h, at, d);
                if (n < 0 || (tiles[at] >> d & 1) == 0 || (tiles[n] >> (d + 2) % 4 & 1) == 0 || far[n] >= 0) continue;
                far[n] = far[at] + 1;
                queue[to++] = n;
            }
        }
        return far;
    }

    @Override int[] state() {
        int[] s = new int[4 + out.length + tiles.length];
        s[0] = w; s[1] = h; s[2] = in; s[3] = out.length;
        System.arraycopy(out, 0, s, 4, out.length);
        System.arraycopy(tiles, 0, s, 4 + out.length, tiles.length);
        return s;
    }

    @Override Said touch(int part, int value) {
        if (part < 0 || part >= tiles.length || tiles[part] == 0 || (tiles[part] & SEIZED) != 0) return Said.NOTHING;
        for (int i = value == 1 ? 3 : 1; i > 0; i--) tiles[part] = turn(tiles[part]);
        return Said.MOVED;
    }

    @Override boolean solved() {
        int[] far = flow(w, h, in, tiles);
        for (int row : out) if (far[row * w + w - 1] < 0 || (tiles[row * w + w - 1] & 2) == 0) return false;
        return true;
    }

    @Override int[] hint() {
        for (int i = 0; i < tiles.length; i++) if (answer[i] != 0 && (tiles[i] & 15) != answer[i]) return new int[] {i, 0};
        return null;
    }
}
