package com.halcyon.client.blood;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Blood lying on blocks. It is cut to the exact surfaces it covers and folds over edges and into corners. */
final class Decal {
    enum Form { MARK, POOL, RUN }

    final Vec3 at, n, t, b;
    final double hu, hv;
    final Atlas cell;
    final Form form;
    final float kind;
    float opacity = 1;
    /** Ticks for it to spread to its full size, and ticks for it to dry most of the way. */
    float grow = 3, dries = 1500;
    /** How far it spreads in the end, 0 to 1. */
    float reach = 1;
    float age;
    /** Ticks before it is there at all. */
    int delay;
    long bucket;
    boolean gone;

    float[] vertex = new float[0]; // x y z (from `at`), u v, nx ny nz
    int[] light = new int[0];
    int lightDir;
    double radius;
    private final List<BlockPos> support = new ArrayList<>();
    private final List<BlockState> states = new ArrayList<>();

    /** t is the texture's +u direction. +v is n x t, so a run must be given t so that +v points down. */
    Decal(Vec3 at, Vec3 n, Vec3 t, double hu, double hv, Atlas cell, Form form, float kind) {
        this.at = at;
        this.n = n;
        t = t.subtract(n.scale(t.dot(n)));
        this.t = t.lengthSqr() < 1e-6 ? any(n) : t.normalize();
        this.b = n.cross(this.t);
        this.hu = hu;
        this.hv = hv;
        this.cell = cell;
        this.form = form;
        this.kind = kind;
        this.radius = Math.hypot(hu, hv);
    }

    static Vec3 any(Vec3 n) {
        return (Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(n).normalize();
    }

    float spread(float partial) {
        float k = Mth.clamp((age + partial) / grow, 0, 1);
        return reach * (form == Form.RUN ? (float) Math.pow(k, 0.55) : 1 - (1 - k) * (1 - k) * (1 - k));
    }

    float wet() {
        return (float) Math.exp(-age / dries);
    }

    // ------------------------------------------------------------------ cutting it to the blocks

    boolean build(Level level) {
        support.clear();
        states.clear();
        List<float[]> quads = new ArrayList<>();
        double ex = Math.abs(t.x) * hu + Math.abs(b.x) * hv, ey = Math.abs(t.y) * hu + Math.abs(b.y) * hv, ez = Math.abs(t.z) * hu + Math.abs(b.z) * hv;
        double pad = form == Form.MARK ? 0.12 : 0.02;
        BlockPos from = BlockPos.containing(at.x - ex - pad, at.y - ey - pad, at.z - ez - pad), to = BlockPos.containing(at.x + ex + pad, at.y + ey + pad, at.z + ez + pad);
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            BlockState state = level.getBlockState(p);
            if (state.isAir() || state.getCollisionShape(level, p).isEmpty()) continue;
            int had = quads.size();
            for (AABB box : state.getShape(level, p).toAabbs()) for (Direction d : Direction.values()) face(level, p.immutable(), box, d, quads);
            if (quads.size() > had) {
                support.add(p.immutable());
                states.add(state);
            }
        }
        vertex = new float[quads.size() * 32];
        for (int i = 0; i < quads.size(); i++) System.arraycopy(quads.get(i), 0, vertex, i * 32, 32);
        relight(level);
        return vertex.length > 0;
    }

    private void face(Level level, BlockPos p, AABB box, Direction d, List<float[]> out) {
        Vec3 nf = Vec3.atLowerCornerOf(d.getNormal());
        double along = nf.dot(n);
        if (along < -0.1) return;
        boolean edge = switch (d) {
            case DOWN -> box.minY <= 1e-4;
            case UP -> box.maxY >= 1 - 1e-4;
            case NORTH -> box.minZ <= 1e-4;
            case SOUTH -> box.maxZ >= 1 - 1e-4;
            case WEST -> box.minX <= 1e-4;
            case EAST -> box.maxX >= 1 - 1e-4;
        };
        if (edge) {
            BlockPos q = p.relative(d);
            BlockState next = level.getBlockState(q);
            if (next.canOcclude() && Block.isFaceFull(next.getShape(level, q), d.getOpposite())) return;
        }
        Vec3 lo = new Vec3(p.getX() + box.minX, p.getY() + box.minY, p.getZ() + box.minZ), hi = new Vec3(p.getX() + box.maxX, p.getY() + box.maxY, p.getZ() + box.maxZ);
        Vec3[] c = new Vec3[4];
        Direction.Axis axis = d.getAxis();
        double fixed = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hi.get(axis) : lo.get(axis);
        for (int i = 0; i < 4; i++) {
            boolean a = i == 1 || i == 2, e = i >= 2;
            c[i] = switch (axis) {
                case X -> new Vec3(fixed, a ? hi.y : lo.y, e ? hi.z : lo.z);
                case Y -> new Vec3(a ? hi.x : lo.x, fixed, e ? hi.z : lo.z);
                case Z -> new Vec3(a ? hi.x : lo.x, e ? hi.y : lo.y, fixed);
            };
        }
        Vec3 mid = c[0].add(c[2]).scale(0.5).subtract(at);
        double depth = -mid.dot(n); // how far below the surface it was thrown at
        double fu = nf.dot(t), fv = nf.dot(b);
        if (along > 0.5) {
            if (Math.abs(depth) > (form == Form.MARK ? 0.30 : 0.07)) return;
        } else {
            // A side: over the edge and down, or up a wall it ran into. Never the far side of something.
            double out2 = mid.dot(nf);
            if (depth > 0 ? out2 < 0 : out2 > 0) return;
            if (form != Form.MARK && depth < 0) return;
        }
        // Lay the face flat beside the surface: x y z, and where that is on the shape.
        double[][] poly = new double[4][];
        for (int i = 0; i < 4; i++) {
            Vec3 r = c[i].subtract(at);
            double h = along > 0.5 ? 0 : -r.dot(n);
            poly[i] = new double[] {r.x, r.y, r.z, (r.dot(t) + fu * h) / hu, (r.dot(b) + fv * h) / hv};
        }
        for (int side = 0; side < 4 && poly.length >= 3; side++) poly = clip(poly, 3 + side / 2, side % 2 == 0 ? 1 : -1);
        for (int i = 1; i + 1 < poly.length; i += 2) {
            double[][] q = {poly[0], poly[i], poly[i + 1], poly[Math.min(i + 2, poly.length - 1)]};
            float[] v = new float[32];
            for (int k = 0; k < 4; k++) {
                double lift = 0.0025;
                v[k * 8] = (float) (q[k][0] + nf.x * lift);
                v[k * 8 + 1] = (float) (q[k][1] + nf.y * lift);
                v[k * 8 + 2] = (float) (q[k][2] + nf.z * lift);
                v[k * 8 + 3] = cell.u((float) q[k][3]);
                v[k * 8 + 4] = cell.v((float) q[k][4]);
                v[k * 8 + 5] = (float) nf.x;
                v[k * 8 + 6] = (float) nf.y;
                v[k * 8 + 7] = (float) nf.z;
            }
            out.add(v);
        }
    }

