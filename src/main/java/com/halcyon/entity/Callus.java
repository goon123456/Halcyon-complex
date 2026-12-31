package com.halcyon.entity;

import com.halcyon.facility.Maze;
import com.halcyon.hunt.Pursuit;
import com.halcyon.lift.Seat;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Lives in the maze, two of them. Scar has grown over scar until nothing gets through it any more, so nobody ever stops it: it is heard, hidden from,
 * and run from. It always has a rough idea of where people are, knows every hallway by heart, and does not fit through the holes in the walls.
 * With each machine that is put right it is quicker and surer, and when the power comes on it comes straight for them. See {@link Maze}.
 */
public class Callus extends Butcher {
    // the same as in art/creatures/callus.py
    private static final int STRIKE_TICKS = 22, STRIKE_LANDS = 11, ROAR_TICKS = 44;
    /** Ticks between two blows against a shut door. The first lands at once. */
    public static final int POUNDS = 10;
    /** In blocks a second. The first is slower than anybody walks. In the open it is a little slower than somebody running, until they are out of breath. */
    private static final double PROWLS = 3.0, HURRIES = 4.2, CHASES = 5.0, RAGES = 5.3, CATCHES_UP = 8.2;
    /** Without seeing them for this long it has lost them. */
    private static final int LOSES = 70;

    private int think, rang, pounding, unseen;
    /** 0 to 3: how much of the floor is running again. */
    private int anger;
    private boolean raging;
    @Nullable private Vec3 idea;
    private float doorYaw;
    /** The other one. The second of the two is the one that goes round. */
    @Nullable private Callus other;

