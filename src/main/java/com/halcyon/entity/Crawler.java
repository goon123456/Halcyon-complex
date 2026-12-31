package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What the Brood Mother has. It has no eyes and four hands. It jumps at people and holds on, and it gets into anybody that is lying
 * about, where it stops being one and starts being three.
 */
public class Crawler extends Prowler {
    public enum State { HATCH, ROAM, HUNT, LEAP, LATCH, SEEK, BURROW }

    public static final byte EVENT_FLINCH = 74;
    // the same as in art/creatures/brood_young.py
    private static final int HATCH_TICKS = 32, LEAP_TICKS = 18, BURROW_TICKS = 34, MOST = 12;
    private static final double SENSE = 20;
    private static final float GRIP = 14;
    /** With less than this left, nobody gets it off in time to live. */
    private static final float NEARLY = 5;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Crawler.class, EntityDataSerializers.INT);
    /** Whoever it is holding on to. */
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(Crawler.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SLIP = SynchedEntityData.defineId(Crawler.class, EntityDataSerializers.FLOAT);

    private int stateTicks, leapIn, look, replan, holdFor, alone, orphaned = -1, shy;
    private float grip, facing;
    @Nullable private Entity body;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge;

    public Crawler(EntityType<? extends Crawler> type, Level level) {
        super(type, level);
        xpReward = 2;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 15).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 2.5)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1).add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    // ------------------------------------------------------------------ how many there are

    /** How many are about here. */
    static int about(Level level, Vec3 at) {
        return level.getEntitiesOfClass(Crawler.class, AABB.ofSize(at, 80, 24, 80), Crawler::isAlive).size();
    }

    /** Whether there may be another. */
    static boolean room(Level level, Vec3 at) {
        return level.getDifficulty() != Difficulty.PEACEFUL && about(level, at) < MOST;
    }

    /** A new one, on its way out of something. */
    static void hatch(ServerLevel level, Vec3 at, float yaw, Vec3 way) {
        Crawler c = new Crawler(ModEntities.CRAWLER.get(), level);
        c.moveTo(at.x, at.y, at.z, yaw, 0);
        c.setYBodyRot(yaw);
        c.setYHeadRot(yaw);
        if (!level.noCollision(c)) c.setPos(at.x, at.y + 0.3, at.z);
        c.setDeltaMovement(way);
        c.enter(State.HATCH);
        level.addFreshEntity(c);
        c.playSound(ModSounds.CRAWLER_HATCH.get(), 1.1f, 0.9f + c.random.nextFloat() * 0.25f);
    }

    /** She is dead. */
    void orphan() {
        orphaned = 60 + random.nextInt(260);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
        builder.define(HOST, -1);
        builder.define(SLIP, 0f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    /** 0 to 1: how much of its hold it has lost. */
    public float slip() {
        return entityData.get(SLIP);
    }

    @Nullable
    public Entity host() {
        int id = entityData.get(HOST);
        return id < 0 ? null : level().getEntity(id);
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
        if (state == State.LATCH) return;
        entityData.set(HOST, -1);
        noPhysics = false;
        setNoGravity(false);
    }

    private void set(State state) {
        if (state() != state) enter(state);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s); // to look at it with NoAI
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Mind());
    }

    private boolean prey(@Nullable Entity e) {
        return e instanceof Player p && p.isAlive() && !Infection.immune(p) && Infection.get(p) < Infection.KIN && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Nullable
    private Player nearest() {
        Player best = null;
        for (Player p : level().players())
            if (prey(p) && distanceToSqr(p) < SENSE * SENSE && (hasLineOfSight(p) || distanceToSqr(p) < 36 && !p.isCrouching()) && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
        return best;
    }

    // ------------------------------------------------------------------ what it does

    /** All of it, as one goal, so that nothing else moves it. */
    private final class Mind extends Goal {
        Mind() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            stateTicks++;
            if (leapIn > 0) leapIn--;
            if (shy > 0) shy--;
            switch (state()) {
                case HATCH -> {
                    getNavigation().stop();
                    if (stateTicks >= HATCH_TICKS) {
                        leapIn = 10 + random.nextInt(20);
                        enter(State.ROAM);
                    }
                }
                case LEAP -> leap();
                case LATCH -> latched();
                case BURROW -> burrow();
                default -> go();
            }
        }
    }

    private void turn(Vec3 to, float max) {
        setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    private void go() {
        if (--look <= 0) {
            look = 8;
            Player p = nearest();
            setTarget(p);
            if (body != null && !Host.open(body)) body = null;
            if (body == null && shy == 0) seek(p);
        }
        Player p = prey(getTarget()) ? (Player) getTarget() : null;
        if (body != null) {
            set(State.SEEK);
            Vec3 at = body instanceof Ending e ? e.out(0, 0, e.middle()) : body.position();
            if (position().subtract(at).horizontalDistance() < 0.8 && Math.abs(getY() - at.y) < 1.2) {
                getNavigation().stop();
                enter(State.BURROW);
                Host.use(body);
                return;
            }
            walk(at, 6.4, 8);
            if (stateTicks > 160) { // it cannot get there
                body = null;
                shy = 200;
            }
            return;
        }
        if (p == null) {
            set(State.ROAM);
            roam();
            return;
        }
        set(State.HUNT);
        alone = 0;
        getLookControl().setLookAt(p, 40, 30);
        double d = p.position().subtract(position()).horizontalDistance();
        boolean taken = !p.getPassengers().isEmpty() || p.isPassenger() || held(p);
        if (leapIn == 0 && !Prompts.frozen(p) && onGround() && d < 3.4 && Math.abs(p.getY() - getY()) < 1.8 && hasLineOfSight(p) && !taken) {
            enter(State.LEAP);
            playSound(ModSounds.CRAWLER_LEAP.get(), 1, 0.9f + random.nextFloat() * 0.25f);
            return;
        }
        double speed = leapIn > 0 || taken ? 5 : 6.4;
        if ((leapIn > 0 || taken) && d < 3) { // round them, until it is its turn
            Vec3 off = position().subtract(p.position()).multiply(1, 0, 1).normalize().yRot((getId() & 1) == 0 ? 0.9f : -0.9f);
            walk(p.position().add(off.scale(3)), speed, 5);
        } else walk(Pursuit.cutOff(this, p, speed), speed, 5);
        for (Crawler other : level().getEntitiesOfClass(Crawler.class, getBoundingBox().inflate(0.15), o -> o != this && o.getId() < getId())) {
            Vec3 off = position().subtract(other.position()).multiply(1, 0, 1);
            push(off.lengthSqr() < 1e-4 ? new Vec3(0.06, 0, 0).yRot(getId()) : off.normalize().scale(0.05));
        }
    }

    private void walk(Vec3 to, double speed, int every) {
        if (--replan > 0 && !getNavigation().isDone()) return;
        replan = every;
        getNavigation().moveTo(getNavigation().createPath(to.x, to.y, to.z, 0), Pursuit.pace(this, speed));
    }

    /** The nearest body that none of the others has gone for. Somebody alive who is nearer comes first. */
    private void seek(@Nullable Player p) {
        if (about(level(), position()) >= MOST) return;
        Entity best = null;
        double least = p == null ? 16 : Math.min(16, distanceTo(p));
        for (Entity e : Host.bodies(level(), position(), 16)) {
            double d = e.distanceTo(this);
            if (d < least && level().getEntitiesOfClass(Crawler.class, getBoundingBox().inflate(24), c -> c != this && c.body == e && c.isAlive()).isEmpty()) {
                least = d;
                best = e;
            }
        }
        body = best;
    }

    private boolean held(Player p) {
        return !level().getEntitiesOfClass(Crawler.class, p.getBoundingBox().inflate(3), c -> c != this && c.host() == p).isEmpty();
    }

    /** Never far from her. */
    private void roam() {
        if (++alone > 1800) {
            hurt(damageSources().starve(), 100);
            return;
        }
        if (!getNavigation().isDone() || random.nextInt(24) != 0) return;
        BroodMother m = level().getNearestEntity(BroodMother.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight(), null, getX(), getY(), getZ(), getBoundingBox().inflate(32));
        Vec3 to = m != null && m.distanceTo(this) > 6 ? m.position().add(random.nextGaussian() * 2.5, 0, random.nextGaussian() * 2.5) : DefaultRandomPos.getPos(this, 6, 3);
        if (m != null) alone = 0;
        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, Pursuit.pace(this, m != null && m.distanceTo(this) > 6 ? 4.5 : 2.4));
    }

    private void leap() {
        getNavigation().stop();
        Player p = prey(getTarget()) ? (Player) getTarget() : null;
        if (p != null && stateTicks < 6) turn(p.position().subtract(position()), 40);
        if (stateTicks == 5 && p != null) {
            Vec3 to = Pursuit.ahead(p, 5).subtract(position()).multiply(1, 0, 1);
            Vec3 way = to.normalize().scale(Math.min(0.62, 0.14 + to.length() * 0.145));
            setDeltaMovement(way.x, 0.34 + Math.max(0, p.getY() - getY()) * 0.12, way.z);
            hasImpulse = true;
        }
        if (stateTicks > 5 && p != null && p.getBoundingBox().inflate(0.15).intersects(getBoundingBox())) {
            float before = Infection.vigour(p);
            boolean hit = p.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
            if (hit) {
                playSound(ModSounds.CRAWLER_BITE.get(), 1, 0.9f + random.nextFloat() * 0.2f);
                if (p instanceof ServerPlayer player) {
                    Infection.bite(player, 0.01f, before);
                    PacketDistributor.sendToPlayer(player, new GorePayload(0.12f));
                }
                if (p.isAlive() && Prompts.free(p) && !p.isPassenger() && !held(p)) {
                    latch(p);
                    return;
                }
            }
            back(position().subtract(p.position()));
            return;
        }
        if (stateTicks < LEAP_TICKS || !onGround() && stateTicks < 40) return;
        leapIn = 24 + random.nextInt(30);
        enter(State.HUNT);
    }

    private void back(Vec3 dir) {
        Prompts.cancel(this);
        enter(State.HUNT);
        dir = dir.multiply(1, 0, 1).normalize();
        setDeltaMovement(dir.x * 0.34, 0.22, dir.z * 0.34);
        hasImpulse = true;
        leapIn = 34 + random.nextInt(34);
    }

    // ------------------------------------------------------------------ on somebody, and in them

    private void latch(Player p) {
        grip = GRIP;
        facing = p.getYRot();
        entityData.set(SLIP, 0f);
        holdFor = Prompts.unhurried(p, 56);
        enter(State.LATCH);
        entityData.set(HOST, p.getId());
        noPhysics = true;
        setNoGravity(true);
        Prompts.mashFrozen(p, this, Prompts.Action.JUMP, "crawler", () -> 1 - grip / GRIP, () -> grip -= 2);
    }

    /** Where on them it hangs: on the shoulder, beside the face. */
    public static Vec3 perch(Vec3 eye, float yaw) {
        return eye.add(new Vec3(-0.16, -0.42, 0.36).yRot(-yaw * Mth.DEG_TO_RAD));
    }

    private void latched() {
        getNavigation().stop();
        if (!(host() instanceof Player p) || !prey(p) || p.isPassenger()) {
            back(Vec3.directionFromRotation(0, getYRot()).scale(-1));
            return;
        }
        Vec3 at = perch(p.getEyePosition(), p.getYRot());
        setDeltaMovement(Vec3.ZERO);
        setPos(at.x, at.y, at.z);
        setYRot(p.getYRot() + 180);
        yBodyRot = yHeadRot = getYRot();
        float swung = Mth.degreesDifferenceAbs(facing, p.getYRot()); // throwing themselves about works as well as pulling at it
        facing = p.getYRot();
        if (swung > 9) grip -= Math.min(1, swung / 50);
        if (stateTicks % 2 == 0) entityData.set(SLIP, Mth.clamp(1 - grip / GRIP, 0, 1));
        if (grip <= 0) {
            playSound(ModSounds.CRAWLER_HURT.get(), 1, 1);
            back(p.getViewVector(1));
            hurt(damageSources().playerAttack(p), 6);
            return;
        }
        grip = Math.min(GRIP, grip + 0.05f);
        if (stateTicks % 11 == 0) {
            playSound(ModSounds.CRAWLER_BITE.get(), 0.7f, 1 + random.nextFloat() * 0.2f);
            Blood.hit(p, position().add(0, 0.1, 0), new Vec3(random.nextGaussian() * 0.2, -0.4, random.nextGaussian() * 0.2), 3, Blood.Style.CUT);
            if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(0.06f));
        }
        if (stateTicks < holdFor) return;
        Prompts.miss(this);
        if (p.getHealth() + p.getAbsorptionAmount() <= NEARLY && p instanceof ServerPlayer player) {
            enter(State.BURROW);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(BroodMother.HOLLOWED, this), Float.MAX_VALUE);
            if (p.isAlive()) {
                back(p.getViewVector(1));
                return;
            }
            if (Ending.begin(Ending.Kind.BROOD, this, player) != null) entityData.set(STATE, State.BURROW.ordinal());
            return;
        }
        p.invulnerableTime = 0;
        float before = Infection.vigour(p);
        if (p.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.8f) && p instanceof ServerPlayer player) {
            Infection.bite(player, 0.02f, before);
            PacketDistributor.sendToPlayer(player, new GorePayload(0.35f));
            Blood.hit(p, position().add(0, 0.1, 0), new Vec3(0, -0.2, 0), 12, Blood.Style.BURST);
        }
        back(p.getViewVector(1));
    }

    /** Head first. */
    private void burrow() {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (stateTicks == 1) playSound(ModSounds.CRAWLER_BURROW.get(), 1.3f, 0.9f + random.nextFloat() * 0.2f);
        if (body != null) {
            Vec3 at = body instanceof Ending e ? e.out(0, 0, e.middle()) : body.position();
            if (at.subtract(position()).horizontalDistanceSqr() > 0.05) turn(at.subtract(position()), 30);
            if (body.isRemoved()) {
                body = null;
                enter(State.ROAM);
                return;
            }
        }
        if (stateTicks % 7 == 3) Blood.burst((ServerLevel) level(), position().add(0, 0.2, 0), new Vec3(random.nextGaussian() * 0.3, 0.6, random.nextGaussian() * 0.3), 5, Blood.Kind.RED);
        if (stateTicks < BURROW_TICKS) return;
        if (body != null) Host.enter((ServerLevel) level(), body);
        discard();
    }

    /** 0 to 1: how much of it is already inside. */
    public float digging(float partial) {
        return state() == State.BURROW ? Mth.clamp((clientStateAge - 1 + partial) / BURROW_TICKS, 0, 1) : 0;
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || noPhysics && source.is(DamageTypes.IN_WALL)) return false;
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 2;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        if (state() == State.LATCH) grip -= amount * 3;
        if (state() == State.BURROW && body != null) { // it did not get in, so somebody else can
            body.getPersistentData().remove("halcyon:brood");
            body = null;
            shy = 60;
            enter(State.HUNT);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        Prompts.cancel(this);
        if (state() == State.BURROW && body != null) body.getPersistentData().remove("halcyon:brood");
        noPhysics = false;
        setNoGravity(false);
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) Prompts.cancel(this);
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 100 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            clientFlinchAge++;
            clientStateAge++;
        } else if (orphaned > 0 && --orphaned == 0) hurt(damageSources().starve(), 100);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ the rest

    @Override protected void doPush(Entity entity) {}
    @Override public boolean isPushable() { return state() != State.LATCH && super.isPushable(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.CRAWLER_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.CRAWLER_DEATH.get(); }
    @Override @Nullable protected SoundEvent getAmbientSound() { return state() == State.ROAM || state() == State.HUNT || state() == State.SEEK ? ModSounds.CRAWLER_CHITTER.get() : null; }
    @Override public int getAmbientSoundInterval() { return 90; }
    @Override protected boolean isSunBurnTick() { return false; }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.CRAWLER_STEP.get(), 0.35f, 0.9f + random.nextFloat() * 0.3f);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(0.6);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof Player && super.canAttack(target);
    }
}
