package com.halcyon.client.blood;

import com.halcyon.blood.Blood;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Holes and blood on bodies. The model is drawn once into memory, the bullet is traced against it, and the wound is
 * cut to the polygons it touches. From then on it is carried by those polygons, whatever the animation does.
 */
public final class Wounds {
    private static final int MOST = 16;

    private static final class Wound {
        Vec3 at, dir; // relative to the body's position when it was hit
        float size, kind, age, reach = 1, grow = 4, dries = 2400;
        boolean hole, run, tried;
        Atlas cell;
        // Fixed once it is bound: for each corner, the polygon it is on, its place on it, and its texture coordinates.
        int[] poly = new int[0];
        float[] corner = new float[0]; // w0 w1 w2 w3 u v
    }

    private static final Map<Integer, List<Wound>> bodies = new HashMap<>();
    private static final RandomSource random = RandomSource.create();
    private static final Capture capture = new Capture();
    /** Wound polygons of this frame: x y z u v nx ny nz, then colour, light and light direction. */
    static final List<Placed> frame = new ArrayList<>();
    static boolean inWorld;

    record Placed(float[] vertex, Wound wound, int light, int lightDir) {
        int color(float partial) {
            float spread = wound.reach * (wound.run ? (float) Math.pow(Mth.clamp((wound.age + partial) / wound.grow, 0, 1), 0.55) : Mth.clamp((wound.age + partial) / wound.grow, 0, 1));
            return BloodRender.color(wound.hole ? 1 : 0, wound.kind, (float) Math.exp(-wound.age / wound.dries), spread, 1);
        }
    }

    private Wounds() {}

    static void clear() {
        bodies.clear();
        frame.clear();
    }

