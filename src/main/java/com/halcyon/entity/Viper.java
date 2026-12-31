package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pulse;
import com.halcyon.hunt.Pursuit;
import com.halcyon.hunt.Venom;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.network.PinPayload;
import com.halcyon.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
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
import org.joml.Vector3f;

/**
 * Endless patience. It lies coiled in the dark until someone comes within reach. Looked at, it stands up and waits for them
 * to look away. Its strike covers eight blocks, and then it goes back into the dark, follows, and lets the venom work.
 * Only when someone can hardly walk does it come to finish them, and it does that slowly.
 */
public class Viper extends Prowler {
    /** What it is doing, and how it holds itself meanwhile: the neck's height and distance ahead of where the body leaves the ground, the neck's tilt, the hood and the mouth. */
    public enum State {
        COIL(0.38f, 0.42f, 5, 0, 0), ROAM(0.30f, 0.62f, 8, 0, 0), STALK(0.62f, 0.55f, 25, 0.12f, 0), WAIT(0.95f, 0.26f, 45, 0.30f, 0),
        REAR(1.62f, 0.10f, 62, 1, 0.12f), DRAW(1.42f, -0.30f, 70, 1, 0.75f), STRIKE(1.22f, 1.25f, 2, 0.55f, 1), HOLD(1.36f, 0.66f, 8, 0.7f, 0.42f),
        SQUEEZE(1.66f, 0.05f, 40, 0.9f, 0.3f), STUNNED(0.13f, 0.85f, -4, 0.35f, 0.55f);

        public final float up, ahead, tilt, hood, gape;

        State(float up, float ahead, float tilt, float hood, float gape) {
            this.up = up;
            this.ahead = ahead;
            this.tilt = tilt;
            this.hood = hood;
            this.gape = gape;
        }
    }

    /** Where a bullet lands. */
    public enum Zone { HEAD, HOOD, BODY }

