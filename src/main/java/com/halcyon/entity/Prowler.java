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
import javax.annotation.Nullable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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

    /** Keeps it in the building above ground, if it is in there. */
    protected final com.halcyon.facility.Indoors.Leash leash = new com.halcyon.facility.Indoors.Leash(this);
    private boolean squeezed;
    private int call, still;
    /** Whom it was after, where it last saw them, how often it has looked since, and when it looks next. */
    @Nullable private Player quarry;
    @Nullable private Vec3 seen, listens;
    private int looked, looks;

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

    // ------------------------------------------------------------------ staying in

    /** Whether it may go there: not out of the building that it is in. */
    public boolean mayGo(net.minecraft.core.BlockPos at) {
        return leash.walls() == null || leash.walls().holds(at);
    }

    @Override
    public void move(net.minecraft.world.entity.MoverType type, Vec3 by) {
        super.move(type, level().isClientSide ? by : leash.step(by));
    }

    /** Shot at from outside, where it cannot go, it gets away from there. */
    @Override
    protected void actuallyHurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        super.actuallyHurt(source, amount);
        if (leash.walls() != null && source.getEntity() instanceof Player by && com.halcyon.facility.Indoors.out(by)) com.halcyon.facility.Director.away(this, position());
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

    /** For so many ticks it does nothing by itself, because it listens at a door: see {@link Hideout}. */
    public void hush(int ticks) {
        still = ticks;
    }

    @Override
    protected boolean isImmobile() {
        return still > 0 || super.isImmobile();
    }

    /** It does not look for whoever it lost any more. */
    public void forget() {
        quarry = null;
        listens = null;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        leash.tick();
        if (!isAlive() || isNoAi()) return;
        if (still > 0) {
            still--;
            return;
        }
        search();
        if (call > 0) call--;
        else if ((tickCount + getId()) % 10 == 0 && getTarget() instanceof Player p && p.isAlive() && distanceToSqr(p) < Mth.square(24) && hasLineOfSight(p)) {
            call = CALL_AGAIN;
            for (Prowler other : level().getEntitiesOfClass(Prowler.class, getBoundingBox().inflate(CALL, 10, CALL), o -> o != this && o.isAlive() && o.getTarget() == null && !(o instanceof Frost) && !(o instanceof BroodMother) && !(o instanceof Cast) && !(o instanceof Callus))) {
                other.call = CALL_AGAIN; // it was told, and does not pass it on
                Noise.tell(other, p.position(), 0.5f, p);
            }
        }
    }

    // ------------------------------------------------------------------ having lost somebody

    /** How often it looks again after losing somebody, and how long each look takes. */
    private static final int LOOKS = 4, LOOK = 160;

    /**
     * It does not give up where it lost them. It goes to where it last saw them, then looks further and further out, and
     * stops at lockers and the mouths of ducts to listen. Somebody moving in a duct close by gives themselves away.
     */
    private void search() {
        if (this instanceof Callus) return; // it has ideas of its own
        if (getTarget() instanceof Player p) {
            if (quarry != p || seen == null || (tickCount + getId()) % 5 == 0 && hasLineOfSight(p)) seen = p.position();
            quarry = p;
            looked = 0;
            looks = 0;
            listens = null;
            return;
        }
        if (quarry == null) return;
        if (getTarget() != null || seen == null || looked >= LOOKS || !quarry.isAlive() || quarry.isRemoved() || quarry.level() != level() || com.halcyon.infection.Infection.spared(quarry) && !Hideout.hides(quarry)) {
            quarry = null; // it got them, they are gone, or it has looked long enough
            listens = null;
            return;
        }
        if (listens != null && tickCount % 10 == 0 && position().distanceToSqr(listens) < 16) {
            Player heard = com.halcyon.facility.Director.rustle(this);
            if (heard != null) {
                Noise.tell(this, heard.position(), 0.9f, heard);
                return;
            }
        }
        if (tickCount < looks) return;
        Vec3 to = com.halcyon.facility.Director.search(this, seen, looked++);
        // as often as not it looks behind the right door, if that is not far from there
        if (looked > 1 && Hideout.hides(quarry) && quarry.position().distanceToSqr(seen) < 16 * 16 && random.nextInt(5) < 2) to = Hideout.of(quarry).front();
        looks = tickCount + LOOK;
        if (com.halcyon.Halcyon.CHECKING) com.halcyon.Halcyon.LOGGER.info("SEARCH {} look {} at {} hide {}", getType().toShortString(), looked, to == null ? "-" : net.minecraft.core.BlockPos.containing(to).toShortString(), to != null && level() instanceof net.minecraft.server.level.ServerLevel sl && com.halcyon.facility.Director.byHide(sl, to));
        if (to == null) return;
        listens = level() instanceof net.minecraft.server.level.ServerLevel server && com.halcyon.facility.Director.byHide(server, to) ? to : null;
        com.halcyon.facility.Director.tell(this, to);
    }

    /** Whether it is after the same person. */
    public boolean huntsWith(Prowler other) {
        LivingEntity target = getTarget();
        return target != null && other != this && other.isAlive() && other.getTarget() == target;
    }
}