    static void add(LivingEntity body, Vec3 at, Vec3 dir, float amount, float kind, Blood.Style style) {
        if (!BloodConfig.WOUNDS.get()) return;
        Vec3 rel = at.subtract(body.position());
        float s = Mth.clamp(0.75f + amount / 22f, 0.7f, 1.6f);
        switch (style) {
            case SHOT -> {
                put(body, rel, dir, 0.17f * s, kind, true);
                run(body, rel, dir, 0.10f + 0.22f * random.nextFloat() * s, kind);
                if (amount > 4) { // and out of the back, larger
                    put(body, rel.add(dir.scale(2.5)), dir.scale(-1), 0.24f * s, kind, true);
                    soak(body, rel.add(dir.scale(2.5)), dir.scale(-1), 0.34f * s, kind);
                    run(body, rel.add(dir.scale(2.5)), dir.scale(-1), 0.16f + 0.25f * random.nextFloat() * s, kind);
                }
            }
            case CUT -> {
                soak(body, rel, dir, 0.24f * s, kind);
                for (int i = 0; i < 2; i++) run(body, rel.add(random.nextGaussian() * 0.06, 0, random.nextGaussian() * 0.06), dir, 0.12f + 0.2f * random.nextFloat(), kind);
            }
            case BURST -> {
                for (int i = 0; i < 4; i++) {
                    Vec3 in = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.3, random.nextGaussian()).normalize();
                    soak(body, new Vec3(0, body.getBbHeight() * (0.3 + 0.5 * random.nextFloat()), 0).subtract(in.scale(2)), in, 0.3f * s, kind);
                }
            }
        }
    }

    private static Wound put(LivingEntity body, Vec3 at, Vec3 dir, float size, float kind, boolean hole) {
        Wound w = new Wound();
        w.at = at;
        w.dir = dir;
        w.size = size;
        w.kind = hole ? Math.min(kind, 0.35f) : kind;
        w.hole = hole;
        w.cell = hole ? Atlas.wound(random) : Atlas.splat(random);
        List<Wound> all = bodies.computeIfAbsent(body.getId(), i -> new ArrayList<>());
        all.add(w);
        while (all.size() > MOST) all.remove(0);
        return w;
    }

    private static void soak(LivingEntity body, Vec3 at, Vec3 dir, float size, float kind) {
        put(body, at, dir, size, kind, false).grow = 10;
    }

    private static void run(LivingEntity body, Vec3 at, Vec3 dir, float length, float kind) {
        Wound w = put(body, at, dir, length, kind, false);
        w.run = true;
        w.cell = Atlas.run(random);
        w.grow = 60 + 260 * length;
    }

    static void tick(ClientLevel level) {
        bodies.entrySet().removeIf(e -> {
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity body)) return true;
            e.getValue().forEach(w -> w.age++);
            if (body.isAlive() && body.getHealth() >= body.getMaxHealth() && body.tickCount % 40 == 0) e.getValue().removeIf(w -> w.age > 600);
            return e.getValue().isEmpty();
        });
    }

    /**
     * Call while drawing a body, with the pose it is being drawn in.
     * @param draw draws the bare model into the consumer it is given
     * @param corners 4 for ordinary models, 3 for triangle meshes
     */
    public static void render(LivingEntity body, float partial, int light, int corners, Consumer<VertexConsumer> draw) {
        render(body, partial, light, corners, 0.003f, draw);
    }

    /** @param lift how far off the skin the blood sits, for bodies with hair on them */
    public static void render(LivingEntity body, float partial, int light, int corners, float lift, Consumer<VertexConsumer> draw) {
        List<Wound> wounds = bodies.get(body.getId());
        if (!inWorld || wounds == null || body.isInvisible()) return;
        capture.reset();
        draw.accept(capture);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 feet = body.getPosition(partial).subtract(camera);
        int lightDir = Decal.direction(body.level(), body.getBoundingBox().getCenter());
        for (Wound w : wounds) {
            if (!w.tried) {
                w.tried = true;
                bind(w, feet, corners);
            }
            int count = w.poly.length;
            if (count == 0) continue;
            float[] out = new float[count * 8];
            float[] p = capture.data;
            for (int i = 0; i < count; i++) {
                int base = w.poly[i] * corners * 6;
                if (base + corners * 6 > capture.size) continue; // that part is no longer there
                for (int k = 0; k < corners; k++) {
                    float a = w.corner[i * 6 + k];
                    for (int j = 0; j < 3; j++) {
                        out[i * 8 + j] += a * p[base + k * 6 + j];
                        out[i * 8 + 5 + j] += a * p[base + k * 6 + 3 + j];
                    }
                }
                for (int j = 0; j < 3; j++) out[i * 8 + j] += out[i * 8 + 5 + j] * lift;
                out[i * 8 + 3] = w.corner[i * 6 + 4];
                out[i * 8 + 4] = w.corner[i * 6 + 5];
            }
            frame.add(new Placed(out, w, light, lightDir));
        }
    }

    /** For a part that is not there any more: keeps its place in the count, but nothing can be on it. */
    public static VertexConsumer gone(VertexConsumer bare) {
        return new Gone(bare);
    }

    /** Traces the hit against the model as it stands now and cuts the wound out of what is there. */
    private static void bind(Wound w, Vec3 feet, int corners) {
        Vec3 dir = w.dir.normalize(), from = feet.add(w.at).subtract(dir.scale(1.5));
        int polys = capture.size / 6 / corners, best = -1;
        double near = 5;
        for (int i = 0; i < polys; i++) {
            Vec3 a = capture.at(i * corners), n = capture.normal(i * corners);
            double facing = dir.dot(n);
            if (facing > -0.02) continue;
            for (int tri = 0; tri < corners - 2; tri++) {
                double t = hit(from, dir, a, capture.at(i * corners + tri + 1), capture.at(i * corners + tri + 2));
                if (t > 0 && t < near) {
                    near = t;
                    best = i;
                }
            }
        }
        if (best < 0) { // a near miss of the model, though not of its box: take the closest side facing the shot
            double close = 0.45 * 0.45;
            for (int i = 0; i < polys; i++) {
                if (dir.dot(capture.normal(i * corners)) > -0.2) continue;
                Vec3 mid = Vec3.ZERO;
                for (int k = 0; k < corners; k++) mid = mid.add(capture.at(i * corners + k).scale(1.0 / corners));
                Vec3 r = mid.subtract(from);
                double t = r.dot(dir), d = r.subtract(dir.scale(t)).lengthSqr();
                if (d < close) {
                    close = d;
                    near = t;
                    best = i;
                    from = mid.subtract(dir.scale(t));
                }
            }
            if (best < 0) return;
        }
        Vec3 at = from.add(dir.scale(near)), n = capture.normal(best * corners).normalize();
        Vec3 down = new Vec3(0, -1, 0).subtract(n.scale(-n.y));
        down = down.lengthSqr() < 0.02 ? Decal.any(n) : down.normalize();
        double turn = w.run ? 0 : random.nextFloat() * Math.PI * 2;
        Vec3 t0 = down.cross(n), t = t0.scale(Math.cos(turn)).add(down.scale(Math.sin(turn))), b = n.cross(t);
        double hu = w.run ? Math.min(0.045, w.size * 0.25) : w.size, hv = w.size;
        if (w.run) at = at.add(b.scale(hv * 0.92));
        List<Integer> poly = new ArrayList<>();
        List<float[]> corner = new ArrayList<>();
        double reach = Math.max(hu, hv) * 1.5;
        for (int i = 0; i < polys; i++) {
            if (corners == 4 && i / 6 != best / 6) continue; // stay on the same box, or it would swim when limbs cross
            Vec3 nf = capture.normal(i * corners);
            double along = nf.dot(n);
            if (along < (corners == 4 ? -0.1 : 0.15)) continue;
            double[][] cut = new double[corners][];
            boolean close = false;
            Vec3 mid = Vec3.ZERO;
            for (int k = 0; k < corners; k++) mid = mid.add(capture.at(i * corners + k).subtract(at).scale(1.0 / corners));
            double depth = -mid.dot(n);
            if (corners == 4 && along < 0.5 && mid.dot(nf) < 0) continue;
            if (corners == 3 && Math.abs(depth) > Math.max(0.10, w.size)) continue;
            for (int k = 0; k < corners; k++) {
                Vec3 r = capture.at(i * corners + k).subtract(at);
                close |= r.length() < reach + 0.6;
                double h = corners == 3 || along > 0.5 ? 0 : -r.dot(n);
                cut[k] = new double[] {k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0, (r.dot(t) + nf.dot(t) * h) / hu, (r.dot(b) + nf.dot(b) * h) / hv, k == 3 ? 1 : 0};
            }
            if (!close) continue;
            for (int s = 0; s < 4 && cut.length >= 3; s++) cut = Decal.clip(cut, 3 + s / 2, s % 2 == 0 ? 1 : -1);
            for (int j = 1; j + 1 < cut.length; j += 2)
                for (double[] q : new double[][] {cut[0], cut[j], cut[j + 1], cut[Math.min(j + 2, cut.length - 1)]}) {
                    poly.add(i);
                    corner.add(new float[] {(float) q[0], (float) q[1], (float) q[2], (float) q[5], w.cell.u((float) q[3]), w.cell.v((float) q[4])});
                }
        }
        w.poly = poly.stream().mapToInt(Integer::intValue).toArray();
        w.corner = new float[corner.size() * 6];
        for (int i = 0; i < corner.size(); i++) System.arraycopy(corner.get(i), 0, w.corner, i * 6, 6);
    }

    private static double hit(Vec3 o, Vec3 d, Vec3 a, Vec3 b, Vec3 c) {
        Vec3 e1 = b.subtract(a), e2 = c.subtract(a), p = d.cross(e2);
        double det = e1.dot(p);
        if (Math.abs(det) < 1e-12) return -1;
        Vec3 s = o.subtract(a);
        double u = s.dot(p) / det;
        if (u < 0 || u > 1) return -1;
        Vec3 q = s.cross(e1);
        double v = d.dot(q) / det;
        return v < 0 || u + v > 1 ? -1 : e2.dot(q) / det;
    }

    private record Gone(VertexConsumer out) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { out.addVertex(0, 0, 0); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { out.setNormal(0, 0, 0); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
    }

    /** Remembers positions and normals instead of drawing them. */
    private static final class Capture implements VertexConsumer {
        float[] data = new float[6 * 4 * 6 * 16];
        int size;

        void reset() {
            size = 0;
        }

        Vec3 at(int vertex) {
            return new Vec3(data[vertex * 6], data[vertex * 6 + 1], data[vertex * 6 + 2]);
        }

        Vec3 normal(int vertex) {
            return new Vec3(data[vertex * 6 + 3], data[vertex * 6 + 4], data[vertex * 6 + 5]);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (size + 6 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[size] = x;
            data[size + 1] = y;
            data[size + 2] = z;
            size += 6;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            data[size - 3] = x;
            data[size - 2] = y;
            data[size - 1] = z;
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
    }
}
