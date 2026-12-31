package com.halcyon.client;

import com.halcyon.entity.Fallen;
import com.halcyon.hunt.Down;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

/** How somebody looks who drags a friend behind them, or has one over their shoulder. */
public final class Holding {
    private Holding() {}

    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        Fallen on = Down.held(who);
        if (on == null) return;
        if (on.lifted()) { // an arm round the backs of their knees
            model.leftArm.xRot = -1.15f;
            model.leftArm.yRot = 0.28f;
            model.leftArm.zRot = 0;
            model.body.xRot = 0.10f;
            return;
        }
        model.body.xRot = 0.30f;
        model.head.z -= 2;
        model.hat.z = model.head.z;
        model.leftArm.z -= 2;
        model.rightArm.z -= 2;
        model.leftArm.xRot = 1.05f;
        model.leftArm.yRot = 0;
        model.leftArm.zRot = -0.10f;
        if (!who.getMainHandItem().isEmpty()) return; // one hand is enough for that, the other one has a pistol
        model.rightArm.xRot = 1.05f;
        model.rightArm.yRot = 0;
        model.rightArm.zRot = 0.10f;
    }
}
