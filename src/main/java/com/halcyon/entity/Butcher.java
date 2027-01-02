package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.compat.Corpses;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What the Nocturnal and the Reef share: they wear someone down, take hold of them, and take them apart.
 * Nobody is grabbed out of nowhere, and whoever is held has a few seconds to fight loose. After that nothing helps.
 */
public abstract class Butcher extends Prowler {
    /** From STALK on it is after someone. */
    public enum State { ROAM, REST, SEARCH, DAZED, DRESS, WATCH, STALK, SLIP, CHASE, CHARGE, STRIKE, SNATCH, HOLD, KILL, SLAM, REVEAL, SWEEP, INHALE, DRAG, OPERATE, STASH }

    public static final byte EVENT_FLINCH = 74;
    /** Someone with less than this much of their health left can be taken. */
    public static final float SPENT = 0.6f;
    protected static final int SNATCH_CLOSES = 9, SNATCH_TICKS = 18;
    private static final float GRIP = 24;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Butcher.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> VICTIM = SynchedEntityData.defineId(Butcher.class, EntityDataSerializers.OPTIONAL_UUID);

    protected int stateTicks, strikeCooldown, snatchCooldown, lostSight, sated;
    /** For so long it has ears only for what is crying somewhere. */
    private int lured;
    private int flinchCooldown, holdFor;
    private float grip, pain;
    private boolean lettingGo;
    /** Kept in the world a while after they die, so that they see the end of it. */
    @Nullable private ServerPlayer dying;
    private int dyingFor;
    /** What the Corpse mod left of them, until the halves lie there. */
    @Nullable private UUID corpse;
    /** And what they had on. */
    private net.minecraft.nbt.CompoundTag worn = new net.minecraft.nbt.CompoundTag();
    /** Where it last saw, heard or smelt someone. */
    @Nullable protected Vec3 trail;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge;

    protected Butcher(EntityType<? extends Butcher> type, Level level) {
        super(type, level);
        xpReward = 25;
    }

    // ------------------------------------------------------------------ what is different about each

    /** Null for one that does not take people apart, which then has its own finish(). */
    @Nullable
    public abstract Tearing tearing();

    /** How long the strike takes, and when it lands. */
    protected abstract int strikeTicks();

    protected abstract int strikeLands();

    protected abstract double strikeReach();

    protected abstract void roam();

    protected abstract void hunt(Player target, double gap, boolean seen);

    /** The states only one of them has. */
    protected abstract void special(State state, @Nullable Player target);

    /** In something it cannot take them out of. */
    protected boolean busy(Player p) {
        return p.isPassenger();
    }

    /** Just before it lifts someone. */
    protected void taking(Player p) {}

    /** How many ticks into the end of it a friend can still shoot them loose. */
    protected int savedUntil() {
        return tearing() == null ? 0 : tearing().tear;
    }

    protected abstract ResourceKey<DamageType> death();

    /** Whether it still passes for something harmless, so that nothing should warn of it. */
    public boolean hidden() {
        return false;
    }

    /** Whether someone has been worn down far enough to be taken. */
    protected boolean spent(Player p) {
        return p.getHealth() <= p.getMaxHealth() * SPENT;
    }

    /** They did not get loose in time. */
    protected void keep() {
        pain = 0;
        enter(State.KILL);
    }

    /** What it does when whoever it was busy with is not there any more. */
    protected State bereft() {
        return State.ROAM;
    }

    /** Hurt while it is busy with someone. */
    protected void hurtWhile(State state, float amount) {}

    /** The states in which someone is in its hands. */
    protected static boolean holding(State s) {
        return s == State.HOLD || s == State.KILL || s == State.DRAG || s == State.OPERATE;
    }

    protected abstract SoundEvent strikeSound();

    protected abstract SoundEvent growl();

    protected abstract SoundEvent step();

    // ------------------------------------------------------------------ state

