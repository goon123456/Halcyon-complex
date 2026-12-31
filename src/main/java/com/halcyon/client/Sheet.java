package com.halcyon.client;

import com.halcyon.entity.Hollow;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * How a whole skin lies on the floor, hangs from whoever is getting it on, and sits on them: where every point of it is, from where
 * that point is on a body that stands. In the space of the wearer: their feet at the origin, front to +Z, left to +X.
 */
final class Sheet {
    private static final float WAIST = LastMoments.WAIST, NECK = 1.36f, CHIN = 1.46f, STEEP = 6.9f, SHOULDER = 1.36f, ARM = 0.72f;

    /** How far it is on (see order), how far it is open down the back, how much room there is on the floor behind, how much it moves by itself, and the time. */
    float on, cut, room = 9, crawl, time;
    /** 0 to 1: turned over, onto what was its face. */
    float over;
    /** 0 to 1: pressed in at the middle, and how much there is in it. */
    float squeeze, full;
    /** For what comes out of it at the back: all of it is in the middle until it is out, and no sleeve hangs from an arm. */
    boolean inner;
    /** 1 for every vertex of an arm, 0 for the others. Without it the place decides. */
    float[] arms;
    /** Shoulder, elbow and hand, left and right, of whoever has it on. */
    private final Vector3f[] arm = new Vector3f[6];

    static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float isArm(float x, float y) {
        return smooth((Math.abs(x) - (y > 0.2f ? 0.215f : 0.245f)) / 0.035f) * smooth((y + 0.47f) / 0.04f) * smooth((0.50f - y) / 0.03f);
    }

    /** When it comes to that point of the body: a leg, the other leg, the trunk, both arms, the head. */
    static float order(float x, float y) {
        return order(isArm(x, y), x, y);
    }

    private static float order(float limb, float x, float y) {
        float v = y + WAIST, trunk = v < NECK ? v : v < CHIN ? NECK + (v - NECK) * STEEP : NECK + (CHIN - NECK) * STEEP + v - CHIN;
        if (v < 0.94f) trunk = Mth.lerp(smooth(0.5f + x / 0.1f), Mth.lerp(Math.max(0, v) / 0.94f, 0.35f, 0.94f), v);
        return Mth.lerp(limb, trunk, 1.30f + 0.75f * Mth.clamp((SHOULDER - v) / ARM, 0, 1));
    }

    /** How high up they have it. */
    static float front(float on) {
        float chin = NECK + (CHIN - NECK) * STEEP;
        return on < NECK ? Math.max(0, on) : on < chin ? NECK + (on - NECK) / STEEP : CHIN + on - chin;
    }

    void arms(HoundPose pose) {
        HoundMesh m = EndingRenderer.bones;
        for (int s = 0; s < 2; s++) {
            String e = s == 0 ? "_l" : "_r";
            int upper = m.bone.get("arm" + e), lower = m.bone.get("fore" + e);
            float x = s == 0 ? 0.3516f : -0.3516f;
            arm[s * 3] = new Vector3f(x, SHOULDER - WAIST, 0).sub(m.rest[upper]).rotate(pose.globalRotation[upper]).add(pose.globalPosition[upper]);
            arm[s * 3 + 1] = new Vector3f(x, Hide.ELBOW, 0).sub(m.rest[lower]).rotate(pose.globalRotation[lower]).add(pose.globalPosition[lower]);
            arm[s * 3 + 2] = new Vector3f(x, SHOULDER - WAIST - ARM, 0).sub(m.rest[lower]).rotate(pose.globalRotation[lower]).add(pose.globalPosition[lower]);
        }
    }

    private Vector3f along(boolean left, float a, Vector3f to) {
        int i = left ? 0 : 3;
        float elbow = SHOULDER - WAIST - Hide.ELBOW;
        return a < elbow ? to.set(arm[i]).lerp(arm[i + 1], a / elbow) : to.set(arm[i + 1]).lerp(arm[i + 2], Math.min(1, (a - elbow) / (ARM - elbow)));
    }

