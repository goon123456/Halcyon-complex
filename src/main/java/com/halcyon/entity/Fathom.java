package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Something that was a diver, and has the rest of the dive team in it. It hangs in flooded rooms behind a lamp that looks like a
 * colleague's. When the lamp goes out it is coming. It only lives in water: whoever gets out of the water is out of its reach.
 */
public class Fathom extends Swallower {
    /** Blocks a tick: looking about, after someone, and the last rush with its mouth open. */
    private static final double CRUISE = 0.09, CHASE = 0.31, RUSH = 0.74;
    /** Where its lamp hangs: left, up, forward. The sculpt has it there. */
    private static final Vec3 LAMP = new Vec3(0, 1.90, 1.44);
    private double pace;
    private int repath, dry, side, calm;
    private boolean dodged;
    private Vec3 aim = Vec3.ZERO;

    public Fathom(EntityType<? extends Fathom> type, Level level) {
        super(type, level);
        moveControl = new Drift();
        setPathfindingMalus(PathType.WATER, 0);
        xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 170).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.getAvailableGoals().removeIf(g -> g.getGoal() instanceof FloatGoal); // it stays down
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override public boolean isPushedByFluid() { return false; }
    @Override protected boolean canRide(net.minecraft.world.entity.Entity vehicle) { return false; }

    // ------------------------------------------------------------------ where its mouth is

    @Override
    public Vec3 mouth() {
        return switch (state()) {
            case JAWS, GULP -> new Vec3(0, 1.0, 1.05);
            case DIGEST -> new Vec3(0, 1.0, 0.2);
            case SPIT -> new Vec3(0, 0.95, 1.3);
            default -> new Vec3(0, 1.0, 0.9);
        };
    }

    @Override
    public Vec3 down() {
        return new Vec3(0, -0.12, -0.99);
    }

    @Override protected double eyes() { return 0.1; }
    @Override public double reach() { return 2.7; }
    @Override protected double headSize() { return 0.75; }
    @Override public Vec3 bodyAt() { return toWorld(new Vec3(0, 1.0, -0.5)); }

    /** Where its lamp is, for the light it gives. */
    public Vec3 lampAt(float partial) {
        return getPosition(partial).add(LAMP.yRot(-Mth.rotLerp(partial, yBodyRotO, yBodyRot) * Mth.DEG_TO_RAD));
    }

