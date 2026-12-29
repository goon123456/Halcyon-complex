package com.halcyon.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The two that are all neck. Where the neck is at every moment is worked out here, on both sides, so that bullets meet the head where client/SerpentAnimator.java draws it. */
public abstract class Serpent extends Swallower {
    /** How it holds itself: height of the neck, how far ahead of where the body leaves the ground, its tilt in degrees, how far the mouth is open, and how fast it gets there. */
    public record Hold(float up, float ahead, float tilt, float gape, float rate) {}

    protected final SwallowerPart[] parts;
    /** Now, and a tick ago: up, ahead, tilt, gape. */
    public final float[] neck = new float[4], neckOld = new float[4];
    private boolean held;

    protected Serpent(EntityType<? extends Serpent> type, Level level) {
        super(type, level);
        parts = pieces();
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    protected abstract SwallowerPart[] pieces();

    protected abstract Hold hold(State state);

    /** Puts every piece where that length of it is. */
    protected abstract void lay();

    /** How far past the neck the middle of the mouth is. */
    protected abstract double snout();

    /** Whether it stands in a hole, and does not lie along the ground. */
    public abstract boolean rooted();

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public SwallowerPart[] getParts() {
        return parts;
    }

    @Override
    public Vec3 mouth() {
        double tilt = neck[2] * Mth.DEG_TO_RAD;
        return new Vec3(0, neck[0] + Math.sin(tilt) * snout(), neck[1] + Math.cos(tilt) * snout());
    }

    @Override
    public Vec3 down() {
        double tilt = neck[2] * Mth.DEG_TO_RAD;
        return new Vec3(0, -Math.sin(tilt), -Math.cos(tilt));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        Hold to = isAlive() ? hold(state()) : dead();
        float[] want = {isAlive() ? Math.min(to.up, room()) : to.up, to.ahead, to.tilt, to.gape};
        float k = held ? 1 - (float) Math.exp(-to.rate) : 1;
        for (int i = 0; i < 4; i++) {
            neckOld[i] = held ? neck[i] : want[i];
            neck[i] += (want[i] - neck[i]) * k;
        }
        held = true;
        lay();
    }

    protected abstract Hold dead();

    /** How high it can hold its neck here. */
    private float room() {
        Vec3 from = position().add(0, 0.3, 0);
        for (int i = 1; i <= 4; i++) {
            var at = net.minecraft.core.BlockPos.containing(from.x, from.y + i, from.z);
            var shape = level().getBlockState(at).getCollisionShape(level(), at);
            if (!shape.isEmpty()) return Math.max(0.35f, (float) (at.getY() + shape.min(net.minecraft.core.Direction.Axis.Y) - getY()) - 0.35f);
        }
        return 9;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(11, 4.5, 11);
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }
}