    /** @param rest eight numbers a vertex, as it was made. @param v six numbers a vertex: where it is on the body, and then where it is */
    void lay(float[] rest, float[] v) {
        float high = front(on), behind = 0.16f * smooth(high / 0.3f), k = 0.004f + 0.045f * smooth(high / 0.15f), right = Math.max(0, (on - 0.35f) / 0.6277f);
        float swing = (float) Math.toRadians(Mth.lerp(smooth((on - 0.5f) / 0.75f), 55, 160)), sin = Mth.sin(swing), cos = Mth.cos(swing), sleeve = inner ? 0 : smooth((on - 1.22f) / 0.16f), gone = Mth.clamp((on - 1.30f) / 0.75f, 0, 1) * ARM;
        float rs = Mth.sin(over * Mth.PI), rc = Mth.cos(over * Mth.PI);
        Vector3f end = new Vector3f();
        for (int i = 0; i < v.length / 6; i++) {
            int r = i * 8, s = i * 6;
            float x = rest[r], y = rest[r + 1], z = rest[r + 2], nx = rest[r + 3], ny = rest[r + 4], nz = rest[r + 5], h = y + WAIST, limb = arms != null ? arms[i] : isArm(x, y);
            float worn = smooth((on - order(limb, x, y)) / 0.10f + 0.5f), side = Math.signum(x);
            if (worn > 0) wear(v, s, x, h, z);
            if (worn >= 1) continue;
            // the place on the sheet: across it, and how far from its feet
            float across = x * 1.12f, up = h, thin = h > CHIN ? 0.17f : 0.075f;
            if (h < 0.9f) across += Mth.clamp(x / 0.05f, -1, 1) * 0.11f * (1 - h / 0.9f) * smooth((h - high) / 0.3f);
            if (limb > 0) {
                float a = SHOULDER - h, b = Math.abs(x) - 0.345f;
                across = Mth.lerp(limb, across, side * (0.27f + a * sin + b * cos));
                up = Mth.lerp(limb, up, 1.32f - a * cos + b * sin);
            }
            float from = h < 0.94f && limb < 0.5f ? Mth.lerp(smooth(0.5f + x / 0.1f), Mth.lerp(smooth((h - 0.5f) / 0.44f), Math.min(right, high), high), high) : high;
            float d = Math.max(0, up - from), past = (d - high) / k, back = past > 20 ? d - high : k * (float) Math.log1p(Math.exp(past)), flat = past > 20 ? 1 : past < -20 ? 0 : 1 / (1 + (float) Math.exp(-past));
            float fold = 0.5f + 0.5f * Mth.sin(across * 17 + 2.1f * Mth.sin(up * 7.3f)) * Mth.sin(up * 11.7f + 1.6f * Mth.sin(across * 9 + 1)), wave = Math.max(0, Mth.sin(up * 7.5f + time * 0.55f + 0.8f * Mth.sin(across * 6)));
            float off = z * rc * thin + thin * 0.2f + 0.022f * fold * fold + crawl * 0.085f * wave * wave * (1 - 0.6f * limb), l = 1 / Mth.sqrt(flat * flat + (1 - flat) * (1 - flat));
            float tight = room < 3 ? room * (float) Math.tanh(back / room) : back;
            float px = across * rc + 0.03f * (1 - flat) * d * Mth.sin(time * 0.3f + d * 3), py = high - (d - back) + (back - tight) * 0.12f + off * flat * l + rs * (0.25f - 0.35f * across), pz = -behind * smooth(d / 0.12f) - tight - off * (1 - flat) * l;
            float ux = nx, uy = nz * rc * flat - ny * (1 - flat) * 0.3f, uz = -nz * rc * (1 - flat) - ny * flat * 0.3f;
            if (sleeve > 0 && limb > 0) { // the rest of a sleeve hangs from as far as the arm is in it
                along(x > 0, gone, end);
                float hang = Math.max(0, SHOULDER - h - gone), t = sleeve * limb, down = Math.min(hang, Math.max(0, end.y - 0.02f));
                px = Mth.lerp(t, px, end.x + (Math.abs(x) - 0.345f) * side * 0.8f + 0.05f * hang * Mth.sin(time * 0.6f + side));
                py = Mth.lerp(t, py, end.y - down);
                pz = Mth.lerp(t, pz, end.z + z * 0.3f - 0.06f * hang - (hang - down));
            }
            float n = 1 / Math.max(1e-4f, Mth.sqrt(ux * ux + uy * uy + uz * uz));
            v[s] = Mth.lerp(worn, px, v[s]);
            v[s + 1] = Mth.lerp(worn, Math.max(0.004f, py), v[s + 1]);
            v[s + 2] = Mth.lerp(worn, pz, v[s + 2]);
            v[s + 3] = Mth.lerp(worn, ux * n, v[s + 3]);
            v[s + 4] = Mth.lerp(worn, uy * n, v[s + 4]);
            v[s + 5] = Mth.lerp(worn, uz * n, v[s + 5]);
        }
    }

