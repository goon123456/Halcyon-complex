package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.compat.GasMask;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pulse;
import com.halcyon.hunt.Pursuit;
import com.halcyon.hunt.Scent;
import com.halcyon.infection.Infection;
import com.halcyon.network.PinPayload;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Pink, soft-spoken, and almost invisible when it wants to be. Its skin takes the colour of whatever is behind it,
 * and it walks behind people and breathes on them, and most of them never know. It only opens for those who turn round.
 * It never wounds anyone. Its shadow, the petals it drops and its voice give it away, and the voice gets quieter as it gets nearer.
 */
public class Rosemaw extends Prowler {
    /** Up to BREATHE it is hidden, unless it is hurt. */
    public enum State { ROAM, SEARCH, LEAVE, FOLLOW, BREATHE, BLOOM, OPEN, REACH, HOLD, WILT }

    /** Where a bullet lands. */
    public enum Zone { HEAD, BODY }

    public static final byte EVENT_FLINCH = 76;
    private static final float GRIP = 26;
    /** The clip closes its arms at this tick, and the server has to agree. */
    public static final int GRAB = 20;
    private static final int BREATHS = 170, HOLD_TICKS = 110, WILT_TICKS = 34;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Rosemaw.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> COLOUR = SynchedEntityData.defineId(Rosemaw.class, EntityDataSerializers.FLOAT);

    private int stateTicks, lostSight, stared, hidden, colourHold;
    private int bloomCooldown, reachCooldown, breatheCooldown, flinchCooldown, voice = 60, petal = 20;
    private int due, window;
    private boolean heldBreath, shoved;
    private float grip;
    @Nullable private Vec3 heard, away;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000;

