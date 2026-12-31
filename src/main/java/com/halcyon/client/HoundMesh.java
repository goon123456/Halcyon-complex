package com.halcyon.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A sculpted, skinned mesh with its animation clips, read from the .hmdl files made by art/creatures/export.py. */
public final class HoundMesh {
    /** One animation: per frame a root offset and a rotation for every bone. */
    public record Clip(float seconds, boolean loops, float distance, int frames, float[] data) {}

    public final int boneCount;
    public final String[] boneNames;
    public final int[] parent;
    public final Vector3f[] rest;
    public final Map<String, Integer> bone = new HashMap<>();
    public final Map<String, int[]> groups = new HashMap<>();
    public final Map<String, Clip> clips = new HashMap<>();

    private final int vertexCount;
    private final float[] vertex; // x y z nx ny nz u v
    private final byte[] influence;
    private final float[] weight;
    private final float[] skinned;
    private final Map<String, float[]> middles = new HashMap<>();

    private HoundMesh(ByteBuffer in) throws IOException {
        if (in.getInt() != 0x4C444D48) throw new IOException("not a creature file");
        boneCount = in.getInt();
        boneNames = new String[boneCount];
        parent = new int[boneCount];
        rest = new Vector3f[boneCount];
        for (int i = 0; i < boneCount; i++) {
            boneNames[i] = string(in);
            bone.put(boneNames[i], i);
            parent[i] = in.getShort();
            rest[i] = new Vector3f(in.getFloat(), in.getFloat(), in.getFloat());
        }
        vertexCount = in.getInt();
        vertex = new float[vertexCount * 8];
        influence = new byte[vertexCount * 4];
        weight = new float[vertexCount * 4];
        skinned = new float[vertexCount * 6];
        for (int i = 0; i < vertexCount; i++) {
            for (int k = 0; k < 8; k++) vertex[i * 8 + k] = in.getFloat();
            in.get(influence, i * 4, 4);
            for (int k = 0; k < 4; k++) weight[i * 4 + k] = (in.get() & 255) / 255f;
        }
        for (int g = in.getInt(); g > 0; g--) {
            String name = string(in);
            int[] index = new int[in.getInt() * 3];
            for (int i = 0; i < index.length; i++) index[i] = in.getInt();
            groups.put(name, index);
        }
        for (int c = in.getInt(); c > 0; c--) {
            String name = string(in);
            float seconds = in.getFloat();
            boolean loops = in.get() != 0;
            float distance = in.getFloat();
            int frames = in.getInt();
            float[] data = new float[frames * (3 + boneCount * 4)];
            for (int i = 0; i < data.length; i++) data[i] = in.getFloat();
            clips.put(name, new Clip(seconds, loops, distance, frames, data));
        }
    }