    /** What it does where it is on them. */
    private void wear(float[] v, int s, float x, float h, float z) {
        if (inner) {
            v[s] *= 0.5f;
            v[s + 2] = v[s + 2] * 0.4f - 0.02f;
            return;
        }
        if (full > 0) {
            float out = full * (0.010f + 0.008f * Mth.sin(h * 19 + time * 0.12f + x * 11)); // it does not sit still in there
            v[s] += v[s + 3] * out;
            v[s + 1] += v[s + 4] * out;
            v[s + 2] += v[s + 5] * out;
        }
        if (squeeze > 0 && Math.abs(x) < 0.24f && h > 0.75f) {
            float in = 1 - squeeze * (0.20f + 0.10f * Mth.sin(h * 15));
            v[s] *= in;
            v[s + 2] *= in;
        }
        if (cut > 0 && z < 0) {
            float open = 0.13f * smooth(-z / 0.05f) * smooth((h - (1.82f - cut)) / 0.12f) * (float) Math.exp(-Math.abs(x) / 0.07f) * (h > CHIN ? 0.7f : 1);
            v[s] += Math.signum(x) * open;
            v[s + 2] -= 0.35f * open;
        }
    }

    // ------------------------------------------------------------------ its surface

    /** Which corners of a mesh are the same point, so that it can have new normals once it has been folded. */
    static final class Weave {
        final HoundMesh mesh;
        private final int[] same;
        private final int[][] sides;
        private final float[] sum;
        private final float turn;

        Weave(HoundMesh mesh) {
            this.mesh = mesh;
            float[] m = mesh.made();
            same = new int[m.length / 8];
            sum = new float[same.length * 3];
            Map<Long, Integer> seen = new HashMap<>();
            for (int i = 0; i < same.length; i++) {
                long key = Math.round((m[i * 8] + 4) * 20000.0) << 42 | Math.round((m[i * 8 + 1] + 4) * 20000.0) << 21 | Math.round((m[i * 8 + 2] + 4) * 20000.0);
                Integer first = seen.putIfAbsent(key, i);
                same[i] = first == null ? i : first;
            }
            sides = mesh.groups.values().toArray(int[][]::new);
            double way = 0;
            for (int[] index : sides) for (int i = 0; i < index.length; i += 3) {
                int a = index[i] * 8, b = index[i + 1] * 8, c = index[i + 2] * 8;
                Vector3f p = new Vector3f(m[a], m[a + 1], m[a + 2]), n = new Vector3f(m[b], m[b + 1], m[b + 2]).sub(p).cross(new Vector3f(m[c], m[c + 1], m[c + 2]).sub(p));
                way += n.x * m[a + 3] + n.y * m[a + 4] + n.z * m[a + 5];
            }
            turn = way < 0 ? -1 : 1;
        }

        void normals(float[] v) {
            java.util.Arrays.fill(sum, 0);
            for (int[] index : sides) for (int i = 0; i < index.length; i += 3) {
                int a = index[i] * 6, b = index[i + 1] * 6, c = index[i + 2] * 6;
                float px = v[b] - v[a], py = v[b + 1] - v[a + 1], pz = v[b + 2] - v[a + 2], qx = v[c] - v[a], qy = v[c + 1] - v[a + 1], qz = v[c + 2] - v[a + 2];
                float x = py * qz - pz * qy, y = pz * qx - px * qz, z = px * qy - py * qx;
                for (int k = 0; k < 3; k++) {
                    int to = same[index[i + k]] * 3;
                    sum[to] += x;
                    sum[to + 1] += y;
                    sum[to + 2] += z;
                }
            }
            for (int i = 0; i < same.length; i++) {
                int from = same[i] * 3;
                float x = sum[from], y = sum[from + 1], z = sum[from + 2], l = turn / Math.max(1e-9f, Mth.sqrt(x * x + y * y + z * z));
                v[i * 6 + 3] = x * l;
                v[i * 6 + 4] = y * l;
                v[i * 6 + 5] = z * l;
            }
        }
    }

    /** As far on as it goes. */
    static final float ALL = Hollow.WHOLE * 1.04f;
}
