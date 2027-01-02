package com.halcyon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** A skin round a line: what a tendril is, and what is in the air between a mouth and a floor. */
final class Tube {
    private static final Vector3f UP = new Vector3f(0, 1, 0), SIDE = new Vector3f(1, 0, 0);
    final int rings, sides;
    final Vector3f[] line;
    final float[] thick;
    final int[] light;
    /** For a render type of Minecraft's own, which wants four corners and not three. */
    boolean quads;
    private final Vector3f[] at, out;

    Tube(int rings, int sides) {
        this.rings = rings;
        this.sides = sides;
        line = new Vector3f[rings];
        thick = new float[rings];
        light = new int[rings];
        at = new Vector3f[rings * sides];
        out = new Vector3f[rings * sides];
        for (int i = 0; i < rings; i++) line[i] = new Vector3f();
        for (int i = 0; i < at.length; i++) {
            at[i] = new Vector3f();
            out[i] = new Vector3f();
        }
    }

    /** Draws the first `count` rings. along: how much of the texture goes to a block of length; from: where in it the first ring is. */
    void draw(int count, float along, float from, int colour, PoseStack.Pose pose, VertexConsumer v) {
        if (count < 2) return;
        Vector3f way = new Vector3f(), side = new Vector3f(), up = new Vector3f();
        float[] far = new float[count];
        for (int i = 0; i < count; i++) {
            line[Math.min(count - 1, i + 1)].sub(line[Math.max(0, i - 1)], way);
            if (way.lengthSquared() < 1e-9f) way.set(0, 1, 0);
            way.normalize();
            if (i == 0) (Math.abs(way.y) > 0.9f ? SIDE : UP).cross(way, side);
            else side.sub(new Vector3f(way).mul(side.dot(way))); // carried along, so that it does not twist
            if (side.lengthSquared() < 1e-6f) (Math.abs(way.y) > 0.9f ? SIDE : UP).cross(way, side);
            side.normalize();
            way.cross(side, up);
            far[i] = i == 0 ? from : far[i - 1] + line[i].distance(line[i - 1]) * along;
            for (int k = 0; k < sides; k++) {
                float a = k * Mth.TWO_PI / sides;
                Vector3f o = out[i * sides + k].set(side).mul(Mth.cos(a)).add(up.x * Mth.sin(a), up.y * Mth.sin(a), up.z * Mth.sin(a));
                at[i * sides + k].set(o).mul(thick[i]).add(line[i]);
            }
            // where it gets thinner, it faces along itself as well
            float run = line[Math.min(count - 1, i + 1)].distance(line[Math.max(0, i - 1)]), slope = run < 1e-4f ? 0 : Mth.clamp((thick[Math.min(count - 1, i + 1)] - thick[Math.max(0, i - 1)]) / run, -3, 3);
            if (Math.abs(slope) > 0.02f) for (int k = 0; k < sides; k++) out[i * sides + k].sub(way.x * slope, way.y * slope, way.z * slope).normalize();
        }
        for (int i = 0; i + 1 < count; i++) for (int k = 0; k < sides; k++) {
            int n = (k + 1) % sides;
            corner(v, pose, i, k, k, far, colour);
            corner(v, pose, i, n, k + 1, far, colour);
            corner(v, pose, i + 1, n, k + 1, far, colour);
            if (!quads) {
                corner(v, pose, i, k, k, far, colour);
                corner(v, pose, i + 1, n, k + 1, far, colour);
            }
            corner(v, pose, i + 1, k, k, far, colour);
        }
    }

    private void corner(VertexConsumer v, PoseStack.Pose pose, int ring, int k, int u, float[] far, int colour) {
        Vector3f p = at[ring * sides + k], o = out[ring * sides + k];
        v.addVertex(pose, p.x, p.y, p.z).setColor(colour).setUv(u / (float) sides, far[ring]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light[ring]).setNormal(pose, o.x, o.y, o.z);
    }
}
