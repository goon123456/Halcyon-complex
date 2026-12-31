package com.halcyon.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;

/** Somebody's skin pulled over a body that is not the shape of theirs: the head, the trunk and the arms of it. */
final class Draped {
    private static final int HEAD = 0, TRUNK = 1, LEFT = 2, RIGHT = 3;
    /** Where each part starts in the picture, how wide, high and deep it is there, and how far off its outer layer is. */
    private static final int[][] BOX = {{0, 0, 8, 8, 8, 32, 0}, {16, 16, 8, 12, 4, 0, 16}, {32, 48, 4, 12, 4, 16, 0}, {40, 16, 4, 12, 4, 0, 16}};

    private final HoundMesh mesh;
    private int[] corner = new int[4096], part = new int[4096];
    private float[] u = new float[4096], v = new float[4096], uSlim = new float[4096];
    private int count;
    private final float[][] box = new float[4][];

    Draped(HoundMesh mesh) {
        this.mesh = mesh;
        int[] of = new int[mesh.boneCount];
        for (int b = 0; b < of.length; b++) of[b] = switch (mesh.boneNames[b]) {
            case "head", "neck", "jaw" -> HEAD;
            case "chest", "spine", "pelvis" -> TRUNK;
            case "arm_l", "fore_l" -> LEFT;
            case "arm_r", "fore_r" -> RIGHT;
            default -> -1;
        };
        float[] at = mesh.made();
        for (int i = 0; i < 4; i++) box[i] = new float[] {9, 9, 9, -9, -9, -9};
        int[] index = mesh.groups.get("all");
        for (int i : index) {
            int p = of[mesh.holder(i)];
            if (p >= 0) for (int a = 0; a < 3; a++) {
                box[p][a] = Math.min(box[p][a], at[i * 8 + a]);
                box[p][a + 3] = Math.max(box[p][a + 3], at[i * 8 + a]);
            }
        }
        for (int i = 0; i < index.length; i += 3) {
            int p = of[mesh.holder(index[i])];
            if (p < 0) continue;
            float nx = 0, ny = 0, nz = 0;
            for (int k = 0; k < 3; k++) {
                nx += at[index[i + k] * 8 + 3];
                ny += at[index[i + k] * 8 + 4];
                nz += at[index[i + k] * 8 + 5];
            }
            boolean up = p == HEAD && ny > 1.25f * Math.max(Math.abs(nx), Math.abs(nz)), side = !up && Math.abs(nx) > Math.abs(nz) * 1.15f;
            for (int k = 0; k < 3; k++) add(p, index[i + k], up, side, side ? nx > 0 : nz > 0, at);
        }
    }

    private void add(int p, int i, boolean up, boolean side, boolean first, float[] at) {
        if (count == corner.length) {
            corner = Arrays.copyOf(corner, count * 2);
            part = Arrays.copyOf(part, count * 2);
            u = Arrays.copyOf(u, count * 2);
            v = Arrays.copyOf(v, count * 2);
            uSlim = Arrays.copyOf(uSlim, count * 2);
        }
        float[] b = box[p];
        float x = part(at[i * 8], b[0], b[3]), y = part(at[i * 8 + 1], b[1], b[4]), z = part(at[i * 8 + 2], b[2], b[5]);
        corner[count] = i;
        part[count] = p;
        u[count] = across(BOX[p], BOX[p][2], x, z, up, side, first);
        uSlim[count] = p >= LEFT ? across(BOX[p], 3, x, z, up, side, first) : u[count];
        v[count++] = BOX[p][1] + (up ? (0.03f + 0.94f * z) * BOX[p][4] : BOX[p][4] + (0.97f - 0.94f * y) * BOX[p][3]);
    }

    private static float across(int[] box, int w, float x, float z, boolean up, boolean side, boolean first) {
        int d = box[4];
        float at = up || !side && first ? d + x * w : side ? first ? d + w + (1 - z) * d : z * d : 2 * d + w + (1 - x) * w;
        return box[0] + at;
    }

    private static float part(float a, float low, float high) {
        return Mth.clamp((a - low) / Math.max(1e-4f, high - low), 0.02f, 0.98f);
    }

    /** The mesh must have been skinned for this pose. on is how much of it has been pulled over so far, size how big the body is drawn. */
    void draw(PlayerSkin skin, float on, float size, MultiBufferSource buffers, int light) {
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        float[] to = mesh.skinned(), made = mesh.made();
        EndingRenderer.drape(skin, buffers, (out, as) -> {
            for (int p = 0; p < 4; p++) {
                Hide.Look look = as.apply(look(p, on));
                for (int layer = 0; layer < 2; layer++) layer(out, p, look, to, made, slim, layer, size, light);
            }
        });
    }

    private void layer(VertexConsumer out, int p, Hide.Look look, float[] to, float[] made, boolean slim, int layer, float size, int light) {
        float off = (layer == 0 ? 0.007f : 0.013f) * size;
        for (int c = 0; c < count; c++) {
            if (part[c] != p) continue;
            int s = corner[c] * 6, r = corner[c] * 8;
            float nx = to[s + 3], ny = to[s + 4], nz = to[s + 5];
            out.addVertex(to[s] + nx * off, to[s + 1] + ny * off, to[s + 2] + nz * off, look.color(made[r], made[r + 1], made[r + 2]),
                    ((slim ? uSlim : u)[c] + layer * BOX[p][5]) / 64, (v[c] + layer * BOX[p][6]) / 64, look.mark(made[r], made[r + 1], made[r + 2]), light, nx, ny, nz);
        }
    }

    private Hide.Look look(int p, float on) {
        float[] b = box[p];
        return new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                float rag = 0.030f * Mth.sin(x * 47 + z * 31) + 0.020f * Mth.sin(x * 83 - z * 67 + 1), down = (b[4] - y) / (b[4] - b[1]), gone;
                if (p == HEAD) gone = Math.max((b[1] + 0.045f + rag - y) * 12, (on < 1 ? down + 1 - on * 2 : 0) * 1.5f);
                else if (p == TRUNK) { // open down the back, where it was got out of
                    float open = z < (b[2] + b[5]) / 2 ? (0.045f + 0.05f * (1 - down) + rag * 0.7f - Math.abs(x)) * 16 : 0;
                    gone = Math.max(Math.max((b[1] + 0.10f + rag * 2 - y) * 9, open), (down + 1.2f - on * 2.4f) * 1.5f);
                } else gone = Math.max((b[1] + 0.03f + rag - y) * 9, (down + 1.5f - on * 2.6f) * 1.5f);
                gone = Math.max(gone, 0.75f * (Mth.sin(x * 21 + p * 2 + 2) * Mth.sin(y * 17 + z * 23) - 0.42f)); // it was not made for something this big
                return (int) (255 * Mth.clamp(gone, 0, 1)) << 24 | (int) (255 * Mth.clamp(x * 0.5f + 0.5f, 0, 1)) << 16 | (int) (255 * Mth.clamp(y * 0.5f, 0, 1)) << 8 | (int) (255 * Mth.clamp(z * 0.5f + 0.5f, 0, 1));
            }

            @Override
            public int mark(float x, float y, float z) {
                float wet = p == HEAD ? 0.75f - (y - b[1]) * 2.2f : p == TRUNK ? 0.30f + 0.6f * Math.max(0, (y - b[4] + 0.10f) * 6) : 0.35f + 0.9f * Math.max(0, 1 - (y - b[1]) * 5);
                return (int) (255 * Mth.clamp(wet, 0.12f, 1)) | (int) (255 * 0.24f) << 16;
            }
        };
    }
}
