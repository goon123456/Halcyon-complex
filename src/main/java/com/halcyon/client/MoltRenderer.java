package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Husk;
import com.halcyon.entity.Molt;
import com.halcyon.entity.Molt.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Molt, as big as it has got, whoever it has on, and the skins it leaves behind. */
public class MoltRenderer extends EntityRenderer<Molt> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/molt_young.png");
    private static HoundMesh young, youngFar, grown, grownFar, husk, huskFar;
    private static Mover.Skin small, big, empty;

    public MoltRenderer(EntityRendererProvider.Context context) {
        super(context);
        young = Mover.load(context, "molt_young");
        youngFar = Mover.load(context, "molt_young_far");
        grown = Mover.load(context, "molt_grown");
        grownFar = Mover.load(context, "molt_grown_far");
        husk = Mover.load(context, "molt_husk");
        huskFar = Mover.load(context, "molt_husk_far");
        small = Mover.Skin.of("molt_young");
        big = Mover.Skin.of("molt_grown");
        empty = Mover.Skin.of("molt_husk");
    }

    private static float ramp(float t, float a, float b) {
        return Spatter.ramp(t, a, b);
    }

    private static void draw(HoundMesh mesh, HoundPose pose, Mover.Skin look, PoseStack stack, MultiBufferSource buffers, int light) {
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        mesh.draw("all", buffers.getBuffer(look.type()), light);
    }

    @Override
    public void render(Molt e, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        State state = e.state();
        if (state == State.HIDDEN) return;
        boolean large = e.stage() >= 2, dead = e.deathTime > 0;
        HoundMesh mesh = large ? grown : young;
        Mover m = Mover.of(e.clientAnimation, mesh, e.getId());
        e.clientAnimation = m;
        float t = Math.max(0, e.clientStateAge - 1 + partial), time = e.tickCount + partial, k = e.size();
        LastMoments.Scene scene = LastMoments.with(e);
        float last = scene == null ? -1 : scene.time(partial);
        Vec3 here = e.getPosition(partial);
        m.move(time, new Vec3(here.x / k, 0, here.z / k), dead ? 100 : scene != null ? last < Ending.DRESSES ? 101 : 102 : state.ordinal(), 4, x -> {
            if (dead) x.play("death", e.deathTime - 1 + partial);
            else if (scene != null) x.play(last < Ending.DRESSES ? "hold" : last > Ending.DRESSES && last < Ending.DRESSES + 40 ? "split" : "idle", last < Ending.DRESSES ? time : last > Ending.DRESSES && last < Ending.DRESSES + 40 ? 9 + 6 * Mth.sin(last * 0.4f) : time);
            else switch (state) {
                case BURST -> x.play("claw", Math.min(22, t * 1.35f));
                case CLAW -> x.play("claw", t);
                case SLAM -> x.play("slam", t);
                case SNATCH -> x.play("snatch", t);
                case PEEL -> x.play("hold", t);
                case SPLIT -> x.play("split", t);
                case CLIMB -> x.play("climb", t);
                case STUN -> x.play("stun", t);
                default -> x.gait(0.062f, 0.15f / (0.55f + 0.45f * k));
            }
        });
        if (!dead) m.flinch(e.clientFlinchAge + partial, 0.55f);
        m.pose.solve();
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot)));
        float grows = state == State.CLIMB ? Mth.lerp(ramp(t, 0, 46), Molt.SIZES[Math.max(0, e.stage() - 1)] * 0.82f, k) : k;
        stack.scale(grows, grows, grows);
        light = LevelRenderer.getLightColor(e.level(), BlockPos.containing(here.x, here.y + 1.2 * k, here.z));
        draw(Mover.beyond(here, 9 + 4 * k) ? large ? grownFar : youngFar : mesh, m.pose, large ? big : small, stack, buffers, light);
        UUID who = e.wears().orElse(null);
        if (who != null) {
            float on = scene != null && scene.ending.owner().equals(who) ? ramp(last, Ending.DRESSES + 4, Ending.DRESSES + 40) : 1;
            if (on > 0.02f) worn(m, who, on, large, stack, buffers, light);
        }
        stack.popPose();
        super.render(e, yaw, partial, stack, buffers, light);
    }

    /** Somebody's skin, on something that is not them. It does not fit. */
    private static void worn(Mover m, UUID who, float on, boolean large, PoseStack stack, MultiBufferSource buffers, int light) {
        String[] parts = {"torso", "arm_l", "arm_r", "head"}, bones = {"chest", "arm_l", "arm_r", "head"};
        for (int i = 0; i < parts.length; i++) {
            float k = Mth.clamp(on * 1.6f - 0.2f * i, 0, 1);
            if (k < 0.02f) continue;
            int b = m.mesh.bone.get(bones[i]);
            Quaternionf turn = new Quaternionf(m.pose.globalRotation[b]);
            Vector3f at = switch (i) {
                case 0 -> m.place("chest", 0, 0.72f, large ? 0.03f : 0);
                case 3 -> m.place("head", 0.015f, m.mesh.rest[b].y - 0.045f, m.mesh.rest[b].z + 0.03f);
                default -> new Vector3f(m.pose.globalPosition[b]);
            };
            if (i == 1 || i == 2) turn.rotateZ((i == 1 ? 1 : -1) * 0.48f);
            if (i == 3) turn.rotateZ(0.20f).rotateY(0.12f); // it has not got the eyes where they belong
            EndingRenderer.wear(ArmRenderer.skin(who), parts[i], at, turn, (i == 3 ? 1.06f : large ? 1.35f : 1.05f) * k, stack.last(), buffers, light);
        }
    }

    @Override protected boolean shouldShowName(Molt e) { return false; }
    @Override public ResourceLocation getTextureLocation(Molt e) { return TEXTURE; }

    /** One that has been left. */
    public static class Skins extends EntityRenderer<Husk> {
        public Skins(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.25f;
        }

        @Override
        public void render(Husk h, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            if (husk == null) return;
            HoundPose pose = h.clientAnimation instanceof HoundPose p && p.rotation.length == husk.boneCount ? p : new HoundPose(husk);
            h.clientAnimation = pose;
            float time = h.tickCount + partial, hit = h.clientHit + partial;
            if (h.deathTime > 0) pose.clip("fall", Mth.clamp((h.deathTime - 1 + partial) / 20, 0, 1), 1);
            else {
                pose.clip("idle", (time / 80 + h.getId() * 0.31f) % 1, 1);
                if (hit < 12) pose.clip("stir", hit / 12, 1 - hit / 12);
                if (h.full()) { // somebody is breathing, and looks up when nobody should be there to see it
                    float b = Mth.sin(time * 0.13f);
                    pose.turn("chest", 2.2f * b, 0, 0);
                    pose.turn("head", -5 - 4 * Mth.sin(time * 0.041f), 7 * Mth.sin(time * 0.029f), -4);
                    pose.turn("grip_l", 9 * Math.max(0, Mth.sin(time * 0.17f)), 0, 0);
                }
            }
            pose.solve();
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-h.getYRot()));
            stack.scale(h.size(), h.size(), h.size());
            draw(Mover.beyond(h.position(), 9 + 3 * h.size()) ? huskFar : husk, pose, empty, stack, buffers, light);
            stack.popPose();
            super.render(h, yaw, partial, stack, buffers, light);
        }

        @Override protected boolean shouldShowName(Husk h) { return false; }
        @Override public ResourceLocation getTextureLocation(Husk h) { return TEXTURE; }
    }
}