    /** 0 dark, 1 as a diver's lamp, more when it flares. It goes dark to hunt. */
    public float lamp() {
        if (!isAlive()) return 0;
        return switch (state()) {
            case LURK, ROAM -> 1;
            case WIND -> 1.8f;
            case STUNNED -> tickCount / 3 % 2 == 0 ? 1 : 0;
            case DIGEST -> 0.5f;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ swimming

    /** It steers itself: the path says where to, and this how fast. */
    private final class Drift extends MoveControl {
        Drift() {
            super(Fathom.this);
        }

        @Override
        public void tick() {
            boolean wet = isInWater();
            setNoGravity(wet);
            if (!wet) return;
            Vec3 v = getDeltaMovement();
            if (operation == Operation.MOVE_TO && !state().holding() && state() != State.LUNGE) {
                operation = Operation.WAIT;
                Vec3 to = new Vec3(wantedX - getX(), wantedY - getY(), wantedZ - getZ());
                double far = to.length();
                if (far > 0.1) {
                    v = v.add(to.scale(Math.min(pace, far) / far).subtract(v).scale(0.16));
                    if (state() != State.WIND) face(position().add(to), 9);
                }
            } else if (state() != State.LUNGE) v = v.scale(0.86).add(0, 0.0015 * Mth.sin(tickCount * 0.07f), 0);
            setDeltaMovement(v);
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (isEffectiveAi() && isInWater()) {
            move(MoverType.SELF, getDeltaMovement());
            calculateEntityAnimation(false);
        } else super.travel(input);
    }

    private int bumped, around;

    private void swim(Vec3 to, double speed, boolean direct) {
        pace = speed;
        // straight at what it sees is no good when its body does not fit past a corner or a prop: then it finds a way round for a while
        if (direct && around > 0) {
            around--;
            direct = false;
        } else if (direct && (horizontalCollision || verticalCollision) && getDeltaMovement().lengthSqr() < 0.03 * 0.03) {
            if (++bumped > 10) {
                bumped = 0;
                around = 60;
                repath = 0;
            }
        } else if (bumped > 0) bumped--;
        if (direct) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(to.x, to.y, to.z, 1);
        } else if (--repath <= 0 || getNavigation().isDone()) {
            repath = 8;
            getNavigation().moveTo(to.x, to.y, to.z, 1);
        }
    }

    @Override
    protected void wander(double speed) {
        pace = CRUISE;
        if (!getNavigation().isDone() || random.nextInt(50) != 0) return;
        Vec3 to = BehaviorUtils.getRandomSwimmablePos(this, 12, 5);
        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 1);
    }

    /** A floor has room for one. Another that the floor sends while one is about goes again before anyone sees it. */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason, @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        if (reason == net.minecraft.world.entity.MobSpawnType.SPAWNER && !level.getEntitiesOfClass(Fathom.class, getBoundingBox().inflate(160), f -> f != this && f.isAlive()).isEmpty()) spare = true;
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    private boolean spare;

    @Override
    public void baseTick() {
        super.baseTick();
        if (spare && !level().isClientSide) discard();
    }

    // ------------------------------------------------------------------ hunting

    @Override
    protected boolean prey(@Nullable net.minecraft.world.entity.LivingEntity e) {
        return super.prey(e) && isInWater();
    }

    @Override
    protected void hunt(State state, @Nullable Player target) {
        if (!isInWater()) { // washed up: it can only thrash
            getNavigation().stop();
            if (state != State.LURK) enter(State.LURK);
            return;
        }
        if (target == null && sated == 0 && (state == State.LURK || state == State.ROAM) && tickCount % 5 == 0) {
            Player near = nearest(20, true);
            if (near == null) near = nearest(6, false);
            if (near != null && near.isInWater()) setTarget(target = near);
        }
        switch (state) {
            case LURK, ROAM -> {
                if (target != null) {
                    lost = dry = 0;
                    enter(State.HUNT);
                    playSound(ModSounds.FATHOM_CALL.get(), 2.2f, pitch());
                    return;
                }
                if (state == State.ROAM) wander(CRUISE);
                else getNavigation().stop();
                if (state == State.LURK && stateTicks % 130 == 60 && random.nextInt(3) == 0) playSound(ModSounds.FATHOM_LURE.get(), 1.4f, pitch()); // somebody knocking on a pipe
                if (state == State.LURK && stateTicks > 500) enter(State.ROAM);
                else if (state == State.ROAM && stateTicks > 400) enter(State.LURK);
            }
            case HUNT -> after(target);
            case WIND -> wind(target);
            case LUNGE -> lunge();
            default -> {
                getNavigation().stop();
                if (stateTicks > 30) enter(State.HUNT);
            }
        }
    }

    private void after(Player target) {
        boolean seen = hasLineOfSight(target);
        lost = seen ? 0 : lost + 1;
        dry = target.isInWater() ? 0 : dry + 1;
        if (lost > 240 || dry > 160) { // out of sight, or out of the water: it waits under them with its lamp lit
            setTarget(null);
            enter(State.LURK);
            return;
        }
        Vec3 to = target.position().add(0, -0.15, 0);
        double d = distanceTo(target);
        swim(to, d > 9 ? CHASE * 1.15 : CHASE, seen);
        if (!seen || cooldown > 0 || d > 6.2 || !target.isInWater() || target.isPassenger()) return;
        if (!Prompts.free(target) || Prompts.frozen(target)) return; // something else has them: it circles until they can answer
        enter(State.WIND);
        dodged = false;
        side = random.nextBoolean() ? 1 : -1;
        playSound(ModSounds.FATHOM_CALL.get(), 2.0f, 1.3f);
        calm = Prompts.window(target, 24);
        Prompts.press(target, this, side > 0 ? Prompts.Action.LEFT : Prompts.Action.RIGHT, calm, true, "kick", ok -> dodged = ok);
    }

    private void wind(Player target) {
        face(target.position(), 14);
        swim(target.position().add(0, -0.15, 0), 0.05, true);
        if (stateTicks < calm + 1) return;
        Vec3 to = target.position().add(0, -0.15, 0).subtract(position());
        aim = to.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, getYRot()) : to.normalize();
        if (dodged) {
            Vec3 left = new Vec3(aim.z, 0, -aim.x).normalize().scale(side);
            target.setDeltaMovement(left.x * 0.8, 0.15, left.z * 0.8);
            target.hurtMarked = true;
        }
        enter(State.LUNGE);
        playSound(ModSounds.FATHOM_STRIKE.get(), 2.0f, pitch());
    }

    private void lunge() {
        getNavigation().stop();
        Vec3 jaws = toWorld(mouth());
        if (!dodged && stateTicks > 1) for (Player p : level().players()) {
            if (!prey(p) || p.isPassenger() || !p.isInWater()) continue;
            if (p.getBoundingBox().inflate(0.55).contains(jaws) || p.getBoundingBox().getCenter().distanceToSqr(jaws) < 1.5 * 1.5) {
                take(p);
                return;
            }
        }
        if (stateTicks > 9 || (horizontalCollision || verticalCollision) && stateTicks > 2) {
            Prompts.cancel(this);
            cooldown = dodged ? 70 : 34;
            setDeltaMovement(getDeltaMovement().scale(0.3));
            enter(State.RECOVER);
            return;
        }
        setDeltaMovement(aim.scale(RUSH));
        hasImpulse = true;
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.2, 1.2, 2.2);
    }

    @Override protected SoundEvent voice() { return ModSounds.FATHOM_CALL.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.FATHOM_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.FATHOM_DEATH.get(); }
    @Override protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState block) {}
}
