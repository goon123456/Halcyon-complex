package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.BloodSim;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pieces of what was inside somebody. They fall, slap down, and lie there for a few minutes. Only a picture: each client has its own. */
public final class Gobbets {
    private static final String[] PIECES = {"gut", "liver", "lung", "clot", "teeth", "curl", "lump"};
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("organs"), PACK = InkhoundRenderer.Types.pack("organs", Halcyon.id("textures/entity/organs.png"));
    private static final int LASTS = 20 * 60 * 3, MOST = 90;
    private static final Random RANDOM = new Random();
    private static final List<Gobbet> all = new ArrayList<>();
    private static HoundMesh mesh;
    private static Object level;

    private static final class Gobbet {
        Vec3 was, at, v;
        final Quaternionf from = new Quaternionf().rotationXYZ(RANDOM.nextFloat() * 6, RANDOM.nextFloat() * 6, RANDOM.nextFloat() * 6), lies = new Quaternionf().rotationY(RANDOM.nextFloat() * 6.28f);
        final Vector3f spin = new Vector3f(RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f).normalize();
        String piece;
        float size;
        int age, down = -1;
    }

    private Gobbets() {}

    static void reload(ResourceManager resources) {
        try {
            mesh = HoundMesh.load(resources, Halcyon.id("creature/organs.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/organs" + map), Halcyon.id("textures/entity/organs" + map + ".png"));
    }

    /** One more, on its way out. which: any number, the same for everyone who sees it. */
    static void spit(Vec3 at, Vec3 v, int which) {
        if (all.size() >= MOST) all.remove(0);
        Gobbet g = new Gobbet();
        g.was = g.at = at;
        g.v = v.add(RANDOM.nextGaussian() * 0.025, RANDOM.nextGaussian() * 0.02, RANDOM.nextGaussian() * 0.025);
        g.piece = PIECES[Math.floorMod(which * 5 + which / 7, PIECES.length)];
        g.size = 0.85f + RANDOM.nextFloat() * 0.4f;
        all.add(g);
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level;
            all.clear();
        }
        if (mc.level == null || mc.isPaused()) return;
        all.removeIf(g -> ++g.age > LASTS);
        for (Gobbet g : all) {
            g.was = g.at;
            if (g.down >= 0) {
                g.down++;
                if (g.age % 20 == 0 && mc.level.getBlockState(BlockPos.containing(g.at.x, g.at.y - 0.1, g.at.z)).isAir()) { // somebody dug the floor away
                    g.down = -1;
                    g.v = Vec3.ZERO;
                }
                continue;
            }
            g.v = g.v.scale(0.98).add(0, -0.045, 0);
            BlockHitResult hit = mc.level.clip(new ClipContext(g.at, g.at.add(g.v), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.MISS) {
                g.at = g.at.add(g.v);
                if (g.age % 2 == 0) BloodSim.spew(g.at, g.v.scale(0.5), 0.01, 1, 0.012f, true);
                continue;
            }
            if (hit.getDirection() != Direction.UP) { // down the wall
                Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                g.at = hit.getLocation().add(n.scale(0.04));
                g.v = new Vec3(n.x * 0.02, Math.min(g.v.y * 0.3, 0), n.z * 0.02);
                continue;
            }
            g.at = hit.getLocation().add(0, 0.026 * g.size, 0);
            boolean first = g.age < 60;
            g.down = 0;
            if (!first) continue;
            BloodSim.spew(g.at.add(0, 0.03, 0), new Vec3(g.v.x * 0.4, 0.05, g.v.z * 0.4), 0.05, 6, 0.016f, true);
            mc.level.playLocalSound(g.at.x, g.at.y, g.at.z, ModSounds.ENDING_SQUELCH.get(), SoundSource.PLAYERS, 0.35f, 1.3f + RANDOM.nextFloat() * 0.3f, false);
        }
    }

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || all.isEmpty() || mesh == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH;
        VertexConsumer out = buffers.getBuffer(type);
        for (Gobbet g : all) {
            Vec3 at = g.was.lerp(g.at, partial);
            if (at.distanceToSqr(camera) > 40 * 40) continue;
            float slap = g.down < 0 ? 0 : Mth.clamp((g.down + partial) / 4, 0, 1), turn = (g.age + partial) * 0.4f, going = Mth.clamp((LASTS - g.age) / 60f, 0, 1);
            Quaternionf q = new Quaternionf(g.from).rotateAxis(g.down < 0 ? turn : (g.age - g.down) * 0.4f, g.spin).slerp(g.lies, slap);
            float flat = 1 - 0.30f * Mth.sin(slap * Mth.PI) * (g.down < 8 ? 1 : 0), size = g.size * (0.3f + 0.7f * going);
            draw(g.piece, out, LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.x, at.y + 0.1, at.z)), (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z), q, size, flat);
        }
        buffers.endBatch(type);
    }

    private static void draw(String piece, VertexConsumer out, int light, float x, float y, float z, Quaternionf q, float size, float flat) {
        float[] v = mesh.made();
        Vector3f middle = mesh.rest[mesh.bone.get(piece)], p = new Vector3f(), n = new Vector3f();
        for (int i : mesh.groups.get(piece)) {
            int o = i * 8;
            p.set(v[o], v[o + 1], v[o + 2]).sub(middle).mul(size, size * flat, size).rotate(q);
            n.set(v[o + 3], v[o + 4], v[o + 5]).rotate(q);
            out.addVertex(p.x + x, p.y + y, p.z + z, -1, v[o + 6], v[o + 7], OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
        }
    }
}
