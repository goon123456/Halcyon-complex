package com.halcyon.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One rotation per bone plus a root offset. Every bone is axis aligned at rest. */
public final class HoundPose {
    private final HoundMesh mesh;
    public final Vector3f root = new Vector3f();
    public final Quaternionf[] rotation;
    public final Quaternionf[] globalRotation;
    public final Vector3f[] globalPosition;
    private final Quaternionf q0 = new Quaternionf(), q1 = new Quaternionf();

    public HoundPose(HoundMesh mesh) {
        this.mesh = mesh;
        int n = mesh.boneCount;
        rotation = new Quaternionf[n];
        globalRotation = new Quaternionf[n];
        globalPosition = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            rotation[i] = new Quaternionf();
            globalRotation[i] = new Quaternionf();
            globalPosition[i] = new Vector3f();
        }
    }

    public void set(HoundPose other) {
        root.set(other.root);
        for (int i = 0; i < rotation.length; i++) rotation[i].set(other.rotation[i]);
    }

    /** Moves this pose towards a clip at the given phase. A blend of 1 replaces it. */
    public void clip(String name, float phase, float blend) {
        if (blend <= 0f) return;
        HoundMesh.Clip clip = mesh.clips.get(name);
        float at = (clip.loops() ? phase - (float) Math.floor(phase) : Math.min(Math.max(phase, 0f), 1f)) * (clip.frames() - 1);
        int f0 = Math.min((int) at, clip.frames() - 2);
        float t = at - f0;
        int stride = 3 + mesh.boneCount * 4, a = f0 * stride, b = a + stride;
        float[] d = clip.data();
        root.lerp(new Vector3f(d[a] + (d[b] - d[a]) * t, d[a + 1] + (d[b + 1] - d[a + 1]) * t, d[a + 2] + (d[b + 2] - d[a + 2]) * t), blend);
        for (int i = 0; i < mesh.boneCount; i++) {
            int o = 3 + i * 4;
            q0.set(d[a + o + 1], d[a + o + 2], d[a + o + 3], d[a + o]);
            q1.set(d[b + o + 1], d[b + o + 2], d[b + o + 3], d[b + o]);
            q0.nlerp(q1, t);
            if (blend >= 1f) rotation[i].set(q0); else rotation[i].nlerp(q0, blend);
        }
    }

    public void blend(HoundPose to, float t) {
        root.lerp(to.root, t);
        for (int i = 0; i < rotation.length; i++) rotation[i].nlerp(to.rotation[i], t);
    }

    /** Adds a turn on top, in degrees: pitch down, yaw to its left, roll. */
    public void turn(String bone, float pitch, float yaw, float roll) {
        q0.rotationYXZ((float) Math.toRadians(yaw), (float) Math.toRadians(pitch), (float) Math.toRadians(roll));
        rotation[mesh.bone.get(bone)].mul(q0);
    }

    public void solve() {
        for (int i = 0; i < rotation.length; i++) {
            int p = mesh.parent[i];
            if (p < 0) {
                globalRotation[i].set(rotation[i]);
                globalPosition[i].set(mesh.rest[i]).add(root);
            } else {
                globalPosition[i].set(mesh.rest[i]).sub(mesh.rest[p]).rotate(globalRotation[p]).add(globalPosition[p]);
                globalRotation[p].mul(rotation[i], globalRotation[i]);
            }
        }
    }
}
