package com.halcyon.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A player's skin as a mesh that bends at the elbows, the knees and the waist, and that can run. It is the game's own player model,
 * with a square for every pixel, laid out for the skeleton in art/creatures/body.py: the waist at the origin, front to +Z, left to +X.
 */
final class Hide {
    /** One pixel of a skin, in blocks. */
    static final float U = 1.875f / 32;
    static final float ELBOW = 0.10f, KNEE = -9 * U - 0.02f;
    static final String[] PARTS = {"head", "torso", "arm_r", "arm_l", "leg_r", "leg_l"};
    private static final int[][] CORNERS = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};

    /** Rest position, normal and place in the skin file, eight numbers a vertex. */
    final float[] rest;
    /** Position and normal after skin(), six numbers a vertex. */
    final float[] skinned;
    private final int[] boneA, boneB;
    private final float[] towardsB;
    /** 1 for a vertex of an arm. */
    final float[] arms;
    /** First vertex and one past the last, for the skin itself and for what is worn over it. */
    final Map<String, int[]> under = new HashMap<>(), over = new HashMap<>();

    private interface Place {
        float[] at(float a, float b);
    }

    private final List<float[]> build = new ArrayList<>();

    Hide(boolean slim, HoundMesh skeleton) {
        for (int layer = 0; layer < 2; layer++) {
            Map<String, int[]> where = layer == 0 ? under : over;
            boolean o = layer == 1;
            float g = o ? 0.25f : 0;
            int w = slim ? 3 : 4;
            box(where, "head", o ? 32 : 0, 0, 8, 8, 8, 8, -4, -8 - 8, -4, o ? 0.5f : 0);
            box(where, "torso", 16, o ? 32 : 16, 8, 8, 12, 4, -4, -8, -2, g);
            box(where, "arm_r", 40, o ? 32 : 16, w, 4, 12, 4, -8, -8, -2, g);
            box(where, "arm_l", o ? 48 : 32, 48, w, 4, 12, 4, 4, -8, -2, g);
            box(where, "leg_r", 0, o ? 32 : 16, 4, 4, 12, 4, -4, 4, -2, g);
            box(where, "leg_l", o ? 0 : 16, 48, 4, 4, 12, 4, 0, 4, -2, g);
        }
        int n = build.size();
        rest = new float[n * 8];
        skinned = new float[n * 6];
        boneA = new int[n];
        boneB = new int[n];
        towardsB = new float[n];
        arms = new float[n];
        for (int i = 0; i < n; i++) System.arraycopy(build.get(i), 0, rest, i * 8, 8);
        build.clear();
        for (Map<String, int[]> where : List.of(under, over)) where.forEach((part, span) -> {
            String side = part.substring(part.length() - 2);
            for (int i = span[0]; i < span[1]; i++) {
                float y = rest[i * 8 + 1];
                boolean arm = part.startsWith("arm"), leg = part.startsWith("leg");
                arms[i] = arm ? 1 : 0;
                boneA[i] = skeleton.bone.get(part.equals("torso") ? "hips" : part);
                boneB[i] = arm ? skeleton.bone.get("fore" + side) : leg ? skeleton.bone.get("shin" + side) : part.equals("torso") ? skeleton.bone.get("chest") : boneA[i];
                towardsB[i] = SeeperAnimator.smooth(arm ? (ELBOW + 0.05f - y) / 0.10f : leg ? (KNEE + 0.05f - y) / 0.10f : (y + 0.02f) / 0.14f);
            }
        });
    }

    /** x y z is the corner in the game's own model numbers, measured from the waist: pixels, down, and front to -Z. wide is how many pixels of the skin go across. */
    private void box(Map<String, int[]> where, String part, int u, int v, int across, int w, int h, int d, float x, float y, float z, float grow) {
        int first = build.size();
        float k = w / (float) across, cx = x + w / 2f, cy = y + h / 2f, cz = z + d / 2f;
        float gx = 1 + 2 * grow / w, gy = 1 + 2 * grow / h, gz = 1 + 2 * grow / d;
        float[] c = {cx, cy, cz}, g = {gx, gy, gz};
        face(u + d, v, across, d, c, g, 0, -1, 0, (a, b) -> new float[] {x + a * k, y, z + d - b});
        face(u + d + across, v, across, d, c, g, 0, 1, 0, (a, b) -> new float[] {x + a * k, y + h, z + d - b});
        face(u, v + d, d, h, c, g, -1, 0, 0, (a, b) -> new float[] {x, y + b, z + d - a});
        face(u + d, v + d, across, h, c, g, 0, 0, -1, (a, b) -> new float[] {x + a * k, y + b, z});
        face(u + d + across, v + d, d, h, c, g, 1, 0, 0, (a, b) -> new float[] {x + w, y + b, z + a});
        face(u + 2 * d + across, v + d, across, h, c, g, 0, 0, 1, (a, b) -> new float[] {x + w - a * k, y + b, z + d});
        where.put(part, new int[] {first, build.size()});
    }

    private void face(int u, int v, int w, int h, float[] c, float[] g, float nx, float ny, float nz, Place place) {
        for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) for (int[] corner : CORNERS) {
            float a = i + corner[0], b = j + corner[1];
            float[] p = place.at(a, b);
            // just inside its pixel, so that a neighbour never shows
            build.add(new float[] {(c[0] + (p[0] - c[0]) * g[0]) * U, -(c[1] + (p[1] - c[1]) * g[1]) * U, -(c[2] + (p[2] - c[2]) * g[2]) * U, nx, -ny, -nz,
                    (u + i + 0.02f + 0.96f * corner[0]) / 64f, (v + j + 0.02f + 0.96f * corner[1]) / 64f});
        }
    }

    /** 0 to 1: how far the trunk has been pressed in. */
    float pressed;

    void skin(HoundPose pose, HoundMesh skeleton) {
        Vector3f p = new Vector3f(), q = new Vector3f(), n = new Vector3f(), m = new Vector3f(), at = new Vector3f(), normal = new Vector3f();
        for (int i = 0; i < boneA.length; i++) {
            int r = i * 8, s = i * 6;
            float t = towardsB[i];
            at.set(rest[r], rest[r + 1], rest[r + 2]);
            normal.set(rest[r + 3], rest[r + 4], rest[r + 5]);
            move(pose, skeleton, t < 1 ? boneA[i] : boneB[i], pressed, at, normal, p, n);
            if (t > 0 && t < 1) {
                move(pose, skeleton, boneB[i], pressed, at, normal, q, m);
                p.lerp(q, t);
                n.lerp(m, t).normalize();
            }
            skinned[s] = p.x;
            skinned[s + 1] = p.y;
            skinned[s + 2] = p.z;
            skinned[s + 3] = n.x;
            skinned[s + 4] = n.y;
            skinned[s + 5] = n.z;
        }
    }

    /** One point of a body, and its normal, to where that bone takes them. */
    static void move(HoundPose pose, HoundMesh skeleton, int bone, float pressed, Vector3f at, Vector3f normal, Vector3f p, Vector3f n) {
        Quaternionf turn = pose.globalRotation[bone];
        float y = at.y, in = pressed > 0 && bone < 2 ? pressed * Mth.clamp((y + 0.22f) * 7, 0, 1) : 0;
        p.set(at.x * (1 - in * (0.33f + 0.09f * Mth.cos(y * 23))), y, at.z * (1 - in * (0.20f + 0.10f * Mth.cos(y * 23)))).sub(skeleton.rest[bone]).rotate(turn).add(pose.globalPosition[bone]);
        n.set(normal).rotate(turn);
    }

    /** colour and mark are asked for each vertex by its rest position. */
    void draw(int[] span, VertexConsumer out, int light, Look look) {
        for (int i = span[0]; i < span[1]; i++) {
            int r = i * 8, s = i * 6;
            out.addVertex(skinned[s], skinned[s + 1], skinned[s + 2], look.color(rest[r], rest[r + 1], rest[r + 2]), rest[r + 6], rest[r + 7], look.mark(rest[r], rest[r + 1], rest[r + 2]), light,
                    skinned[s + 3], skinned[s + 4], skinned[s + 5]);
        }
    }

    /** What the hide and melt shaders are told about one point of the body. */
    interface Look {
        int color(float x, float y, float z);

        int mark(float x, float y, float z);
    }
}