    public static boolean canSpawn(EntityType<? extends Butcher> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Butcher.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
        builder.define(VICTIM, Optional.empty());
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        sated = tag.getInt("Sated");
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

    /** Whoever it is taking apart. */
    @Nullable
    public UUID victim() {
        return entityData.get(VICTIM).orElse(null);
    }

    protected void victim(@Nullable UUID who) {
        entityData.set(VICTIM, Optional.ofNullable(who));
    }

    protected void enter(State state) {
        if (!holding(state) && state != State.STASH) entityData.set(VICTIM, Optional.empty());
        if (state() == state) clientStateAge = 0;
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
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

    /** Whether someone is looking straight at it. */
    protected boolean watchedBy(Player p) {
        Vec3 to = getEyePosition().subtract(p.getEyePosition());
        return to.lengthSqr() < 64 * 64 && p.getViewVector(1).dot(to.normalize()) > 0.90 && p.hasLineOfSight(this);
    }

    /** Someone made a noise. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (!isAlive() || isNoAi() || sated > 0 || source instanceof Player p && !prey(p)) return;
        State s = state();
        if (s != State.ROAM && s != State.SEARCH) return;
        trail = pos;
        if (s == State.ROAM) enter(State.SEARCH);
    }

    /** Something small cries there. It forgets whoever it was after, unless it has them already. */
    public void lure(Vec3 at) {
        State s = state();
        if (!isAlive() || isNoAi() || holding(s) || s == State.KILL || s == State.REST || s == State.OPERATE || s == State.STASH || s == State.DAZED) return;
        lured = 24;
        trail = at;
        if (s != State.SEARCH) {
            Prompts.cancel(this);
            setTarget(null);
            enter(State.SEARCH);
        }
    }

    /** Empty space between it and someone. */
    protected double gap(LivingEntity e) {
        return Math.max(0, e.position().subtract(position()).horizontalDistance() - e.getBbWidth() / 2 - getBbWidth() / 2);
    }

    protected void face(Vec3 at, float max) {
        if (at.subtract(position()).horizontalDistanceSqr() < 0.02) return;
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    /** A point given as left, up, forward in its own space. */
    protected Vec3 toWorld(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    // ------------------------------------------------------------------ hunting

    private int repath;

    protected void go(Vec3 to, double speed) {
        if (--repath <= 0 || getNavigation().isDone()) {
            repath = 6;
            getNavigation().moveTo(to.x, to.y, to.z, speed);
        } else getNavigation().setSpeedModifier(speed);
    }

    protected void wander(double speed) {
        if (!getNavigation().isDone() || random.nextInt(60) != 0) return;
        Vec3 to = DefaultRandomPos.getPos(this, 14, 6);
        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, speed);
    }

    /** The whole hunt, as one goal, so nothing else moves it. */
    private final class Hunt extends Goal {
        Hunt() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            stateTicks++;
            if (strikeCooldown > 0) strikeCooldown--;
            if (snatchCooldown > 0) snatchCooldown--;
            if (sated > 0) sated--;
            if (lured > 0) lured--;
            State s = state();
            Player target = getTarget() instanceof Player p ? p : null;
            if (s != State.KILL && target != null && (!prey(target) || distanceToSqr(target) > 80 * 80)) {
                setTarget(null);
                target = null;
            }
            if (target == null && s.ordinal() >= State.STALK.ordinal() && s != State.KILL && s != State.STASH) {
                if (holding(s)) letGo();
                Prompts.cancel(Butcher.this);
                enter(s = bereft());
            }
            switch (s) {
                case ROAM -> roam();
                case SEARCH -> search();
                case DAZED -> {
                    getNavigation().stop();
                    if (stateTicks > 34) enter(target != null ? State.CHASE : State.ROAM);
                }
                case CHASE -> chase(target);
                case STRIKE -> strike(target);
                case SNATCH -> snatch(target);
                case HOLD -> hold(target);
                case KILL -> finish();
                default -> special(s, target);
            }
        }
    }

    private void search() {
        Player seen = stateTicks % 5 == 0 ? nearest(18, true) : null;
        if (seen != null) {
            setTarget(seen);
            enter(State.CHASE);
        } else if (trail == null || stateTicks > 260) enter(State.ROAM);
        else if (position().distanceToSqr(trail) > 5) go(trail, 0.95);
        else trail = random.nextInt(3) == 0 ? null : DefaultRandomPos.getPos(this, 9, 4);
    }

    private void chase(Player target) {
        boolean seen = hasLineOfSight(target);
        lostSight = seen ? 0 : lostSight + 1;
        if (seen) trail = target.position();
        if (lostSight > 280) {
            setTarget(null);
            enter(State.SEARCH);
            return;
        }
        getLookControl().setLookAt(target, 40, 30);
        double gap = gap(target);
        boolean level = Math.abs(target.getY() - getY()) < 1.6;
        if (seen && level && gap < strikeReach()) {
            if (snatchCooldown == 0 && spent(target) && !busy(target)) {
                enter(State.SNATCH);
                return;
            }
            if (strikeCooldown == 0) {
                enter(State.STRIKE);
                return;
            }
            face(target.position(), 25);
            if (gap < 0.35) {
                getNavigation().stop();
                return;
            }
        }
        hunt(target, gap, seen);
    }

    private boolean inFront(Player p, double reach) {
        if (!prey(p) || gap(p) > reach || Math.abs(p.getY() - getY()) > 1.7 || !hasLineOfSight(p)) return false;
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
        return to.lengthSqr() < 0.5 || to.normalize().dot(Vec3.directionFromRotation(0, getYRot())) > 0.35;
    }

    private void strike(Player target) {
        getNavigation().stop();
        if (stateTicks <= strikeLands()) Pursuit.press(this, target, 0.4);
        if (stateTicks < strikeLands() - 1) face(target.position(), 16);
        if (stateTicks == Math.max(1, strikeLands() - 4)) playSound(strikeSound(), 1.4f, 0.92f + random.nextFloat() * 0.16f);
        if (stateTicks == strikeLands()) for (Player p : level().players()) if (inFront(p, strikeReach() + 0.5)) wound(p);
        if (stateTicks < strikeTicks()) return;
        strikeCooldown = 10;
        enter(State.CHASE);
    }

    /** A blow never finishes anyone. It leaves them for its hands. */
    protected void wound(Player p) {
        float damage = Math.min((float) getAttributeValue(Attributes.ATTACK_DAMAGE), p.getHealth() + p.getAbsorptionAmount() - 1);
        if (damage < 0.5f) return;
        p.invulnerableTime = 0;
        if (!p.hurt(damageSources().mobAttack(this), damage)) return;
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
        p.knockback(0.45, -ahead.x, -ahead.z);
        p.hurtMarked = true;
        gore(p, 0.3f);
    }

    protected static void gore(Player p, float amount) {
        if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(amount));
    }

    /** Both hands. They take a moment to get there. Walking backwards is not enough, but a run is. */
    private void snatch(Player target) {
        getNavigation().stop();
        if (stateTicks <= SNATCH_CLOSES) Pursuit.press(this, target, 0.4);
        if (stateTicks < SNATCH_CLOSES - 1) face(target.position(), 14);
        if (stateTicks == 2) playSound(growl(), 1.3f, 1.25f);
        if (stateTicks == SNATCH_CLOSES && inFront(target, strikeReach() - 0.25) && !busy(target) && roomAbove()) {
            take(target);
            return;
        }
        if (stateTicks < SNATCH_TICKS + 4) return;
        snatchCooldown = 45;
        strikeCooldown = 6;
        enter(State.CHASE);
    }

    private boolean roomAbove() {
        return level().noCollision(this, AABB.ofSize(toWorld(0, 1.45, 0.5), 0.5, 0.7, 0.5));
    }

    private void take(Player p) {
        taking(p);
        grip = GRIP;
        holdFor = Prompts.unhurried(p, 62);
        entityData.set(VICTIM, Optional.of(p.getUUID()));
        enter(State.HOLD);
        p.stopSleeping();
        p.stopUsingItem();
        p.startRiding(this, true);
        playSound(ModSounds.GORE_GRAB.get(), 1.5f, 1f);
        gore(p, 0.15f);
        Prompts.mash(p, this, Prompts.Action.JUMP, "grip", () -> 1 - grip / GRIP, () -> grip -= 2);
    }

    private void hold(Player target) {
        getNavigation().stop();
        if (target.getVehicle() != this || grip <= 0) {
            throwOff(target);
            return;
        }
        grip = Math.min(GRIP, grip + 0.06f);
        if (stateTicks == 14) playSound(growl(), 1.5f, 0.8f);
        if (stateTicks < holdFor) return;
        Prompts.miss(this);
        keep();
    }

    protected void throwOff(Player p) {
        letGo();
        Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
        if (p.level() == level() && distanceToSqr(p) < 25) { // not if somebody took them far away
            p.push(ahead.x * 0.55, 0.2, ahead.z * 0.55);
            p.hurtMarked = true;
        }
        snatchCooldown = 130;
        strikeCooldown = 45;
        playSound(getHurtSound(damageSources().generic()), 1.4f, 0.9f);
        enter(State.DAZED);
        level().broadcastEntityEvent(this, EVENT_FLINCH);
    }

    // ------------------------------------------------------------------ the end of it

    /** Every tick from the moment nothing helps any more. */
    protected void finish() {
        getNavigation().stop();
        Tearing how = tearing();
        ServerLevel server = (ServerLevel) level();
        int t = stateTicks;
        if (t < how.tear) {
            if (!(getTarget() instanceof Player p) || !p.isAlive() || p.getVehicle() != this) { // someone took them away from it
                letGo();
                enter(State.CHASE);
                return;
            }
            if (t == 1) playSound(growl(), 1.8f, 0.7f);
            if (t == 3) Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 0.95f);
            Vec3 waist = how.half(true, t).in(position(), yBodyRot).at();
            if (how == Tearing.BITE && (t == 14 || t == 25)) { // the teeth go in
                playSound(ModSounds.GORE_CRUNCH.get(), 1.8f, 0.95f + random.nextFloat() * 0.1f);
                Blood.hit(p, waist, new Vec3(0, -0.4, 0).add(Vec3.directionFromRotation(0, yBodyRot).scale(0.5)), 14, Blood.Style.BURST);
                playSound(ModSounds.ENDING_SQUELCH.get(), 1.6f, 0.9f);
                Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.5f, t == 14 ? 1.04f : 1.14f);
                gore(p, 0.3f);
            }
            if (how == Tearing.PULL && t == how.turn + 2) {
                playSound(ModSounds.GORE_STRETCH.get(), 1.8f, 1f);
                Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.6f, 1.12f);
            }
            if (how == Tearing.PULL && t > how.turn + 8 && t % 3 == 0) { // it starts to give
                Blood.hit(p, waist, new Vec3(random.nextGaussian() * 0.3, -0.6, random.nextGaussian() * 0.3), 3 + 0.4f * (t - how.turn), Blood.Style.BURST);
                gore(p, 0.05f);
            }
            return;
        }
        if (t == how.tear) {
            apart(server, how);
            return;
        }
        if (victim() == null) {
            enter(State.ROAM);
            return;
        }
        if (t < how.drop) Corpses.cover(corpse, this, null, 0);
        if (t < how.drop + 6 && t % 3 == 0) // what was inside keeps coming out of both ends
            for (boolean upper : new boolean[] {true, false}) {
                Tearing.Frame f = how.half(upper, t).in(position(), yBodyRot);
                Vec3 end = f.out(0, upper ? -0.08 : 0.08, 0), way = end.subtract(f.at()).normalize();
                float left = 1 - (t - how.tear) / (float) (how.drop + 8 - how.tear);
                Blood.burst(server, end, way.scale(0.3 + 0.5 * left).add(0, -0.3, 0), 3 + 9 * left, Blood.Kind.RED);
            }
        if (t == how.drop) for (boolean upper : new boolean[] {true, false}) Remains.drop(this, victim(), upper, how.half(upper, t).in(position(), yBodyRot), worn, corpse);
        if (t == how.tear + 5 || t == how.tear + 16) playSound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.85f);
        if (t == how.drop + 8) playSound(growl(), 1.6f, 0.75f);
        if (t < how.length) return;
        sated = 500;
        trail = null;
        setTarget(null);
        enter(State.ROAM);
    }

    private void apart(ServerLevel server, Tearing how) {
        Player p = getTarget() instanceof Player player ? player : null;
        if (p == null) {
            letGo();
            enter(State.ROAM);
            return;
        }
        Vec3 waist = how.half(true, how.tear).in(position(), yBodyRot).at(), side = new Vec3(1, 0, 0).yRot(-yBodyRot * Mth.DEG_TO_RAD);
        playSound(ModSounds.GORE_TEAR.get(), 2.4f, 0.97f + random.nextFloat() * 0.06f);
        Ending.voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 0.95f);
        Blood.hit(p, waist, new Vec3(0, -1, 0), 40, Blood.Style.BURST);
        Blood.burst(server, waist, side.add(0, 0.25, 0), 26, Blood.Kind.RED);
        Blood.burst(server, waist, side.scale(-1).add(0, 0.25, 0), 26, Blood.Kind.RED);
        Blood.burst(server, waist, Vec3.directionFromRotation(0, yBodyRot).add(0, 0.35, 0), 22, Blood.Kind.RED);
        gore(p, 0.62f);
        Vec3 under = toWorld(0, 0.05, 0.75);
        letGo();
        p.moveTo(under.x, getY() + 0.05, under.z);
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
        if (p.isAlive()) { // a totem, or something else that would not have it
            throwOff(p);
            return;
        }
        corpse = Corpses.of(p);
        worn = Worn.last(p);
        Corpses.cover(corpse, this, null, 0);
        if (p instanceof ServerPlayer player) {
            dying = player;
            dyingFor = 0;
        }
    }

    protected final void letGo() {
        Prompts.cancel(this);
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
    }

    /** Nobody gets down from this by crouching. */
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Butcher b && !b.level().isClientSide && !b.lettingGo && !b.isRemoved() && b.isAlive()
                && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    /** Held up against a low ceiling is not the same as buried in it, and once it has begun nothing else gets to end it. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().getVehicle() instanceof Butcher b)) return;
        if (event.getSource().is(DamageTypes.IN_WALL) || holding(b.state()) && b.state() != State.HOLD && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        Vec3 at = Tearing.HOLD.yRot(-yBodyRot * Mth.DEG_TO_RAD);
        move.accept(rider, getX() + at.x, getY() + at.y - Tearing.LEGS, getZ() + at.z);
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

    /** The middle of its head in what it is doing now, in its own space. */
    protected abstract Vec3 head();

    public Vec3 headAt() {
        return toWorld(head().x, head().y, head().z);
    }

    public Vec3 chestAt() {
        return toWorld(0, state() == State.CHASE || state() == State.CHARGE ? 1.25 : 1.4, state() == State.CHASE || state() == State.CHARGE ? 0.2 : 0);
    }

    protected static double miss(Vec3 a, Vec3 from, Vec3 dir) {
        Vec3 p = a.subtract(from);
        return p.subtract(dir.scale(p.dot(dir))).length();
    }

    /** Called for every bullet before its damage is dealt. Gives how much of that damage counts; above 1 for the head. */
    public abstract float shot(Vec3 from, Vec3 dir);

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive() || isNoAi()) return hit;
        State s = state();
        if (s == State.HOLD) grip -= amount * 1.2f;
        hurtWhile(s, amount);
        if (s == State.KILL && stateTicks < savedUntil() && (pain += amount) > 32 && getTarget() instanceof Player p) throwOff(p); // a friend can still stop it
        if (flinchCooldown == 0 && amount >= 3 && s != State.KILL) {
            flinchCooldown = 24;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof Player by && prey(by)) {
            trail = by.position();
            if (s.ordinal() <= State.SLIP.ordinal() && s != State.DAZED) {
                sated = 0;
                setTarget(by);
                enter(State.CHASE);
            }
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        letGo();
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) letGo();
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 160 && !level().isClientSide && !isRemoved()) {
            ((ServerLevel) level()).sendParticles(ModParticles.HAZE.get(), getX(), getY() + 0.3, getZ(), 14, 0.6, 0.2, 0.6, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        if (level().isClientSide) {
            clientFlinchAge++;
            clientStateAge++;
        } else if (dying != null) { // the game takes the dead away after a second, and everything they can see with them
            if (dying.isRemoved() || dying.isAlive() || ++dyingFor > 110) dying = null;
            else dying.deathTime = Math.min(dying.deathTime, 8);
        }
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
        return !holding(state()) && super.isPushable();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.2, 1.2, 2.2);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(step(), state() == State.CHASE || state() == State.CHARGE ? 1.1f : 0.5f, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return state() == State.ROAM || state() == State.SEARCH || state() == State.CHASE ? growl() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 170;
    }

    protected static ResourceKey<DamageType> damage(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id(name));
    }
}
