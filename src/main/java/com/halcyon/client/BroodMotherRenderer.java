package com.halcyon.client;

import com.halcyon.entity.BroodMother;
import com.halcyon.entity.Butcher.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/** The Brood Mother, and until it bursts, what she carries them in, and them. */
public class BroodMotherRenderer extends ButcherRenderer<BroodMother> {
    private final Membrane belly;

    public BroodMotherRenderer(EntityRendererProvider.Context context) {
        super(context, "brood_mother", 1);
        belly = new Membrane(context, "brood_mother_belly");
    }

    @Override
    public void render(BroodMother m, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(m, yaw, partial, stack, buffers, light);
        if (!m.full() || !(m.clientAnimation instanceof ButcherAnimator animator)) return;
        mesh.draw("young", buffers.getBuffer(type()), light);
        if (m.isAlive()) Membrane.push(mesh, animator.pose, m.tickCount + partial, m.state() == State.SLAM || m.state() == State.INHALE ? 0.17f : 0.11f, m.getId());
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, m.yBodyRotO, m.yBodyRot)));
        belly.draw(animator.pose, stack.last(), buffers, light);
        stack.popPose();
    }
}
