package com.halcyon.client;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Outgrowth;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Outgrowth, and what it wears of the player it came out of: PARTS is the same as in art/creatures/outgrowth.py. */
public class OutgrowthRenderer extends ButcherRenderer<Outgrowth> {
    /** bone: the one it hangs on. part: of the player. at, and turned by x y z degrees. */
    private record Worn(String bone, String part, Vector3f at, Quaternionf turn) {
        Worn(String bone, String part, float x, float y, float z, float rx, float ry, float rz) {
            this(bone, part, new Vector3f(x, y, z), new Quaternionf().rotationYXZ(ry * Mth.DEG_TO_RAD, rx * Mth.DEG_TO_RAD, rz * Mth.DEG_TO_RAD));
        }
    }

    private static final Worn[] PARTS = {new Worn("head", "head", 0, -0.02f, 0.03f, -6, 8, 0), new Worn("limb_l", "arm_l", 0, -0.03f, -0.01f, -14, 0, 168),
            new Worn("limb_r", "arm_r", 0.02f, 0, 0.01f, -62, 0, -62), new Worn("back", "torso", 0, -0.02f, 0.02f, -64, 0, 0)};

    public OutgrowthRenderer(EntityRendererProvider.Context context) {
        super(context, "outgrowth", 0.6f);
    }

    @Override
    public void render(Outgrowth b, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        LastMoments.Scene scene = LastMoments.with(b);
        boolean born = scene != null && scene.kind == Ending.Kind.BIRTH;
        float t = born ? scene.time(partial) : 1000;
        if (born ? t < Ending.BURST : b.state() == Butcher.State.DRESS && b.clientStateAge < 12) return;
        if (born) light = LastMoments.light(b, light);
        float out = born ? over(t, Ending.BURST, Ending.BURST + 50) : 1;
        stack.pushPose();
        stack.translate(0, 0.42f * (1 - out), 0);
        stack.scale(0.35f + 0.65f * out, 0.35f + 0.65f * out, 0.35f + 0.65f * out);
        super.render(b, yaw, partial, stack, buffers, light);

        Minecraft mc = Minecraft.getInstance();
        PlayerSkin skin = DefaultPlayerSkin.get(b.getUUID());
        if (b.owner() != null) {
            PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(b.owner());
            skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(b.owner());
        }
        Armor armor = Armor.dead(b, b.owner(), b.worn()); // it takes what is on them as well, and goes on wearing it
        HoundPose pose = ButcherAnimator.of(b, mesh).pose;
        float size = 0.35f + 0.65f * out, turned = Mth.rotLerp(partial, b.yBodyRotO, b.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(-turned));
        for (Worn w : PARTS) {
            int bone = mesh.bone.get(w.bone);
            Quaternionf turn = new Quaternionf(pose.globalRotation[bone]).mul(w.turn);
            Vector3f at = new Vector3f(w.at).rotate(pose.globalRotation[bone]).add(pose.globalPosition[bone]);
            float grown = 1;
            if (born && w.part.equals("torso")) grown = over(t, Ending.BURST + 6, Ending.BURST + 40);
            else if (born) { // it reaches back for it
                float k = over(t, Ending.TAKE, Ending.TAKE + 22);
                if (k <= 0) continue;
                HoundPose body = scene.pose(partial);
                int from = EndingRenderer.bones.bone.get(w.part);
                Quaternionf back = new Quaternionf().rotationY((turned - scene.ending.getYRot()) * Mth.DEG_TO_RAD);
                Vector3f start = EndingRenderer.pivot(w.part, skin).sub(EndingRenderer.bones.rest[from]).rotate(body.globalRotation[from]).add(body.globalPosition[from]);
                net.minecraft.world.phys.Vec3 gap = scene.ending.position().subtract(b.getPosition(partial)).yRot(turned * Mth.DEG_TO_RAD);
                start.rotate(back).add(gap.toVector3f()).sub(0, 0.42f * (1 - out), 0).div(size);
                at = start.lerp(at, k).add(0, 0.30f * Mth.sin(k * Mth.PI), 0);
                turn = back.mul(body.globalRotation[from]).slerp(turn, k);
                grown = Mth.lerp(k, 1 / size, 1);
            }
            if (grown > 0.02f) EndingRenderer.wear(skin, w.part.equals("torso") ? Armor.NONE : armor, w.part, at, turn, grown, stack.last(), buffers, light);
        }
        stack.popPose();
    }

    private static float over(float t, float a, float b) {
        return LastMoments.ramp(t, a, b);
    }
}
