package com.halcyon.entity;

import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prowl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What everything that hunts on foot has in common: it finds its way with {@link Prowl}, makes itself small to get through
 * a gap, and lets the others know when it has found somebody.
 */
public abstract class Prowler extends Monster {
    /** How wide and how high it still is with its shoulders drawn in. */
    private static final double THIN = 0.5, LOW = 1.9;
    /** How far the others can be to join in, and how long until it calls them again. */
    private static final double CALL = 32;
    private static final int CALL_AGAIN = 300;

    private boolean squeezed;
    private int call;

    protected Prowler(EntityType<? extends Prowler> type, Level level) {
        super(type, level);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new Prowl(this, level);
    }

    /** Whether shut doors are nothing to it, because it goes through or under them. */
    public boolean ignoresDoors() {
        return false;
    }

    /** What it will not climb over, however low it is. */
    public boolean goesRound(BlockState state) {
        return false;
    }

    // ------------------------------------------------------------------ getting through gaps

    public boolean squeezed() {
        return squeezed;
    }

    /** Only the server knows. What is drawn, and the parts that bullets hit, stay as they are. */
    public void squeeze(boolean on) {
        if (squeezed == on) return;
        squeezed = on;
        setBoundingBox(makeBoundingBox());
    }

    /** How much room it takes up at its full size, or drawn in. */
    public AABB body(boolean thin) {
        AABB full = super.makeBoundingBox();
        return thin ? draw(full) : full;
    }

    private static AABB draw(AABB full) {
        double x = Math.max(0, full.getXsize() - THIN) / 2, z = Math.max(0, full.getZsize() - THIN) / 2;
        return new AABB(full.minX + x, full.minY, full.minZ + z, full.maxX - x, Math.min(full.maxY, full.minY + LOW), full.maxZ - z);
    }

    @Override
    protected AABB makeBoundingBox() {
        return body(squeezed);
    }

    @Override
    public boolean isInWall() {
        return !squeezed && super.isInWall();
    }

    // ------------------------------------------------------------------ together

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive() || isNoAi()) return;
        if (call > 0) call--;
        else if ((tickCount + getId()) % 10 == 0 && getTarget() instanceof Player p && p.isAlive() && distanceToSqr(p) < Mth.square(24) && hasLineOfSight(p)) {
            call = CALL_AGAIN;
            for (Prowler other : level().getEntitiesOfClass(Prowler.class, getBoundingBox().inflate(CALL, 10, CALL), o -> o != this && o.isAlive() && o.getTarget() == null && !(o instanceof Frost) && !(o instanceof BroodMother) && !(o instanceof Cast))) {
                other.call = CALL_AGAIN; // it was told, and does not pass it on
                Noise.tell(other, p.position(), 0.5f, p);
            }
        }
    }

    /** Whether it is after the same person. */
    public boolean huntsWith(Prowler other) {
        LivingEntity target = getTarget();
        return target != null && other != this && other.isAlive() && other.getTarget() == target;
    }
}
