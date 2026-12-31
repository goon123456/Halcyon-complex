package com.halcyon.client;

import com.halcyon.lift.Seat;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** The clip of sitting down on a {@link Seat}: the legs fold as they are lowered, and not all at once as on a horse. */
public final class Sitting {
    private Sitting() {}

    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        Seat seat = Seat.of(who);
        if (seat == null) return;
        float down = seat.down(Mth.clamp(partial, 0, 1));
        // the game has already sat them: take that back by as much as they are not down yet
        model.rightLeg.xRot *= down; model.leftLeg.xRot *= down;
        model.rightLeg.yRot *= down; model.leftLeg.yRot *= down;
        model.rightLeg.zRot *= down; model.leftLeg.zRot *= down;
        float lean = Mth.sin(down * Mth.PI) * .32f; // they bend forward on the way down, and reach back for the seat
        model.body.xRot += lean;
        model.head.z -= lean * 4; model.hat.z = model.head.z;
        model.rightArm.z -= lean * 4; model.leftArm.z -= lean * 4;
        model.rightArm.xRot = Mth.lerp(down, model.rightArm.xRot, -.55f) + lean * 1.6f;
        model.leftArm.xRot = Mth.lerp(down, model.leftArm.xRot, -.55f) + lean * 1.6f;
        float back = LiftRide.slump(partial), away = LiftRide.cower(partial), breath = Mth.sin((who.tickCount + partial) * .21f);
        if (back > 0 || away > 0) { // out of the maze: they hang there, and then they are pressed against the wall with their arms up
            model.head.xRot = Mth.lerp(back, model.head.xRot, -.62f + .05f * breath);
            model.body.xRot -= back * (.10f + .02f * breath);
            model.rightArm.xRot = Mth.lerp(back, model.rightArm.xRot, -.12f) - away * 1.15f;
            model.leftArm.xRot = Mth.lerp(back, model.leftArm.xRot, -.12f) - away * 1.3f;
            model.rightArm.zRot += back * .22f - away * .12f;
            model.leftArm.zRot -= back * .22f - away * .12f;
            model.rightArm.yRot -= away * .45f;
            model.leftArm.yRot += away * .45f;
            model.head.zRot += back * .12f;
            model.hat.copyFrom(model.head);
        }
        model.rightLeg.z += lean * 3; model.leftLeg.z += lean * 3;
    }
}