    public Callus(EntityType<? extends Callus> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1000).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 64);
    }

    @Override public Tearing tearing() { return Tearing.PULL; }
    @Override protected int strikeTicks() { return STRIKE_TICKS; }
    @Override protected int strikeLands() { return STRIKE_LANDS; }
    @Override protected double strikeReach() { return 1.7; }
    @Override protected ResourceKey<DamageType> death() { return Nocturnal.TORN; }
    @Override protected SoundEvent strikeSound() { return ModSounds.CALLUS_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.CALLUS_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.CALLUS_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.CALLUS_GROWL.get(); }
    @Override protected Vec3 head() { return new Vec3(0, state() == State.CHASE ? 1.75 : 2.05, 0.75); }

    /** Whoever sits in the lift is out of its reach, and it can tell. */
    @Override
    protected boolean prey(@Nullable LivingEntity e) {
        return super.prey(e) && Seat.of(e) == null && !(e.getVehicle() instanceof Butcher held && held != this); // nor does it take anybody out of the hands of the other
    }

    /** At a shut door it needs nobody to look at. */
    @Override
    protected State bereft() {
        return pounding > 0 ? State.SLAM : State.ROAM;
    }

    @Override
    protected void enter(State state) {
        if (state == State.SLAM && state() == State.SLAM) return;
        super.enter(state);
        if (state == State.CHASE) unseen = 0;
    }

    // ------------------------------------------------------------------ the two of them

    @Nullable
    private Callus other() {
        return other != null && other.isAlive() && !other.isRemoved() && other.level() == level() ? other : null;
    }

    private boolean second() {
        return other() != null && other().getId() < getId();
    }

    /** Where it is off to. */
    @Nullable
    private Vec3 bound() {
        return getTarget() != null ? getTarget().position() : idea != null ? idea : trail;
    }

    /** The nearest that the other one is not after yet, or else simply the nearest. */
    @Nullable
    private Player pick(double range, boolean sight) {
        Callus o = other();
        if (o != null && o.getTarget() instanceof Player taken) {
            Player best = null;
            for (Player p : level().players())
                if (p != taken && prey(p) && distanceToSqr(p) < range * range && (!sight || hasLineOfSight(p)) && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
            if (best != null) return best;
        }
        return nearest(range, sight);
    }

    /** Behind the other one in the same hallway it hangs back, so that the two are never one heap. */
    private double spaced(Vec3 to, double speed) {
        Callus o = other();
        if (o == null || distanceToSqr(o) > 5 * 5 || holding(o.state()) || o.position().distanceToSqr(to) >= distanceToSqr(to) || distanceToSqr(to) < 5 * 5) return speed;
        return speed * 0.6;
    }

    /** Out of each other when they do meet. */
    private void apart() {
        Callus o = other();
        if (o == null || holding(state()) || pounding > 0) return;
        boolean busy = holding(o.state()); // whoever has its hands full stays where it is
        if (!busy && !second()) return;
        Vec3 off = position().subtract(o.position()).multiply(1, 0, 1);
        double d = off.length();
        if (d > (busy ? 2.8 : 1.7)) return;
        Vec3 way = d < 0.05 ? Vec3.directionFromRotation(0, o.getYRot() + 90) : off.scale(1 / d);
        setDeltaMovement(getDeltaMovement().add(way.scale(0.05)));
    }

    /** Whoever fights loose from one is not at once in the hands of the other. */
    @Override
    protected void throwOff(Player p) {
        super.throwOff(p);
        Callus o = other();
        if (o == null) return;
        o.snatchCooldown = Math.max(o.snatchCooldown, 70);
        o.strikeCooldown = Math.max(o.strikeCooldown, 25);
    }

    // ------------------------------------------------------------------ what it is told

    /** Something hums again that had been quiet. It says what it thinks of that, and goes there. */
    public void stir(Vec3 at) {
        roar(4);
        idea = at;
        think = 160;
        hear(at, 1, null);
    }

    /** The power is on: from now on it knows where everybody is, and wants them. */
    public void rage() {
        raging = true;
        sated = 0;
        if (holding(state()) || pounding > 0) return;
        think = 0;
        setTarget(pick(400, false));
        enter(State.REVEAL);
        roar(6);
    }

    /** Runs up to the doors of the lift, whoever is behind them. */
    public void rush(Vec3 to) {
        if (holding(state()) || pounding > 0) return;
        raging = true;
        setTarget(null);
        idea = to;
        think = 200;
        if (state() != State.ROAM) enter(State.ROAM);
    }

    /** Stands before a shut door and beats on it for so long. */
    public void pound(Vec3 at, float yaw, int ticks) {
        if (holding(state())) return;
        setTarget(null);
        getNavigation().stop();
        teleportTo(at.x, at.y, at.z);
        doorYaw = yaw;
        pounding = ticks;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        enter(State.SLAM);
    }

    public boolean raging() {
        return raging;
    }

    private void roar(float volume) {
        level().playSound(null, getX(), getY() + 2, getZ(), ModSounds.CALLUS_ROAR.get(), SoundSource.HOSTILE, volume, (second() ? 0.84f : 0.96f) + random.nextFloat() * 0.08f);
    }

    // ------------------------------------------------------------------ what it does

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isNoAi() || !isAlive()) return;
        if (rang > 0) rang--;
        if (tickCount % 20 == 0) {
            anger = Maze.anger(this);
            raging = Maze.raging(this);
            other = Maze.other(this);
            if (raging && second() && state() == State.CHASE && getTarget() == other.getTarget()) setTarget(pick(400, false)); // one for each
        }
        apart();
    }

    @Override
    protected void special(State state, @Nullable Player target) {
        getNavigation().stop();
        if (state == State.SLAM) {
            if (--pounding <= 0) enter(State.ROAM);
            else {
                setYRot(doorYaw);
                setYBodyRot(doorYaw);
                setYHeadRot(doorYaw);
            }
        } else if (state == State.REVEAL) {
            if (target != null) face(target.position(), 9);
            if (stateTicks > ROAR_TICKS) enter(target != null ? State.CHASE : State.ROAM);
        } else enter(State.ROAM);
    }

    @Override
    protected void roam() {
        if (sated > 0 && !raging) {
            wander(Pursuit.pace(this, PROWLS));
            return;
        }
        Player seen = stateTicks % 4 == 0 ? pick(26, true) : null;
        if (seen != null) {
            setTarget(seen);
            enter(State.CHASE);
            playSound(ModSounds.CALLUS_ROAR.get(), 2.5f, 1.05f);
            return;
        }
        if (--think <= 0) {
            Player near = pick(400, false);
            think = raging ? 10 : 260 - 60 * anger; // it has another idea of where they are, and each time it is only rough
            if (near != null) {
                double rough = raging ? 0 : 13 - 3 * anger;
                idea = near.position().add(random.nextGaussian() * rough, 0, random.nextGaussian() * rough);
                Vec3 theirs = second() ? other().bound() : null;
                if (!raging && theirs != null && theirs.distanceToSqr(idea) < 14 * 14) { // from the other side
                    Vec3 off = near.position().subtract(other().position()).multiply(1, 0, 1);
                    if (off.lengthSqr() > 1) idea = near.position().add(off.normalize().scale(4 + rough));
                }
                if (raging && distanceToSqr(near) < 60 * 60) {
                    setTarget(near);
                    enter(State.CHASE);
                    return;
                }
            } else idea = null;
        }
        Callus o = other();
        if (o != null && holding(o.state()) && idea != null && o.position().distanceToSqr(idea) < 9) idea = null; // that one is taken
        if (idea == null) wander(Pursuit.pace(this, PROWLS));
        else if (position().subtract(idea).horizontalDistanceSqr() > 6) {
            double far = position().distanceTo(idea);
            way(idea, raging ? CATCHES_UP : far > 44 ? HURRIES + 1 : far > 22 ? HURRIES : PROWLS + 0.35 * anger);
        } else {
            getNavigation().stop(); // it stands and listens
            think = Math.min(think, 60);
        }
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        unseen = seen ? 0 : unseen + 1;
        if (raging) {
            lostSight = 0;
            double speed = gap > 22 ? CATCHES_UP : gap > 9 ? 6.4 : RAGES;
            if (seen && gap < 12) go(Pursuit.cutOff(this, target, speed), Pursuit.pace(this, target, spaced(target.position(), speed)));
            else way(target.position(), speed);
            return;
        }
        if (seen) go(Pursuit.cutOff(this, target, CHASES + 0.1 * anger), Pursuit.pace(this, target, spaced(target.position(), CHASES + 0.1 * anger)));
        else if (unseen > LOSES || trail == null || position().distanceToSqr(trail) < 3 && unseen > 12) { // round the corner, and nobody there
            setTarget(null);
            idea = trail;
            think = 120;
            playSound(growl(), 2.2f, 0.85f);
            enter(State.SEARCH);
        } else go(trail, Pursuit.pace(this, CHASES));
    }

    private int step;
    @Nullable private Vec3 next;

    /** The way there through the hallways, a few corners at a time: it has them by heart, and nobody has to work out all of it again and again. */
    private void way(Vec3 to, double speed) {
        if (--step <= 0 || next == null || position().subtract(next).horizontalDistanceSqr() < 9) {
            step = 14;
            Vec3 theirs = second() ? other().bound() : null;
            List<BlockPos> route = theirs == null ? Maze.route(this, BlockPos.containing(to)) : Maze.around(this, BlockPos.containing(to), other(), BlockPos.containing(theirs));
            next = route.size() <= 4 ? to : Vec3.atBottomCenterOf(route.get(4));
        }
        go(next, Pursuit.pace(this, spaced(to, speed)));
    }

    // ------------------------------------------------------------------ nothing gets through it

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        return 0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (!(level() instanceof ServerLevel server) || !isAlive()) return false;
        if (rang == 0 && source.getEntity() != null) {
            rang = 2;
            playSound(ModSounds.CALLUS_THUD.get(), 1.3f, 0.9f + random.nextFloat() * 0.2f);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CONCRETE.get().defaultBlockState()), getX(), getY() + 1.7, getZ(), 6, 0.4, 0.5, 0.4, 0.05);
        }
        if (source.getEntity() instanceof Player by && prey(by) && !isNoAi()) { // all it does is tell it where they are
            State s = state();
            trail = by.position();
            if (s.ordinal() <= State.SLIP.ordinal() && s != State.DAZED) {
                sated = 0;
                setTarget(by);
                enter(State.CHASE);
            }
        }
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {}

    // ------------------------------------------------------------------ the rest

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return level().getDifficulty() == Difficulty.PEACEFUL;
    }

    /** Through walls, and from a good way off. That is all the warning there is. */
    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState block) {
        playSound(step(), state() == State.CHASE || raging ? 2.6f : 1.7f, 0.92f + random.nextFloat() * 0.14f);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 90;
    }

    @Override
    protected float getSoundVolume() {
        return 1.8f;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.4, 1.4, 2.4);
    }
}