    public static HoundMesh load(ResourceManager resources, ResourceLocation file) throws IOException {
        try (InputStream in = resources.open(file)) {
            return new HoundMesh(ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
        }
    }

    /** Takes out every triangle with a side whose two ends, as they were made, should not be joined. */
    void part(BiPredicate<Vector3f, Vector3f> apart) {
        groups.replaceAll((name, index) -> {
            int[] kept = new int[index.length];
            int n = 0;
            for (int i = 0; i < index.length; i += 3) {
                Vector3f[] p = new Vector3f[3];
                for (int k = 0; k < 3; k++) p[k] = new Vector3f(vertex[index[i + k] * 8], vertex[index[i + k] * 8 + 1], vertex[index[i + k] * 8 + 2]);
                if (apart.test(p[0], p[1]) || apart.test(p[1], p[2]) || apart.test(p[2], p[0])) continue;
                for (int k = 0; k < 3; k++) kept[n++] = index[i + k];
            }
            return Arrays.copyOf(kept, n);
        });
    }

    /** Every side of a triangle that no other triangle shares: pairs of corners. */
    int[] edges(String group) {
        Map<Long, int[]> once = new HashMap<>();
        int[] index = groups.get(group);
        for (int i = 0; i < index.length; i += 3) for (int k = 0; k < 3; k++) {
            int a = index[i + k], b = index[i + (k + 1) % 3];
            if (once.remove((long) b << 32 | a) == null) once.put((long) a << 32 | b, new int[] {a, b});
        }
        return once.values().stream().flatMapToInt(Arrays::stream).toArray();
    }

    /** Closes a piece that was broken out: from two corners of its edge to a point inside it. */
    void cap(int a, int b, Vector3f to, VertexConsumer out, int light, int color, int mark) {
        Vector3f p = new Vector3f(skinned[a * 6], skinned[a * 6 + 1], skinned[a * 6 + 2]), q = new Vector3f(skinned[b * 6], skinned[b * 6 + 1], skinned[b * 6 + 2]);
        Vector3f n = new Vector3f(q).sub(p).cross(new Vector3f(to).sub(p));
        if (n.lengthSquared() < 1e-12f) return;
        n.normalize();
        out.addVertex(p.x, p.y, p.z, color, vertex[a * 8 + 6], vertex[a * 8 + 7], mark, light, n.x, n.y, n.z);
        out.addVertex(q.x, q.y, q.z, color, vertex[b * 8 + 6], vertex[b * 8 + 7], mark, light, n.x, n.y, n.z);
        out.addVertex(to.x, to.y, to.z, color, vertex[a * 8 + 6] + 0.03f, vertex[a * 8 + 7] + 0.03f, mark, light, n.x, n.y, n.z);
    }

    private static String string(ByteBuffer in) {
        byte[] b = new byte[in.getShort()];
        in.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    /** Works out where every vertex is for this pose, already in the space the pose stack describes. */
    public void skin(HoundPose pose, Matrix4f view, Matrix3f viewNormal) {
        float[] m = new float[boneCount * 12];
        float[] n = new float[boneCount * 9];
        Matrix4f bm = new Matrix4f();
        Matrix3f nm = new Matrix3f();
        for (int b = 0; b < boneCount; b++) {
            Quaternionf q = pose.globalRotation[b];
            Vector3f p = pose.globalPosition[b];
            bm.set(view).translate(p.x, p.y, p.z).rotate(q).translate(-rest[b].x, -rest[b].y, -rest[b].z);
            nm.set(viewNormal).rotate(q);
            int o = b * 12;
            m[o] = bm.m00(); m[o + 1] = bm.m10(); m[o + 2] = bm.m20(); m[o + 3] = bm.m30();
            m[o + 4] = bm.m01(); m[o + 5] = bm.m11(); m[o + 6] = bm.m21(); m[o + 7] = bm.m31();
            m[o + 8] = bm.m02(); m[o + 9] = bm.m12(); m[o + 10] = bm.m22(); m[o + 11] = bm.m32();
            o = b * 9;
            n[o] = nm.m00; n[o + 1] = nm.m10; n[o + 2] = nm.m20;
            n[o + 3] = nm.m01; n[o + 4] = nm.m11; n[o + 5] = nm.m21;
            n[o + 6] = nm.m02; n[o + 7] = nm.m12; n[o + 8] = nm.m22;
        }
        for (int i = 0; i < vertexCount; i++) {
            int v = i * 8;
            float x = vertex[v], y = vertex[v + 1], z = vertex[v + 2], a = vertex[v + 3], b = vertex[v + 4], c = vertex[v + 5];
            float px = 0, py = 0, pz = 0, nx = 0, ny = 0, nz = 0;
            for (int k = i * 4; k < i * 4 + 4; k++) {
                float w = weight[k];
                if (w == 0) break; // sorted, the rest are zero too
                int o = influence[k] * 12, q = influence[k] * 9;
                px += w * (m[o] * x + m[o + 1] * y + m[o + 2] * z + m[o + 3]);
                py += w * (m[o + 4] * x + m[o + 5] * y + m[o + 6] * z + m[o + 7]);
                pz += w * (m[o + 8] * x + m[o + 9] * y + m[o + 10] * z + m[o + 11]);
                nx += w * (n[q] * a + n[q + 1] * b + n[q + 2] * c);
                ny += w * (n[q + 3] * a + n[q + 4] * b + n[q + 5] * c);
                nz += w * (n[q + 6] * a + n[q + 7] * b + n[q + 8] * c);
            }
            int s = i * 6;
            float len = 1f / Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
            skinned[s] = px; skinned[s + 1] = py; skinned[s + 2] = pz;
            skinned[s + 3] = nx * len; skinned[s + 4] = ny * len; skinned[s + 5] = nz * len;
        }
    }

    /** Position and normal of every vertex after the last skin(), six numbers each. */
    float[] skinned() {
        return skinned;
    }

    public void draw(String group, VertexConsumer out, int light) {
        draw(group, skinned, out, light, -1);
    }

    public void draw(String group, VertexConsumer out, int light, int color) {
        draw(group, skinned, out, light, color);
    }

    /** The mesh as it was made, eight numbers a vertex: position, normal, place in the texture. */
    float[] made() {
        return vertex;
    }

    /** For the melt shader, which is told where on the body each vertex is and what has happened to it. */
    void draw(String group, VertexConsumer out, int light, Hide.Look look) {
        for (int i : groups.get(group)) {
            int s = i * 6, v = i * 8;
            float x = vertex[v], y = vertex[v + 1], z = vertex[v + 2];
            out.addVertex(skinned[s], skinned[s + 1], skinned[s + 2], look.color(x, y, z), vertex[v + 6], vertex[v + 7], look.mark(x, y, z), light, skinned[s + 3], skinned[s + 4], skinned[s + 5]);
        }
    }

    /** The bone that has most of a vertex. */
    int holder(int v) {
        return influence[v * 4];
    }

    /** One piece by itself, its middle at the origin of a matrix and about size in radius. */
    void drawAt(String group, Matrix4f at, Matrix3f normal, float size, VertexConsumer out, int light) {
        float[] box = middles.computeIfAbsent(group, g -> {
            float[] b = {9e9f, 9e9f, 9e9f, -9e9f, -9e9f, -9e9f};
            for (int i : groups.get(g)) for (int a = 0; a < 3; a++) {
                b[a] = Math.min(b[a], vertex[i * 8 + a]);
                b[a + 3] = Math.max(b[a + 3], vertex[i * 8 + a]);
            }
            return b;
        });
        float x = (box[0] + box[3]) / 2, y = (box[1] + box[4]) / 2, z = (box[2] + box[5]) / 2, s = 6 * size / (box[3] - box[0] + box[4] - box[1] + box[5] - box[2]);
        Vector3f p = new Vector3f(), n = new Vector3f();
        for (int i : groups.get(group)) {
            int v = i * 8;
            at.transformPosition(p.set((vertex[v] - x) * s, (vertex[v + 1] - y) * s, (vertex[v + 2] - z) * s));
            normal.transform(n.set(vertex[v + 3], vertex[v + 4], vertex[v + 5])).normalize();
            out.addVertex(p.x, p.y, p.z, -1, vertex[v + 6], vertex[v + 7], OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
        }
    }

    void draw(String group, float[] skinned, VertexConsumer out, int light, int color) {
        for (int i : groups.get(group)) {
            int s = i * 6, v = i * 8;
            out.addVertex(skinned[s], skinned[s + 1], skinned[s + 2], color, vertex[v + 6], vertex[v + 7],
                    OverlayTexture.NO_OVERLAY, light, skinned[s + 3], skinned[s + 4], skinned[s + 5]);
        }
    }
}