    /** Keeps the part of a polygon where sign * p[axis] <= 1. */
    static double[][] clip(double[][] poly, int axis, int sign) {
        List<double[]> out = new ArrayList<>(8);
        for (int i = 0; i < poly.length; i++) {
            double[] p = poly[i], q = poly[(i + 1) % poly.length];
            double dp = 1 - sign * p[axis], dq = 1 - sign * q[axis];
            if (dp >= 0) out.add(p);
            if (dp >= 0 != dq >= 0) {
                double k = dp / (dp - dq);
                double[] m = new double[p.length];
                for (int j = 0; j < m.length; j++) m[j] = p[j] + (q[j] - p[j]) * k;
                out.add(m);
            }
        }
        return out.toArray(new double[0][]);
    }

    // ------------------------------------------------------------------ keeping it true

    /** False once there is nothing left to lie on. */
    boolean check(Level level) {
        for (int i = 0; i < support.size(); i++)
            if (level.getBlockState(support.get(i)) != states.get(i)) return build(level);
        return true;
    }

    private int seen;

    /** Whether a lamp was lit or put out near it since it was last lit. One lookup, so it can be asked often. */
    boolean lightChanged(Level level) {
        return LevelRenderer.getLightColor(level, BlockPos.containing(at.add(n.scale(0.5)))) != seen;
    }

    void relight(Level level) {
        seen = LevelRenderer.getLightColor(level, BlockPos.containing(at.add(n.scale(0.5))));
        int count = vertex.length / 8;
        light = new int[count];
        for (int i = 0; i < count; i++) {
            int o = i * 8;
            light[i] = smooth(level, at.x + vertex[o] + vertex[o + 5] * 0.5, at.y + vertex[o + 1] + vertex[o + 6] * 0.5, at.z + vertex[o + 2] + vertex[o + 7] * 0.5);
        }
        lightDir = direction(level, at.add(n.scale(0.3)));
    }

    /** Light between the blocks, so that it does not change in steps. */
    static int smooth(Level level, double x, double y, double z) {
        double fx = x - 0.5, fy = y - 0.5, fz = z - 0.5;
        int x0 = Mth.floor(fx), y0 = Mth.floor(fy), z0 = Mth.floor(fz);
        double block = 0, sky = 0, sum = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 8; i++) {
            int ix = i & 1, iy = i >> 1 & 1, iz = i >> 2;
            double w = (ix == 0 ? 1 - (fx - x0) : fx - x0) * (iy == 0 ? 1 - (fy - y0) : fy - y0) * (iz == 0 ? 1 - (fz - z0) : fz - z0);
            p.set(x0 + ix, y0 + iy, z0 + iz);
            if (w < 1e-4 || level.getBlockState(p).isSolidRender(level, p)) continue;
            int l = LevelRenderer.getLightColor(level, p);
            block += w * (l & 0xFFFF);
            sky += w * (l >>> 16);
            sum += w;
        }
        return sum == 0 ? LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z)) : (int) (block / sum) | (int) (sky / sum) << 16;
    }

    /** Which way the nearest lamp or torch is, folded into two shorts. */
    static int direction(Level level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        double x = 0, y = 0.35, z = 0;
        for (int r = 1; r <= 3; r += 2) for (Direction d : Direction.values()) {
            BlockPos q = p.relative(d, r);
            if (level.getBlockState(q).isSolidRender(level, q)) continue;
            double l = level.getBrightness(LightLayer.BLOCK, q);
            x += d.getStepX() * l;
            y += d.getStepY() * l;
            z += d.getStepZ() * l;
        }
        return pack(x, y, z);
    }

    static int pack(double x, double y, double z) {
        double s = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (s < 1e-6) return 0;
        x /= s;
        y /= s;
        z /= s;
        if (y < 0) {
            double ox = x;
            x = (1 - Math.abs(z)) * (x < 0 ? -1 : 1);
            z = (1 - Math.abs(ox)) * (z < 0 ? -1 : 1);
        }
        return ((int) (x * 32000) & 0xFFFF) | (int) (z * 32000) << 16;
    }
}
