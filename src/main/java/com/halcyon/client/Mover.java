package com.halcyon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** How something with clips holds itself: what it is doing, blended with what it did before, and steps that go with the ground it covers. */
final class Mover {
    final HoundMesh mesh;
    final HoundPose pose;
    private final HoundPose from, to;
    private float last = -1, fade = 1, over = 4;
    private Vec3 at = Vec3.ZERO;
    private int doing = -1;
    float speed, walk, run, idle, time, gone;

    Mover(HoundMesh mesh, float seed) {
        this.mesh = mesh;
        pose = new HoundPose(mesh);
        from = new HoundPose(mesh);
        to = new HoundPose(mesh);
        idle = seed;
    }

    /** The one an entity keeps, or a new one for it. */
    static Mover of(Object kept, HoundMesh mesh, int id) {
        return kept instanceof Mover m && m.mesh == mesh ? m : new Mover(mesh, id * 0.37f % 1);
    }

    /** @param what changes when it begins to do something else, which it then takes `over` ticks to get into */
    void move(float now, Vec3 where, int what, float over, Consumer<Mover> how) {
        if (last < 0) {
            last = now;
            at = where;
            doing = what;
        }
        float dt = Mth.clamp(now - last, 0, 5), moved = (float) Math.min(where.subtract(at).horizontalDistance(), 1);
        time = now;
        last = now;
        at = where;
        if (dt > 0) speed += (moved / dt - speed) * (1 - (float) Math.exp(-dt * 0.5f));
        if (what != doing) {
            from.set(pose);
            fade = 0;
            doing = what;
            this.over = over;
        }
        gone += moved;
        if (mesh.clips.containsKey("walk")) walk += moved / mesh.clips.get("walk").distance();
        if (mesh.clips.containsKey("run")) run += moved / mesh.clips.get("run").distance();
        if (mesh.clips.containsKey("idle")) idle += dt / 20f / mesh.clips.get("idle").seconds();
        how.accept(this);
        if (fade < 1) {
            fade = Math.min(1, fade + dt / this.over);
            to.set(pose);
            pose.set(from);
            pose.blend(to, fade * fade * (3 - 2 * fade));
        }
    }

    /** How far into a clip it is that goes by the ground it covers. */
    float covered(String clip) {
        return gone / mesh.clips.get(clip).distance() % 1;
    }

    /** A clip that is not over at its end stays there. */
    void play(String clip, float ticks) {
        HoundMesh.Clip c = mesh.clips.get(clip);
        float u = ticks / 20f / c.seconds();
        pose.clip(clip, c.loops() ? u % 1 : Mth.clamp(u, 0, 1), 1);
    }

    /** Standing, walking or running, by how fast it goes, in blocks a tick. */
    void gait(float walks, float runs) {
        pose.clip("idle", idle % 1, 1);
        pose.clip("walk", walk % 1, Mth.clamp(speed / walks, 0, 1));
        if (runs > 0) pose.clip("run", run % 1, Mth.clamp((speed - walks * 1.6f) / (runs - walks * 1.6f), 0, 1));
    }

    void flinch(float ticks, float much) {
        float length = mesh.clips.get("flinch").seconds() * 20;
        if (ticks < length) pose.clip("flinch", ticks / length, much * Mth.sin(Mth.PI * ticks / length));
    }

    /** What is at that place of the resting body, now. */
    Vector3f place(String bone, float x, float y, float z) {
        int b = mesh.bone.get(bone);
        return new Vector3f(x, y, z).sub(mesh.rest[b]).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]);
    }

    /** Moves the stack to a place on it, with up and out the way they are given for the resting body. */
    void onto(PoseStack stack, String bone, float x, float y, float z, Vector3f up, Vector3f out) {
        Vector3f p = place(bone, x, y, z), side = new Vector3f(up).cross(out).normalize();
        stack.translate(p.x, p.y, p.z);
        stack.mulPose(new Quaternionf(pose.globalRotation[mesh.bone.get(bone)]).mul(new Quaternionf().setFromNormalized(new org.joml.Matrix3f(side, new Vector3f(up).normalize(), new Vector3f(out).normalize()))));
    }

    // ------------------------------------------------------------------ what it is drawn with

    /** Its own look, and the one for when a shader pack does the lighting. */
    record Skin(RenderType flesh, RenderType pack) {
        static Skin of(String name) {
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(com.halcyon.Halcyon.id("hd/" + name + map), com.halcyon.Halcyon.id("textures/entity/" + name + map + ".png"));
            return new Skin(InkhoundRenderer.Types.flesh(name), InkhoundRenderer.Types.pack(name, com.halcyon.Halcyon.id("textures/entity/" + name + ".png")));
        }

        RenderType type() {
            return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? pack : flesh;
        }
    }

    static HoundMesh load(net.minecraft.client.renderer.entity.EntityRendererProvider.Context context, String name) {
        try {
            return HoundMesh.load(context.getResourceManager(), com.halcyon.Halcyon.id("creature/" + name + ".hmdl"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Whether that is further from the camera than so many blocks. */
    static boolean beyond(Vec3 where, double blocks) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(where) > blocks * blocks;
    }
}