    public static final byte EVENT_FLINCH = 75;
    /** How far in front of its middle someone is while it is wrapped around them. Also used by ViperAnimator. */
    public static final double WRAPPED = 0.75;
    public static final ResourceKey<DamageType> SWALLOWED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("swallowed"));
    private static final double REACH = 8.5, SPEED = 1.35, BITE = 1.6;
    private static final int HOLD_TICKS = 52, STUN_TICKS = 60, BREATHS = 3;
    private static final float GRIP = 16;
    private static final DustParticleOptions SPIT = new DustParticleOptions(new Vector3f(0.66f, 0.76f, 0.16f), 0.7f);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Viper.class, EntityDataSerializers.INT);

    private final ViperPart[] parts;
    /** Where it has been, newest first, for the length it drags behind. */
    private final Deque<Vec3> track = new ArrayDeque<>();
    private int still = 100;

    private int stateTicks, alert, unseen, unwatched, patience, bold, strikeCooldown, flinchCooldown;
    private int drawFor, flight, askAt, breaths, asked;
    private boolean asking, parried;
    private float grip;
    private Vec3 aim = Vec3.ZERO;
    @Nullable private Vec3 going;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000;

    public Viper(EntityType<? extends Viper> type, Level level) {
        super(type, level);
        parts = new ViperPart[] {new ViperPart(this, ViperPart.What.FRONT, 0.75f, 1.25f), new ViperPart(this, ViperPart.What.COILS, 1.5f, 0.4f),
                new ViperPart(this, ViperPart.What.LENGTH, 0.5f, 0.35f), new ViperPart(this, ViperPart.What.LENGTH, 0.5f, 0.35f),
                new ViperPart(this, ViperPart.What.LENGTH, 0.5f, 0.35f), new ViperPart(this, ViperPart.What.LENGTH, 0.45f, 0.3f)};
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        xpReward = 20;
    }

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
    public ViperPart[] getParts() {
        return parts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 245).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    public static boolean canSpawn(EntityType<Viper> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Viper.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        enter(State.COIL);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.COIL.ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        enter(State.COIL);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s); // to look at it with NoAI
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Hunt());
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        setNoGravity(state == State.STRIKE);
        stateTicks = 0;
        going = null;
    }

    /** The front of it is off the ground. */
    public boolean isRaised() {
        return state().up > 0.9f;
    }

    /** It has kept still long enough for the rest of it to have gathered under it. */
    public boolean isSettled() {
        return still > 20;
    }

    // ------------------------------------------------------------------ finding people

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.immune(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** Somewhere to go and lie in wait, with nobody in mind. */
    public void drift(Vec3 to) {
        if (!isAlive() || getTarget() != null || state() != State.COIL && state() != State.ROAM) return;
        enter(State.ROAM);
        going = to;
    }

    /** Something made the ground shake. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (!isAlive() || !(source instanceof LivingEntity e) || !prey(e)) return;
        State s = state();
        if (s == State.COIL && loudness < 0.12f) return;
        if (getTarget() == null) setTarget(e);
        if (getTarget() == e) {
            unseen = 0;
            alert = Math.max(alert, 60 + (int) (200 * loudness));
        }
    }

    /** The nearest person whose warmth it can feel, who is looking at it, or who moves where it can see them. */
    @Nullable
    private Player sense() {
        Player best = null;
        for (Player p : level().players()) {
            if (!prey(p) || best != null && distanceToSqr(p) > distanceToSqr(best)) continue;
            double d = distanceTo(p);
            if (d < (Pulse.moving(p) && !p.isCrouching() ? 16 : watchedBy(p) ? 10 : 7) && hasLineOfSight(p)) best = p;
        }
        return best;
    }

    private boolean watchedBy(LivingEntity target) {
        Vec3 to = position().add(0, state().up, 0).subtract(target.getEyePosition());
        return to.lengthSqr() < 22 * 22 && to.normalize().dot(target.getViewVector(1f)) > 0.80 && target.hasLineOfSight(this);
    }

    /** Someone who will not get far. */
    private static boolean spent(LivingEntity target) {
        return Venom.doses(target) >= Venom.FULL || Venom.doses(target) > 0 && target.getHealth() < target.getMaxHealth() * 0.4f;
    }

    private double flat(LivingEntity e) {
        return e.position().subtract(position()).horizontalDistance();
    }

    // ------------------------------------------------------------------ hunting

    /** Somebody it has killed, for as long as it is still busy with them. */
    @Nullable private Ending ending;

    private boolean busy() {
        if (ending == null) return false;
        getNavigation().stop();
        if (ending.age() == Ending.UNWIND) enter(State.REAR);
        if (!ending.over()) return true;
        ending = null;
        alert = 0;
        enter(State.COIL);
        return true;
    }

    /** The whole hunt, as one goal, so nothing else moves it. */
    private final class Hunt extends Goal {
        private int repath;

        Hunt() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        private void go(Vec3 to, double speed) {
            if (--repath <= 0 || getNavigation().isDone()) {
                repath = 8;
                getNavigation().moveTo(to.x, to.y, to.z, speed);
            } else getNavigation().setSpeedModifier(speed);
        }

        @Override
        public void tick() {
            stateTicks++;
            if (busy()) return;
            if (strikeCooldown > 0) strikeCooldown--;
            if (alert > 0) alert--;
            if (bold > 0) bold--;
            LivingEntity target = getTarget();
            if (target != null && !prey(target)) {
                boolean had = state() == State.HOLD || state() == State.SQUEEZE;
                letGo(target);
                setTarget(null);
                target = null;
                if (had || state() != State.STRIKE) enter(State.COIL); // it has all it wanted
                alert = 0;
            }
            if (target == null && tickCount % 5 == 0 && (target = sense()) != null) {
                setTarget(target);
                unseen = 0;
            }
            if (target != null) {
                if (hasLineOfSight(target) && distanceToSqr(target) < 24 * 24) unseen = 0;
                else if (++unseen > 260 || distanceToSqr(target) > 60 * 60) {
                    letGo(target);
                    setTarget(null);
                    target = null;
                }
            }
            switch (state()) {
                case COIL -> coil(target);
                case ROAM -> roam(target);
                case STALK -> stalk(target);
                case REAR -> rear(target);
                case DRAW -> draw(target);
                case STRIKE -> strike();
                case HOLD -> hold(target);
                case WAIT -> bide(target);
                case SQUEEZE -> squeeze(target);
                case STUNNED -> {
                    getNavigation().stop();
                    if (stateTicks > STUN_TICKS) {
                        strikeCooldown = 25;
                        enter(target == null ? State.COIL : spent(target) ? State.WAIT : State.REAR); // whoever slipped out gets a head start
                    }
                }
            }
        }

        /** Nothing moves but its tongue. Someone it has only felt is let come; someone within reach is not let go. */
        private void coil(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null) {
                if (stateTicks > 1200 && random.nextInt(400) == 0) enter(State.ROAM);
                return;
            }
            double d = distanceTo(target);
            boolean sees = hasLineOfSight(target);
            if (sees && d < 14) face(target.position(), 4);
            if (sees && d < 9 && watchedBy(target) && stateTicks > 10) startle();
            else if (sees && d < 5.5 && strikeCooldown == 0) wind(target);
            else if (spent(target) || (alert > 0 || Pulse.moving((Player) target)) && d > 5.5 && stateTicks > 15 || stateTicks > 500) enter(State.STALK);
        }

        private void roam(@Nullable LivingEntity target) {
            if (target != null) {
                enter(State.STALK);
                return;
            }
            if (going == null) going = DefaultRandomPos.getPos(Viper.this, 16, 6);
            if (going != null) go(going, 0.55);
            if (going == null || position().distanceToSqr(going) < 4 || stateTicks > 400) enter(State.COIL);
        }

        private void stalk(@Nullable LivingEntity target) {
            if (target == null) {
                enter(State.COIL);
                return;
            }
            double d = distanceTo(target);
            boolean sees = hasLineOfSight(target), weak = spent(target);
            getLookControl().setLookAt(target, 40, 30);
            if (weak && flat(target) < 1.9 && Math.abs(target.getY() - getY()) < 1.2 && sees && !target.isPassenger()) {
                wrap(target);
                return;
            }
            if (!weak && sees && bold == 0 && d < 12 && watchedBy(target)) {
                startle();
                return;
            }
            if (!weak && sees && d < 6.5 && strikeCooldown == 0) {
                wind(target);
                return;
            }
            go(Pursuit.cutOff(Viper.this, target, 6), Pursuit.pace(Viper.this, target, weak ? Pursuit.HEAVY : d > 12 ? 7 : 5.6));
            if (stateTicks % 26 == 3) playSound(ModSounds.VIPER_SLIDE.get(), 0.6f, 0.95f + random.nextFloat() * 0.1f);
        }

        private void startle() {
            getNavigation().stop();
            enter(State.REAR);
            unwatched = 0;
            patience = 80 + random.nextInt(60);
            playSound(ModSounds.VIPER_HOOD.get(), 1.4f, 0.95f + random.nextFloat() * 0.1f);
        }

        /** Up, with its hood open, face to face. Looking at it holds it there for a while. Backing away brings it on. */
        private void rear(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null) {
                if (stateTicks > 40) enter(State.COIL);
                return;
            }
            face(target.position(), 9);
            if (stateTicks % 70 == 8) playSound(ModSounds.VIPER_HISS.get(), 1.5f, 0.95f + random.nextFloat() * 0.1f);
            double d = distanceTo(target);
            boolean sees = hasLineOfSight(target);
            unwatched = watchedBy(target) ? 0 : unwatched + 1;
            if (!sees || d > REACH + 0.5) {
                if (stateTicks < 30) return;
                bold = 160; // being looked at does not stop it twice
                enter(State.STALK);
                return;
            }
            if (spent(target)) {
                if (stateTicks > 20) enter(State.STALK);
                return;
            }
            if (stateTicks < 16 || strikeCooldown > 0 || Prompts.frozen(target)) return;
            if (d < REACH && (unwatched > 7 || target.isSprinting() || d < 3.2 || --patience < 0)) wind(target);
        }

        /** Draws back first. That is the whole warning. */
        private void wind(LivingEntity target) {
            getNavigation().stop();
            flight = Math.max(2, Mth.ceil((flat(target) - BITE + 0.2) / SPEED));
            int time = Math.max(Prompts.window(target, 26), flight + 8);
            drawFor = time - flight;
            parried = false;
            enter(State.DRAW);
            playSound(ModSounds.VIPER_DRAW.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
            if (Prompts.free(target)) Prompts.timing(target, Viper.this, Prompts.Action.ATTACK, time, 0.62f, 0.93f, "knock", ok -> parried = ok);
        }

        private void draw(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null) {
                enter(State.COIL);
                return;
            }
            face(target.position(), 14);
            Pursuit.press(Viper.this, target, 3);
            if (stateTicks < drawFor) return;
            flight = Math.max(2, Mth.ceil((flat(target) - BITE + 0.2) / SPEED));
            aim = Pursuit.ahead(target, flight).subtract(position());
            double far = aim.horizontalDistance();
            if (far > REACH + 1.5) aim = aim.scale((REACH + 1.5) / far);
            enter(State.STRIKE);
            playSound(ModSounds.VIPER_STRIKE.get(), 1.8f, 0.95f + random.nextFloat() * 0.1f);
        }

        /** Straight at where they were. It cannot turn in the air. */
        private void strike() {
            getNavigation().stop();
            Vec3 dir = aim.multiply(1, 0, 1).normalize();
            for (Player p : level().players()) {
                Vec3 to = p.position().subtract(position());
                if (!prey(p) || to.horizontalDistance() > BITE + 0.35 || Math.abs(to.y) > 1.7 || to.horizontalDistance() > 0.7 && to.multiply(1, 0, 1).normalize().dot(dir) < 0.6 || !hasLineOfSight(p)) continue;
                if (parried && p == getTarget()) {
                    knocked(p);
                    return;
                }
                Prompts.miss(Viper.this);
                bite(p);
                return;
            }
            double left = aim.horizontalDistance() - BITE + 0.5 - (stateTicks - 1) * SPEED;
            if (left <= 0 || horizontalCollision && stateTicks > 2 || stateTicks > 12) {
                Prompts.cancel(Viper.this);
                setDeltaMovement(Vec3.ZERO);
                strikeCooldown = 45;
                unwatched = 0;
                patience = 160;
                enter(State.REAR);
                return;
            }
            double step = Math.min(SPEED, left);
            setDeltaMovement(dir.x * step, Mth.clamp(aim.y / Math.max(1, flight), -0.5, 0.7) * (stateTicks <= flight ? 1 : 0), dir.z * step);
            hasImpulse = true;
        }

        private void knocked(Player p) {
            Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90).scale(random.nextBoolean() ? 0.35 : -0.35);
            setDeltaMovement(side.x, 0.1, side.z);
            hurtMarked = true;
            enter(State.STUNNED);
            playSound(ModSounds.PROMPT_KICK.get(), 1.4f, 0.9f);
            playSound(ModSounds.VIPER_HURT.get(), 1.3f, 1f);
            hurt(damageSources().playerAttack(p), 4);
        }

        private void bite(Player p) {
            setDeltaMovement(Vec3.ZERO);
            strikeCooldown = 80;
            unwatched = 0;
            patience = 160;
            if (!wound(p, damageSources().mobAttack(Viper.this), sparing(p, (float) getAttributeValue(Attributes.ATTACK_DAMAGE)), 0.35f)) { // a shield, for one
                enter(State.REAR);
                return;
            }
            playSound(ModSounds.VIPER_BITE.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
            if (!p.isAlive()) return;
            setTarget(p);
            Venom.inject(p, Viper.this);
            if (p.isPassenger()) {
                enter(State.WAIT);
                return;
            }
            grip = GRIP;
            enter(State.HOLD);
            pin(p);
            Prompts.mash(p, Viper.this, Prompts.Action.JUMP, "fangs", () -> 1 - grip / GRIP, () -> grip -= 2);
        }

        /** It hangs on. The longer it does, the more goes in. */
        private void hold(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null || grip <= 0 || stateTicks > HOLD_TICKS || flat(target) > 4) {
                if (target != null) letGo(target);
                Vec3 back = Vec3.directionFromRotation(0, getYRot()).scale(-0.45);
                setDeltaMovement(back.x, 0.12, back.z);
                if (target != null && grip <= 0) playSound(ModSounds.VIPER_HURT.get(), 1.0f, 1.1f);
                enter(target == null ? State.COIL : State.WAIT);
                return;
            }
            stay(target, 1.05);
            if (stateTicks == 24 || stateTicks == 48) Venom.inject(target, Viper.this);
            if (stateTicks % 12 == 0) {
                wound(target, damageSources().mobAttack(Viper.this), sparing(target, 1), 0.08f);
                if (level() instanceof ServerLevel server) server.sendParticles(SPIT, target.getX(), target.getY() + 1.35, target.getZ(), 5, 0.12, 0.08, 0.12, 0);
            }
        }

        /** Off into the dark, but never far. It has time, and they have not. */
        private void bide(@Nullable LivingEntity target) {
            if (target == null) {
                enter(State.COIL);
                return;
            }
            double d = distanceTo(target);
            boolean weak = spent(target);
            if (stateTicks > (weak ? 60 : 160) || stateTicks > 60 && Venom.doses(target) == 0) {
                enter(State.STALK);
                return;
            }
            if (stateTicks > 30 && d < 3.5 && hasLineOfSight(target)) {
                startle();
                return;
            }
            if (d < 8 && (going == null || getNavigation().isDone())) going = DefaultRandomPos.getPosAway(Viper.this, 12, 6, target.position());
            else if (d > 13) going = target.position();
            else if (d > 9) going = null;
            if (going != null) go(going, d < 8 ? 1.5 : 1.0);
            else {
                getNavigation().stop();
                face(target.position(), 6);
            }
            if (stateTicks % 90 == 40) playSound(ModSounds.VIPER_BREATH.get(), 0.9f, 0.95f + random.nextFloat() * 0.1f);
        }

        // ---- the end of it

        private void wrap(LivingEntity target) {
            getNavigation().stop();
            enter(State.SQUEEZE);
            breaths = 0;
            grip = 28;
            askAt = 26;
            asking = false;
            pin(target);
            playSound(ModSounds.VIPER_WRAP.get(), 1.6f, 1f);
        }

        /** It tightens every time they breathe out. Three good breaths in, and there is room enough to slip. */
        private void squeeze(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null || flat(target) > 4 || target.isPassenger()) {
                if (target != null) letGo(target);
                enter(State.COIL);
                return;
            }
            stay(target, WRAPPED);
            if (grip <= 0 || breaths >= BREATHS) {
                letGo(target);
                Vec3 back = Vec3.directionFromRotation(0, getYRot());
                target.push(back.x * 0.7, 0.25, back.z * 0.7);
                target.hurtMarked = true;
                playSound(ModSounds.VIPER_HURT.get(), 1.4f, 0.9f);
                enter(State.STUNNED);
                return;
            }
            if (asking && stateTicks - asked > 120) { // nobody answered at all
                asking = false;
                tighten(target);
            }
            if (asking || stateTicks < askAt) return;
            if (!Prompts.free(target)) {
                if (stateTicks > askAt + 30) tighten(target);
                return;
            }
            asking = true;
            asked = stateTicks;
            playSound(ModSounds.VIPER_WRAP.get(), 0.8f, 1.15f + 0.1f * breaths);
            Prompts.timing(target, Viper.this, Prompts.Action.JUMP, Prompts.window(target, 28), 0.58f, 0.86f, "breathe", ok -> {
                if (state() != State.SQUEEZE) return;
                asking = false;
                askAt = stateTicks + 9;
                if (ok) breaths++;
                else tighten(target);
            });
        }

        private void tighten(LivingEntity target) {
            askAt = stateTicks + 14;
            playSound(ModSounds.VIPER_CRUSH.get(), 1.5f, 0.95f + random.nextFloat() * 0.1f);
            wound(target, InnerHarm.of(SWALLOWED, Viper.this), 5, 0.25f);
            if (target.isAlive()) return;
            letGo(target);
            if ((ending = Ending.begin(Ending.Kind.CRUSH, Viper.this, target)) != null) setTarget(null);
        }
    }

    /** Keeps itself this far from someone it has hold of, and them where they are. */
    private void stay(LivingEntity target, double far) {
        face(target.position(), 30);
        Vec3 at = target.position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(far));
        setDeltaMovement(Mth.clamp(at.x - getX(), -0.5, 0.5), getDeltaMovement().y, Mth.clamp(at.z - getZ(), -0.5, 0.5));
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
    }

    private void face(Vec3 at, float max) {
        if (at.subtract(position()).horizontalDistanceSqr() < 0.05) return;
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    private void pin(LivingEntity target) {
        if (!(target instanceof ServerPlayer player)) return;
        player.stopSleeping();
        player.stopUsingItem();
        PacketDistributor.sendToPlayer(player, new PinPayload(getId()));
    }

    private void letGo(LivingEntity target) {
        Prompts.cancel(this);
        if ((state() == State.HOLD || state() == State.SQUEEZE) && target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new PinPayload(-1));
    }

    /** Its teeth leave enough of them for the rest of it. */
    private static float sparing(LivingEntity target, float damage) {
        return target.isPassenger() ? damage : Math.max(0.01f, Math.min(damage, target.getHealth() + target.getAbsorptionAmount() - 1));
    }

    private boolean wound(LivingEntity target, DamageSource source, float damage, float gore) {
        target.invulnerableTime = 0;
        if (!target.hurt(source, damage)) return false;
        if (target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(gore));
        return true;
    }

    // ------------------------------------------------------------------ being hurt

    /** A point given as left, up, forward in its own space. */
    private Vec3 toWorld(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    /** Where its neck is on the way there. */
    private float neckUp = State.COIL.up, neckAhead = State.COIL.ahead;

    /** How high it can hold its neck here. */
    public float neckHeight() {
        float up = state().up;
        if (up < 0.6f) return up;
        BlockPos at = blockPosition();
        for (int i = 1; i <= 2; i++) {
            var shape = level().getBlockState(at.above(i)).getCollisionShape(level(), at.above(i));
            if (!shape.isEmpty()) return Math.min(up, Math.max(0.3f, (float) (at.getY() + i + shape.min(net.minecraft.core.Direction.Axis.Y) - getY()) - 0.3f));
        }
        return up;
    }

    public Vec3 center(Zone zone) {
        float up = neckUp;
        return switch (zone) {
            case HEAD -> toWorld(0, up + 0.05, neckAhead + 0.16);
            case HOOD -> toWorld(0, up * 0.78, neckAhead * 0.75);
            case BODY -> toWorld(0, 0.15, 0);
        };
    }

    private static double miss(Vec3 p, Vec3 from, Vec3 dir) {
        Vec3 to = p.subtract(from);
        return to.subtract(dir.scale(to.dot(dir))).length();
    }

    /** Called for every bullet before its damage is dealt. */
    public Zone shot(Vec3 from, Vec3 dir) {
        Zone zone = miss(center(Zone.HEAD), from, dir) < 0.19 ? Zone.HEAD : isRaised() && miss(center(Zone.HOOD), from, dir) < 0.5 ? Zone.HOOD : Zone.BODY;
        Blood.aim(this, center(zone), from, dir, 1);
        if (zone == Zone.HEAD && (state() == State.DRAW || state() == State.STRIKE) && !isNoAi()) { // that is the moment for it
            Prompts.cancel(this);
            setDeltaMovement(Vec3.ZERO);
            enter(State.STUNNED);
        }
        return zone;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive() || isNoAi()) return hit;
        grip -= amount;
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 20;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof LivingEntity by && prey(by)) {
            if (getTarget() == null) setTarget(by);
            alert = 200;
            unseen = 0;
            State s = state();
            if (s == State.COIL || s == State.ROAM || s == State.WAIT && distanceTo(by) < REACH) {
                unwatched = 0;
                patience = 40;
                enter(distanceTo(by) < 12 ? State.REAR : State.STALK);
            } else if (s == State.REAR) patience -= 60;
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (getTarget() != null) letGo(getTarget());
        super.die(source);
        setNoGravity(false);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && getTarget() != null) letGo(getTarget());
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 200 && !level().isClientSide && !isRemoved()) {
            ((ServerLevel) level()).sendParticles(com.halcyon.registry.ModParticles.HAZE.get(), getX(), getY() + 0.3, getZ(), 14, 1.0, 0.15, 1.0, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        State now = state(); // the neck takes its time, as ViperAnimator draws it, so that bullets meet the head where it is seen
        float ease = 1 - (float) Math.exp(-(now == State.STRIKE ? 1.1 : now == State.HOLD || now == State.STUNNED ? 0.6 : now == State.DRAW ? 0.22 : 0.16));
        neckUp += (neckHeight() - neckUp) * ease;
        neckAhead += (now.ahead - neckAhead) * ease;
        if (track.isEmpty()) for (int i = 1; i <= 24; i++) track.addLast(position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(i * 0.2)));
        Vec3 last = track.peekFirst();
        if (position().distanceToSqr(last) > 0.04) {
            track.addFirst(position());
            while (track.size() > 60) track.removeLast();
        }
        still = Math.hypot(getX() - xo, getZ() - zo) > 0.02 ? 0 : still + 1;
        put(parts[0], toWorld(0, neckHeight() * 0.35, state().ahead * 0.7));
        put(parts[1], position());
        double along = 0, next = 0.8;
        int part = 2;
        Vec3 from = position();
        for (Vec3 to : track) {
            along += from.distanceTo(to);
            from = to;
            if (along >= next && part < parts.length) {
                put(parts[part++], to);
                next += 0.8;
            }
        }
        while (part < parts.length) put(parts[part++], from);
        if (level().isClientSide) clientFlinchAge++;
    }

    private static void put(ViperPart part, Vec3 at) {
        Vec3 old = part.position();
        part.setPos(at.x, at.y, at.z);
        part.xo = part.xOld = old.x;
        part.yo = part.yOld = old.y;
        part.zo = part.zOld = old.z;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(6.5, 2.2, 6.5);
    }

    @Override
    public int getMaxHeadYRot() {
        return 70;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.VIPER_SLIDE.get(), state() == State.WAIT ? 0.5f : 0.28f, 0.95f + random.nextFloat() * 0.15f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        State s = state();
        return s == State.COIL && random.nextInt(3) == 0 || s == State.ROAM ? ModSounds.VIPER_BREATH.get() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 180;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.VIPER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.VIPER_DEATH.get();
    }
}