    public Rosemaw(EntityType<? extends Rosemaw> type, Level level) {
        super(type, level);
        xpReward = 20;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 245).add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.SAFE_FALL_DISTANCE, 12);
    }

    public static boolean canSpawn(EntityType<Rosemaw> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Rosemaw.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
        builder.define(COLOUR, 0f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Colour", colour());
    }

    /** "Pose" is for pictures: with NoAI it stays in that state. */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(COLOUR, Mth.clamp(tag.getFloat("Colour"), 0, 1));
        for (State s : State.values()) if (tag.getString("Pose").equals(s.name())) enter(s);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Hunt());
    }

    public State state() {
        return State.values()[Mth.clamp(entityData.get(STATE), 0, State.values().length - 1)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
        stared = 0;
        away = null;
    }

    /** How much of its own colour pain has brought back, 0 to 1. It cannot hide that. */
    public float colour() {
        return entityData.get(COLOUR);
    }

    public boolean isOpen() {
        State s = state();
        return s == State.BLOOM || s == State.OPEN || s == State.REACH || s == State.HOLD;
    }

    // ------------------------------------------------------------------ hunting

    /** Something made a sound. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (source == this || loudness < 0.12f) return;
        switch (state()) {
            case ROAM, SEARCH -> {
                heard = pos;
                enter(State.SEARCH);
            }
            case FOLLOW -> {
                if (source == getTarget()) lostSight = 0;
            }
            default -> {}
        }
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.spared(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** How straight someone is looking at it: 1 is right at it. Below zero if they cannot see that far or that way. */
    private double gaze(LivingEntity e) {
        Vec3 to = position().add(0, 1.3, 0).subtract(e.getEyePosition());
        double d = to.length();
        if (d < 0.6) return 1;
        return d < 32 && e.hasLineOfSight(this) ? to.scale(1 / d).dot(e.getViewVector(1f)) : -1;
    }

    /** Empty space between it and its target. */
    private double gap(LivingEntity target) {
        return Math.max(0, target.position().subtract(position()).horizontalDistance() - target.getBbWidth() / 2 - 0.3);
    }

    private boolean level(LivingEntity target) {
        return Math.abs(target.getY() - getY()) < 1.4;
    }

    private void faceTarget(LivingEntity target, float max) {
        float yaw = (float) (Mth.atan2(target.getZ() - getZ(), target.getX() - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    /** The whole hunt, as one goal, so nothing else moves it. */
    private final class Hunt extends Goal {
        private int repath;

        Hunt() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        private void go(Vec3 to, double speed) {
            if (--repath <= 0 || getNavigation().isDone()) {
                repath = 6;
                getNavigation().moveTo(to.x, to.y, to.z, speed);
            } else getNavigation().setSpeedModifier(speed);
        }

        @Override
        public void tick() {
            stateTicks++;
            if (bloomCooldown > 0) bloomCooldown--;
            if (reachCooldown > 0) reachCooldown--;
            if (breatheCooldown > 0) breatheCooldown--;
            LivingEntity target = getTarget();
            if (target != null && (!prey(target) || distanceToSqr(target) > 60 * 60)) {
                letGo(target);
                setTarget(null);
                target = null;
            }
            State s = state();
            if (target == null && s.ordinal() >= State.FOLLOW.ordinal() && s != State.WILT) {
                getNavigation().stop();
                enter(State.ROAM);
                return;
            }
            if (getNavigation().isInProgress() && --petal <= 0) { // it cannot help this
                petal = 18 + random.nextInt(24);
                shed(1, 0.9, 0);
            }
            switch (s) {
                case ROAM -> {
                    if (notice() || !getNavigation().isDone()) return;
                    if (random.nextInt(60) == 0) {
                        Vec3 to = DefaultRandomPos.getPos(Rosemaw.this, 14, 6);
                        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.55);
                    }
                }
                case SEARCH -> {
                    if (notice()) return;
                    if (heard != null && position().distanceToSqr(heard) > 6) go(heard, 0.8);
                    else if (stateTicks > 50 && random.nextInt(50) == 0) heard = DefaultRandomPos.getPos(Rosemaw.this, 9, 4);
                    if (stateTicks > 500) enter(State.ROAM);
                }
                case LEAVE -> leave(target);
                case FOLLOW -> follow(target);
                case BREATHE -> breathe(target);
                case BLOOM -> bloom(target);
                case OPEN -> open(target);
                case REACH -> reach(target);
                case HOLD -> hold(target);
                case WILT -> {
                    getNavigation().stop();
                    if (stateTicks > WILT_TICKS) enter(State.LEAVE);
                }
            }
        }

        private boolean notice() {
            if (stateTicks % 8 != 0) return false;
            Player best = null;
            double near = Double.MAX_VALUE;
            for (Player p : level().players()) {
                double range = p.isCrouching() ? 12 : 26, d = distanceToSqr(p);
                if (!prey(p) || d > range * range || d >= near || !hasLineOfSight(p)) continue;
                near = d;
                best = p;
            }
            if (best == null) return false;
            setTarget(best);
            lostSight = 0;
            enter(State.FOLLOW);
            return true;
        }

        /** Behind them, always. When they look round there is nobody there. */
        private void follow(LivingEntity target) {
            getLookControl().setLookAt(target, 20, 30);
            boolean sees = hasLineOfSight(target);
            lostSight = sees ? 0 : lostSight + 1;
            if (lostSight > 240) {
                heard = target.position();
                setTarget(null);
                enter(State.SEARCH);
                return;
            }
            double d = gap(target), gaze = gaze(target);
            whisper(target, d);
            boolean ready = bloomCooldown == 0 && sees && level(target);
            if (colour() > 0.4f) { // there is nothing to hide behind
                if (ready && d < 5) enter(State.BLOOM);
                else enter(State.LEAVE);
                return;
            }
            if (gaze > 0.55) {
                getNavigation().stop();
                if (stateTicks > 10) faceTarget(target, 4);
                if (ready && d < 2.6) { // they have turned round, and it is right there
                    enter(State.BLOOM);
                    return;
                }
                stared = gaze > 0.985 && d < 10 ? stared + 1 : Math.max(0, stared - 1);
                if (stared < 50) return;
                if (ready && d < 5) enter(State.BLOOM); // found
                else enter(State.LEAVE);
                return;
            }
            Vec3 back = Vec3.directionFromRotation(0, target.getYRot()).scale(-1.05);
            Vec3 spot = target.position().add(back);
            boolean close = d < 1.3 && level(target) && position().subtract(target.position()).multiply(1, 0, 1).normalize().dot(back.normalize()) > 0.3;
            if (breatheCooldown > 0 && d < 5) { // enough for now, but it stays near
                getNavigation().stop();
                return;
            }
            if (close && sees) {
                getNavigation().stop();
                enter(State.BREATHE);
                return;
            }
            if (d < 3.6 && sees && level(target)) { // a path ends a step too soon, so the last of the way is by hand
                getNavigation().stop();
                faceTarget(target, 12);
                creep(target, spot);
            } else go(Pursuit.ahead(target, 8).add(back.scale(d > 3 ? 1.6 : 1)), Pursuit.pace(Rosemaw.this, target, d > 11 ? 6.4 : d > 4 ? 5.6 : 5));
        }

        private void creep(LivingEntity target, Vec3 spot) {
            Vec3 to = spot.subtract(position()).multiply(1, 0, 1);
            Vec3 along = Pulse.velocity(target).multiply(1, 0, 1); // in step with them, and no faster than a walk
            if (to.length() < 0.25 && along.length() < 0.02) return;
            Vec3 step = along.scale(Math.min(1, 0.22 / Math.max(0.01, along.length()))).add(to.scale(Math.min(0.13 / Math.max(0.01, to.length()), 0.3)));
            setDeltaMovement(step.x, getDeltaMovement().y, step.z);
        }

        /** Close enough to feel. It keeps step with them. */
        private void breathe(LivingEntity target) {
            getNavigation().stop();
            faceTarget(target, 12);
            if (gaze(target) > 0.45) {
                if (bloomCooldown == 0) enter(State.BLOOM);
                else enter(State.LEAVE);
                return;
            }
            if (gap(target) > 2.2 || !level(target)) {
                enter(State.FOLLOW);
                return;
            }
            creep(target, target.position().add(Vec3.directionFromRotation(0, target.getYRot()).scale(-1.0)));
            if (stateTicks % 46 == 8) playSound(ModSounds.ROSEMAW_BREATH.get(), 0.32f, 0.95f + random.nextFloat() * 0.1f);
            if (stateTicks > 20 && stateTicks % 10 == 0 && target instanceof ServerPlayer player && !GasMask.filters(player)) {
                Infection.add(player, 0.005f);
                Scent.breathe(player, Rosemaw.this, 1, 60);
            }
            if (stateTicks > BREATHS) {
                breatheCooldown = 500;
                if (bloomCooldown == 0 && random.nextInt(3) == 0) enter(State.BLOOM);
                else enter(State.LEAVE);
            }
        }

        /** All its colour comes back at once, and its head opens. */
        private void bloom(LivingEntity target) {
            getNavigation().stop();
            faceTarget(target, 12);
            if (stateTicks == 1) {
                playSound(ModSounds.ROSEMAW_BLOOM.get(), 1.2f, 0.96f + random.nextFloat() * 0.08f);
                shed(5, 1.6, 0.03);
                heldBreath = false;
                due = Integer.MAX_VALUE;
            }
            if (stateTicks == 6) {
                window = Prompts.window(target, 24);
                due = stateTicks + Math.max(24, window) + 1;
            }
            if (stateTicks == due - window - 1) {
                Prompts.press(target, Rosemaw.this, Prompts.Action.SNEAK, window, false, "scent", ok -> heldBreath = ok);
            }
            if (stateTicks < due) return;
            Prompts.miss(Rosemaw.this);
            playSound(ModSounds.ROSEMAW_PUFF.get(), 1f, 0.95f + random.nextFloat() * 0.1f);
            Vec3 dir = Vec3.directionFromRotation(0, getYRot());
            for (int i = 1; i <= 3; i++) dust(ModParticles.HAZE.get(), getX() + dir.x * i, getY() + 1.55, getZ() + dir.z * i, 4, 0.25 * i, 0.25, 0.01);
            dust(ModParticles.MOTE.get(), getX() + dir.x * 1.6, getY() + 1.55, getZ() + dir.z * 1.6, 40, 0.8, 0.5, 0.03);
            if (!heldBreath && distanceToSqr(target) < 5 * 5 && hasLineOfSight(target) && target instanceof ServerPlayer player && !GasMask.filters(player, 5)) {
                Infection.add(player, 0.05f);
                Scent.breathe(player, Rosemaw.this, 2, 200);
            }
            bloomCooldown = 400;
            reachCooldown = 14; // time to step back
            enter(State.OPEN);
        }

        /** Out in the open now, with its arms out. Only a run gets away from it. */
        private void open(LivingEntity target) {
            double d = gap(target);
            if (stateTicks > 180 || d > 14) {
                enter(State.LEAVE);
                return;
            }
            getLookControl().setLookAt(target, 30, 30);
            if (d < 1.5 && reachCooldown == 0 && level(target) && hasLineOfSight(target) && !target.isPassenger()) {
                enter(State.REACH);
                return;
            }
            if (d < 1) {
                getNavigation().stop();
                faceTarget(target, 14);
            } else go(Pursuit.cutOff(Rosemaw.this, target, Pursuit.HEAVY), Pursuit.pace(Rosemaw.this, target, Pursuit.HEAVY));
        }

        private void reach(LivingEntity target) {
            getNavigation().stop();
            if (stateTicks <= GRAB) Pursuit.press(Rosemaw.this, target, 0.5);
            if (stateTicks < GRAB - 3) faceTarget(target, 14);
            if (stateTicks == 1) {
                shoved = false;
                playSound(ModSounds.ROSEMAW_REACH.get(), 1f, 0.95f + random.nextFloat() * 0.1f);
            }
            if (stateTicks == Math.max(1, GRAB - 1 - Prompts.window(target, 19))) {
                // the hand comes round just before its arms close
                Prompts.timing(target, Rosemaw.this, Prompts.Action.ATTACK, GRAB - stateTicks, 0.45f, 0.86f, "shove", ok -> {
                    if (ok && state() == State.REACH) shoved = true;
                });
            }
            if (shoved) {
                wilt(target);
                return;
            }
            if (stateTicks == GRAB - 5) {
                Vec3 to = Pursuit.ahead(target, 5).subtract(position()).multiply(1, 0, 1);
                setDeltaMovement(to.normalize().scale(Mth.clamp((to.length() - 0.8) * 0.45, 0, 0.6)).add(0, getDeltaMovement().y, 0));
                hasImpulse = true;
            }
            int late = target instanceof ServerPlayer p ? Math.min(6, p.connection.latency() / 50) : 0; // a push that is still on its way counts
            if (stateTicks < GRAB + late) return;
            Prompts.miss(Rosemaw.this);
            if (gap(target) < 1.0 && level(target)) take(target);
            else {
                reachCooldown = 30;
                enter(State.OPEN);
            }
        }

        /** The petals close round their head. It is warm, and someone is speaking to them. */
        private void hold(LivingEntity target) {
            getNavigation().stop();
            if (grip <= 0) {
                letGo(target);
                wilt(target);
                return;
            }
            if (distanceToSqr(target) > 9 || target.isPassenger() || stateTicks > HOLD_TICKS) {
                letGo(target);
                bloomCooldown = 700;
                breatheCooldown = 700;
                enter(State.LEAVE);
                return;
            }
            Vec3 at = target.position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(0.80));
            setDeltaMovement(Mth.clamp(at.x - getX(), -0.5, 0.5), getDeltaMovement().y, Mth.clamp(at.z - getZ(), -0.5, 0.5));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            if (stateTicks % 10 == 0 && target instanceof ServerPlayer player && !GasMask.filters(player)) {
                Infection.add(player, 0.018f);
                Scent.breathe(player, Rosemaw.this, stateTicks > 40 ? 3 : 2, 120);
            }
        }

        /** Somewhere they are not looking. */
        private void leave(@Nullable LivingEntity target) {
            if (stateTicks == 1) hidden = 0;
            if (target == null) {
                enter(State.ROAM);
                return;
            }
            if (away == null || stateTicks % 40 == 0 || position().distanceToSqr(away) < 4) away = spot(target);
            if (away != null) go(away, 1.45);
            hidden = colour() < 0.1f ? hidden + 1 : 0;
            if (stateTicks > 100 && hidden > 40 || stateTicks > 500) {
                lostSight = 0;
                enter(State.FOLLOW);
            }
        }

        @Nullable
        private Vec3 spot(LivingEntity target) {
            Vec3 from = position().subtract(target.position()).multiply(1, 0, 1);
            from = from.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : from.normalize();
            for (int i = 0; i < 10; i++) {
                Vec3 at = target.position().add(from.yRot((random.nextFloat() - 0.5f) * (1.2f + i * 0.25f)).scale(11 + random.nextInt(6) - i * 0.5));
                BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable().move(0, 3, 0);
                for (int k = 0; k < 7; k++, pos.move(Direction.DOWN))
                    if (level().getBlockState(pos.below()).isFaceSturdy(level(), pos.below(), Direction.UP) && level().noCollision(Rosemaw.this, getDimensions(getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos))))
                        return Vec3.atBottomCenterOf(pos);
            }
            return DefaultRandomPos.getPosAway(Rosemaw.this, 14, 6, target.position());
        }
    }

    /** The nearer it is, the softer it speaks. Silence is the worst of it. */
    private void whisper(LivingEntity target, double d) {
        if (--voice > 0 || d > 20) return;
        voice = 110 + random.nextInt(140);
        if (d < 1.8) return;
        playSound(ModSounds.ROSEMAW_WHISPER.get(), Mth.clamp((float) d / 11f, 0.12f, 1.1f), 0.94f + random.nextFloat() * 0.12f);
    }

    private void take(LivingEntity target) {
        grip = GRIP;
        enter(State.HOLD);
        if (target instanceof ServerPlayer player) {
            player.stopSleeping();
            player.stopUsingItem();
            PacketDistributor.sendToPlayer(player, new PinPayload(getId()));
            Prompts.mash(player, this, Prompts.Action.JUMP, "petals", () -> 1 - grip / GRIP, () -> grip -= 2);
        }
    }

    private void letGo(LivingEntity target) {
        Prompts.cancel(this);
        if (state() == State.HOLD && target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new PinPayload(-1));
    }

    /** Pushed off, or hurt while it was open. It folds up, and its colour stays for a while. */
    private void wilt(@Nullable LivingEntity by) {
        Prompts.cancel(this);
        getNavigation().stop();
        blush(1, 140);
        reachCooldown = 40;
        bloomCooldown = Math.max(bloomCooldown, 260);
        enter(State.WILT);
        playSound(ModSounds.ROSEMAW_WILT.get(), 1.1f, 0.95f + random.nextFloat() * 0.1f);
        shed(7, 1.6, 0.05);
        if (by == null) return;
        Vec3 off = position().subtract(by.position()).multiply(1, 0, 1).normalize();
        setDeltaMovement(off.x * 0.45, 0.14, off.z * 0.45);
        hasImpulse = true;
    }

    private void blush(float amount, int hold) {
        entityData.set(COLOUR, Math.min(1, colour() + amount));
        colourHold = Math.max(colourHold, hold);
    }

    private void shed(int count, double up, double speed) {
        dust(ModParticles.PETAL.get(), getX(), getY() + up, getZ(), count, 0.18, 0.2, speed);
    }

    private void dust(ParticleOptions what, double x, double y, double z, int count, double wide, double tall, double speed) {
        if (level() instanceof ServerLevel server) server.sendParticles(what, x, y, z, count, wide, tall, wide, speed);
    }

    // ------------------------------------------------------------------ being hurt

    /** A point given as up and forward in its own space. */
    private Vec3 toWorld(double up, double forward) {
        return position().add(new Vec3(0, up, forward).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    private Vec3 bud() {
        return switch (state()) {
            case BLOOM, OPEN, REACH, HOLD -> toWorld(1.68, 0.36);
            case BREATHE -> toWorld(1.68, 0.42);
            default -> toWorld(1.82, 0.10);
        };
    }

    public Vec3 center(Zone zone) {
        return zone == Zone.HEAD ? bud() : toWorld(1.30, 0);
    }

    /** Called for every bullet before its damage is dealt. */
    public Zone shot(Vec3 from, Vec3 dir, @Nullable Entity by) {
        Vec3 to = bud().subtract(from);
        double miss = to.subtract(dir.scale(to.dot(dir))).length();
        Zone zone = state() == State.HOLD && by != null && by == getTarget() || miss < (isOpen() ? 0.30 : 0.17) ? Zone.HEAD : Zone.BODY;
        Vec3 at = center(zone);
        dust(ModParticles.PETAL.get(), at.x, at.y, at.z, zone == Zone.HEAD ? 5 : 2, 0.12, 0.12, 0.06);
        Blood.aim(this, at, from, dir, zone == Zone.HEAD ? 1 : 0.7f);
        return zone;
    }

    /** Shot while its head is open: that is the inside of it. */
    public void shotOpen() {
        State s = state();
        if (s == State.HOLD && getTarget() != null) letGo(getTarget());
        if (isAlive() && !isNoAi() && isOpen()) wilt(getTarget());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 1.5f;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        blush(amount / 12f, 120);
        if (isNoAi()) return true;
        grip -= amount * 1.5f;
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 16;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof LivingEntity by && prey(by) && getTarget() == null) {
            setTarget(by);
            lostSight = 0;
        }
        State s = state();
        if (s == State.BREATHE && amount >= 2) wilt(getTarget());
        else if ((s == State.ROAM || s == State.SEARCH || s == State.FOLLOW) && getTarget() != null) enter(State.LEAVE);
        return true;
    }

    @Override
    public void die(DamageSource source) {
        if (getTarget() != null) letGo(getTarget());
        super.die(source);
        if (!level().isClientSide) shed(16, 1.3, 0.05);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && getTarget() != null) letGo(getTarget());
        super.remove(reason);
    }

    /** It lies there for a while with all its colour, then even that goes. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (level().isClientSide || isRemoved()) return;
        if (deathTime > 70 && deathTime % 8 == 0) shed(2, 0.2, 0.01);
        if (deathTime >= 130) remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        if (level().isClientSide) {
            clientFlinchAge++;
            return;
        }
        if (colourHold > 0) colourHold--;
        else if (colour() > 0 && !isNoAi()) entityData.set(COLOUR, Math.max(0, colour() - 0.012f));
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.6, 0.6, 1.6);
    }

    /** It walks on its toes. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ROSEMAW_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.ROSEMAW_DEATH.get();
    }
}
