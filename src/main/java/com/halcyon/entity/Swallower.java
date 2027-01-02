package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Whatever eats people whole. How each of them hunts is its own; from the moment its mouth is round someone it is the same for all:
 * a fight in its mouth, one thing asked after another, each hauling them out a little or losing them a little to the throat. Whoever
 * wins it gets out. Whoever loses is swallowed, and nothing gets them out after that: it digests them alive, and the rest is Ending.Kind.DIGEST.
 */
public abstract class Swallower extends Prowler {
    public enum State {
        /** Keeping still, or out of sight. */
        LURK,
        ROAM,
        /** After someone. */
        HUNT,
        /** The warning. */
        WIND,
        LUNGE,
        /** The tongue has someone. Only the Glutton. */
        REEL,
        /** It missed. */
        RECOVER,
        /** Someone is in its mouth, on their way down, or down. */
        JAWS, GULP, DIGEST,
        SPIT,
        STUNNED;

        public boolean holding() {
            return this == JAWS || this == GULP || this == DIGEST || this == SPIT;
        }
    }

    public static final byte EVENT_FLINCH = 76;
    /** How long someone is on their way down, and when they come up again. The clips "gulp" and "spit" in glutton.py have the same times. */
    public static final int GULP = 60, RETCH = 22, SPIT = 40;
    public static final ResourceKey<DamageType> DIGESTED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("digested"));
    /** How far one answer hauls somebody out of its mouth, how far a wrong one costs them, and how fast it swallows by itself. */
    private static final float HAUL = 0.18f, SLIP = 0.23f, PULL = 0.002f;
    private static final int PUSHES = 6;
    private static final int STUN = 80, SATED = 900;
    private static final DustParticleOptions SLIME = new DustParticleOptions(new Vector3f(0.60f, 0.44f, 0.16f), 1.1f);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Swallower.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DEEP = SynchedEntityData.defineId(Swallower.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> PREY = SynchedEntityData.defineId(Swallower.class, EntityDataSerializers.INT);

    protected int stateTicks, cooldown, lost, sated;
    /** For so long it has ears only for what is crying somewhere. */
    private int lured;
    private int flinchCooldown, repath, round, rest, pushes, hauling;
    private boolean lettingGo, down, killed;
    @Nullable protected Vec3 trail;
    /** Somebody it has digested, for as long as it is still busy with them. */
    @Nullable private Ending ending;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge = 1000;
    private float shownDeep, shownDeepOld;

    protected Swallower(EntityType<? extends Swallower> type, Level level) {
        super(type, level);
        xpReward = 35;
    }

    // ------------------------------------------------------------------ what is different about each

    /** One tick of LURK, ROAM, HUNT, WIND, LUNGE, REEL or RECOVER. */
    protected abstract void hunt(State state, @Nullable Player target);

    /** The middle of its open mouth in what it is doing now: left, up, forward. */
    public abstract Vec3 mouth();

    /** Which way someone goes in there, in the same space. */
    public abstract Vec3 down();

    /** How far past the middle of its mouth the eyes of someone halfway in are, for there to be a mouth to look at. */
    protected abstract double eyes();

    /** From its middle to where what it brings up lands. */
    public abstract double reach();

    protected abstract SoundEvent voice();

    // ------------------------------------------------------------------ state

    public static boolean canSpawn(EntityType<? extends Swallower> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Swallower.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.LURK.ordinal());
        builder.define(PREY, -1);
        builder.define(DEEP, 0.5f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Sated", sated);
        tag.putBoolean("Down", holdsDown());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        sated = tag.getInt("Sated");
        down = tag.getBoolean("Down");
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

    protected void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    /** Whoever is on its tongue, for the drawing of it. */
    @Nullable
    public Entity caught() {
        return entityData.get(PREY) < 0 ? null : level().getEntity(entityData.get(PREY));
    }

    protected void hook(@Nullable Entity prey) {
        entityData.set(PREY, prey == null ? -1 : prey.getId());
    }

    /** Whoever is in its mouth or further down. */
    @Nullable
    public Player victim() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** Somebody alive is past its mouth, and stays there. */
    private boolean holdsDown() {
        return victim() != null && ending == null && (state() == State.GULP || state() == State.DIGEST);
    }

    /** How far down whoever is in its mouth has gone, from 0, out of it, to 1, swallowed. */
    public float deep(float partial) {
        return level().isClientSide ? Mth.lerp(partial, shownDeepOld, shownDeep) : entityData.get(DEEP);
    }

    private void slide(float by) {
        entityData.set(DEEP, Mth.clamp(entityData.get(DEEP) + by, 0, 1));
    }

    /** It is still busy with somebody who is dead already. */
    public boolean finishing() {
        return ending != null;
    }

    protected boolean prey(@Nullable LivingEntity e) {
        return lured <= 0 && e instanceof Player p && p.isAlive() && !Infection.spared(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Nullable
    protected Player nearest(double range, boolean sight) {
        Player best = null;
        for (Player p : level().players())
            if (prey(p) && distanceToSqr(p) < range * range && (!sight || hasLineOfSight(p)) && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
        return best;
    }

    /** Someone made a noise. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (!isAlive() || isNoAi() || sated > 0 || !(source instanceof Player p) || !prey(p) || state().holding()) return;
        trail = pos;
        lost = 0;
        if (getTarget() == null) setTarget(p);
    }

    /** Something small cries there. It forgets whoever it was after, unless it has them already. */
    public void lure(Vec3 at) {
        if (!isAlive() || isNoAi() || state().holding()) return;
        lured = 24;
        trail = at;
        lost = 0;
        setTarget(null);
    }

    protected double flat(Entity e) {
        return e.position().subtract(position()).horizontalDistance();
    }

    protected void face(Vec3 at, float max) {
        if (at.subtract(position()).horizontalDistanceSqr() < 0.02) return;
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    /** A point given as left, up, forward in its own space. */
    public Vec3 toWorld(Vec3 p) {
        return position().add(p.yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    protected void go(Vec3 to, double speed) {
        if (--repath <= 0 || getNavigation().isDone()) {
            repath = 6;
            getNavigation().moveTo(to.x, to.y, to.z, speed);
        } else getNavigation().setSpeedModifier(speed);
    }

    /** Somewhere to go and look, with nobody in mind. Those that lie in wait stay where they are. */
    public void drift(Vec3 to) {
        if (isAlive() && !isNoAi() && sated == 0 && getTarget() == null && (state() == State.LURK || state() == State.ROAM)) drift = to;
    }

    @Nullable private Vec3 drift;

    protected void wander(double speed) {
        if (drift != null) {
            Vec3 to = drift;
            drift = null;
            if (getNavigation().moveTo(to.x, to.y, to.z, speed)) return;
        }
        if (!getNavigation().isDone() || random.nextInt(60) != 0) return;
        Vec3 to = DefaultRandomPos.getPos(this, 16, 6);
        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, speed);
    }

    protected float pitch() {
        return 0.94f + random.nextFloat() * 0.12f;
    }

    // ------------------------------------------------------------------ the whole of its day, as one goal, so nothing else moves it

    private final class Hunt extends Goal {
        Hunt() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            stateTicks++;
            if (busy()) return;
            if (cooldown > 0) cooldown--;
            if (sated > 0) sated--;
            if (lured > 0) lured--;
            State s = state();
            if (victim() != null && !s.holding()) { // they left the game in there, and are back
                if (down) {
                    setTarget(victim());
                    enter(s = State.DIGEST);
                } else letGo();
            }
            down = false;
            Player target = getTarget() instanceof Player p ? p : null;
            if (target != null && (!prey(target) || distanceToSqr(target) > 72 * 72)) {
                setTarget(null);
                target = null;
            }
            if (target == null && s.ordinal() >= State.HUNT.ordinal() && s != State.RECOVER && s != State.STUNNED && s != State.SPIT) {
                letGo();
                hook(null);
                enter(s = State.LURK);
            }
            switch (s) {
                case JAWS -> jaws(target);
                case GULP -> gulp(target);
                case DIGEST -> digest(target);
                case SPIT -> enter(State.LURK);
                case STUNNED -> {
                    getNavigation().stop();
                    if (stateTicks > STUN) enter(target != null ? State.HUNT : State.LURK);
                }
                default -> hunt(s, target);
            }
        }
    }

    private boolean busy() {
        if (ending == null) return false;
        getNavigation().stop();
        if (ending.age() == Ending.VOMIT - RETCH) enter(State.SPIT);
        if (ending.age() == Ending.VOMIT) slime(18);
        if (ending.age() == Ending.VOMIT + 20) enter(State.LURK);
        if (!ending.over()) return true;
        ending = null;
        sated = SATED;
        trail = null;
        setTarget(null);
        enter(State.LURK);
        return true;
    }

    // ------------------------------------------------------------------ eating someone

    /** Its mouth closes on them. */
    protected void take(Player p) {
        Prompts.cancel(this);
        hook(null);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setTarget(p);
        face(p.position(), 180);
        entityData.set(DEEP, 0.5f);
        round = pushes = hauling = 0;
        rest = 12;
        enter(State.JAWS);
        p.stopSleeping();
        p.stopUsingItem();
        p.stopRiding();
        p.startRiding(this, true);
        playSound(ModSounds.GORE_GRAB.get(), 1.6f, 0.85f);
        Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 1.9f, 1.04f);
        bite(p, 3);
    }

    /** The next thing to do about it. Each time round there is less time. */
    private void ask(Player p) {
        float haste = Math.max(0.7f, 1 - 0.04f * round);
        switch (round++ % 4) {
            case 1 -> Prompts.timing(p, this, Prompts.Action.JUMP, Prompts.window(p, Math.round(32 * haste)), 0.52f, 0.78f, "brace", ok -> answer(p, ok));
            case 3 -> {
                pushes = 0;
                hauling = Prompts.unhurried(p, Math.round(42 * haste));
                Prompts.mash(p, this, Prompts.Action.JUMP, "haul", () -> pushes / (float) PUSHES, () -> pushes++);
            }
            default -> {
                boolean left = random.nextBoolean();
                Prompts.press(p, this, left ? Prompts.Action.LEFT : Prompts.Action.RIGHT, Prompts.window(p, Math.round(25 * haste)), true, "teeth", ok -> answer(p, ok));
            }
        }
    }

    private void answer(Player p, boolean ok) {
        if (state() != State.JAWS || p.getVehicle() != this) return;
        rest = 7;
        slide(ok ? -HAUL : SLIP);
        if (ok) {
            playSound(ModSounds.ENDING_SQUELCH.get(), 1.2f, pitch());
            level().broadcastEntityEvent(this, EVENT_FLINCH);
            return;
        }
        playSound(ModSounds.STOMACH_GULP.get(), 1.4f, 1.15f);
        Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 1.7f, pitch());
        bite(p, 1);
    }

    /** Teeth. They never finish anyone. */
    private void bite(Player p, float damage) {
        damage = Math.min(damage, p.getHealth() + p.getAbsorptionAmount() - 1);
        if (damage < 0.5f) return;
        p.invulnerableTime = 0;
        if (!p.hurt(damageSources().mobAttack(this), damage)) return;
        Blood.hit(p, toWorld(mouth()), new Vec3(0, -0.5, 0), 8, Blood.Style.BURST);
        gore(p, 0.2f);
    }

    private static void gore(Player p, float amount) {
        if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(amount));
    }

    private void jaws(Player p) {
        getNavigation().stop();
        if (p.getVehicle() != this) {
            Prompts.cancel(this);
            enter(State.HUNT);
            return;
        }
        if (hauling > 0) {
            if (pushes >= PUSHES) {
                hauling = 0;
                Prompts.cancel(this);
                answer(p, true);
            } else if (--hauling == 0) {
                Prompts.miss(this);
                answer(p, false);
            }
        } else if (rest > 0 && --rest == 0) ask(p);
        float deep = entityData.get(DEEP);
        if (deep <= 0) { // out again before it could close
            release(p, 0.55);
            enter(State.STUNNED);
        } else if (deep >= 1) {
            Prompts.miss(this);
            enter(State.GULP);
            playSound(ModSounds.STOMACH_GULP.get(), 2.0f, pitch());
        } else slide(PULL);
    }

    private void gulp(Player p) {
        getNavigation().stop();
        if (gone(p)) return;
        if (stateTicks == 4) Ending.voice(this, ModSounds.STOMACH_SCREAM.get(), 1.7f, 1.05f);
        if (stateTicks == 32) playSound(ModSounds.STOMACH_GULP.get(), 1.7f, 0.86f);
        if (stateTicks < GULP) return;
        enter(State.DIGEST);
        playSound(ModSounds.STOMACH_GURGLE.get(), 1.8f, pitch());
    }

    /** Alive, and in the wet, for as long as they last. */
    private void digest(Player p) {
        getNavigation().stop();
        if (gone(p)) return;
        if (stateTicks % 46 == 30) playSound(ModSounds.STOMACH_GURGLE.get(), 1.7f, pitch());
        if (stateTicks % 64 == 10) Ending.voice(this, ModSounds.STOMACH_SCREAM.get(), 1.9f, 0.96f + 0.1f * random.nextFloat());
        if (stateTicks % 17 != 0) return;
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(DIGESTED, this), Math.max(1.6f, p.getMaxHealth() * 0.08f) + Math.max(0, stateTicks - 240) * 0.05f); // and nothing they have eaten or drunk outlasts it
        gore(p, 0.06f);
        if (p.isAlive()) return;
        letGo();
        Vec3 lands = front(reach());
        p.moveTo(lands.x, lands.y, lands.z);
        if ((ending = Ending.begin(Ending.Kind.DIGEST, this, p)) == null) enter(State.LURK);
        setTarget(null);
    }

    /** They are not in there any more, whatever took them out. */
    private boolean gone(Player p) {
        if (p.getVehicle() == this) return false;
        Prompts.cancel(this);
        enter(State.STUNNED);
        return true;
    }

    private void slime(int n) {
        if (!(level() instanceof ServerLevel server)) return;
        Vec3 at = toWorld(mouth()), way = Vec3.directionFromRotation(20, yBodyRot);
        for (int i = 0; i < n; i++) server.sendParticles(SLIME, at.x + way.x * i * 0.05, at.y + way.y * i * 0.05, at.z + way.z * i * 0.05, 3, 0.16, 0.12, 0.16, 0);
        Blood.burst(server, at, way.scale(0.7), 14, Blood.Kind.RED);
    }

    /** Somewhere clear in front of it. */
    private Vec3 front(double far) {
        Vec3 eye = position().add(0, 0.6, 0), to = eye.add(Vec3.directionFromRotation(0, yBodyRot).scale(far + 0.4));
        Vec3 hit = level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
        double clear = Math.max(0, hit.distanceTo(eye) - 0.4);
        return position().add(Vec3.directionFromRotation(0, yBodyRot).scale(clear)).add(0, 0.1, 0);
    }

    /** Lets them out in front of its mouth, alive. */
    private void release(Player p, double push) {
        letGo();
        Vec3 at = front(Math.max(1.1, reach() - 0.8));
        p.teleportTo(at.x, at.y, at.z);
        Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
        p.setDeltaMovement(ahead.x * push, 0.24, ahead.z * push);
        p.hurtMarked = true;
        cooldown = 70;
        playSound(getHurtSound(damageSources().generic()), 1.4f, 0.9f);
        level().broadcastEntityEvent(this, EVENT_FLINCH);
    }

    private void letGo() {
        Prompts.cancel(this);
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
    }

    /** Nobody gets out of this by crouching. */
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Swallower b && !b.level().isClientSide && !b.lettingGo && !b.isRemoved() && b.isAlive()
                && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    /** In there, nothing gets at them but the stomach. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().getVehicle() instanceof Swallower b)) return;
        if (event.getSource().is(DamageTypes.IN_WALL) || b.state() != State.JAWS && !event.getSource().is(DIGESTED) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        int age = level().isClientSide ? clientStateAge : stateTicks;
        Vec3 mouth = toWorld(mouth().add(down().scale(eyes() + 0.24 * ((state() == State.JAWS ? deep(1) : 1) - 0.5)))).add(0, -1.60, 0), belly = position().add(0, 0.15, 0);
        double in = switch (state()) {
            case GULP -> Mth.clamp((age - 8) / 40.0, 0, 1);
            case DIGEST -> 1;
            default -> 0;
        };
        Vec3 at = mouth.lerp(belly, in);
        move.accept(rider, at.x, at.y, at.z);
        if (rider instanceof LivingEntity e) e.yBodyRot = yBodyRot + 180;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return com.halcyon.hunt.Away.down(this, passenger);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        return null;
    }

    // ------------------------------------------------------------------ being hurt

    public Vec3 headAt() {
        return toWorld(mouth());
    }

    /** The thick of it. */
    public Vec3 bodyAt() {
        return position().add(0, 0.4, 0);
    }

    protected static double miss(Vec3 a, Vec3 from, Vec3 dir) {
        Vec3 p = a.subtract(from);
        return p.subtract(dir.scale(p.dot(dir))).length();
    }

    /** How near a bullet has to pass to the middle of its mouth to be in its head. */
    protected abstract double headSize();

    /** Called for every bullet before its damage is dealt. Gives how much of that damage counts; above 1 for the head. */
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < headSize();
        Blood.aim(this, head ? headAt() : bodyAt(), from, dir, 1);
        return head ? 2 : 0.8f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL)) return false;
        killed = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        boolean hit = super.hurt(source, amount);
        killed = false;
        if (!hit || level().isClientSide || !isAlive() || isNoAi()) return hit;
        State s = state();
        if (s == State.JAWS) slide(-amount * 0.02f); // a friend can still help
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 24;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof Player by && prey(by) && by != victim()) {
            trail = by.position();
            sated = 0;
            lost = 0;
            if (getTarget() == null) setTarget(by);
            if (s == State.LURK || s == State.ROAM) enter(State.HUNT);
        }
        return hit;
    }

    /** It does not go down before it is done with whoever is in there, so shooting it is no way out for them either. */
    @Override
    public void setHealth(float health) {
        super.setHealth(health < 1 && !killed && !level().isClientSide && holdsDown() ? 1 : health);
    }

    @Override
    public void die(DamageSource source) {
        Player p = victim();
        super.die(source);
        hook(null);
        if (p != null && !level().isClientSide) release(p, 0.5);
        else letGo();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) letGo();
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 200 && !level().isClientSide && !isRemoved()) {
            ((ServerLevel) level()).sendParticles(ModParticles.HAZE.get(), getX(), getY() + 0.3, getZ(), 18, 1.0, 0.3, 1.0, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        if (!level().isClientSide) return;
        clientFlinchAge++;
        clientStateAge++;
        shownDeepOld = shownDeep;
        shownDeep = state() == State.JAWS ? clientStateAge < 2 ? shownDeepOld = entityData.get(DEEP) : shownDeep + (entityData.get(DEEP) - shownDeep) * 0.4f : shownDeep;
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
    protected SoundEvent getAmbientSound() {
        State s = state();
        return s == State.LURK || s == State.ROAM || s == State.HUNT ? sated > 0 ? ModSounds.STOMACH_GURGLE.get() : voice() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 170;
    }
}
