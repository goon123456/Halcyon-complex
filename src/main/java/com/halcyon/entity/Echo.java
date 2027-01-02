package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pulse;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.network.HearingPayload;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Blind. It hunts by sound alone: footsteps, doors, shots, and from close by the heart of whoever is hiding from it.
 * It never knows where someone is, only where it last heard them. Where there is room overhead it takes people up
 * and lets go. A shot beside its ears is more than it can bear.
 */
public class Echo extends Prowler {
    public enum State { ROOST, DROP, ROAM, LISTEN, SEARCH, DEAF, CHASE, SCREECH, RAKE, SWOOP, CARRY }

    /** Where a bullet lands. */
    public enum Zone { HEAD, EAR, BODY, WING }

    public static final ResourceKey<DamageType> BEHEADED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("beheaded"));
    public static final byte EVENT_FLINCH = 74;
    /** With this much of its wings shot away it cannot fly. */
    public static final float GROUNDED = 0.6f;
    /** A shot this close leaves it deaf for a while. */
    public static final double TOO_LOUD = 9;
    private static final double HANG = 2.15; // from the ceiling down to the bottom of it. Also in echo_anim.py
    private static final int SCREECH_TICKS = 40, BLAST = 11, RAKE_TICKS = 16, RAKE_HITS = 7, DEAF_TICKS = 75;
    private static final float GRIP = 30;
    private static final double SCREECH_REACH = 15, LIFT = 16;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Echo.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> WINGS = SynchedEntityData.defineId(Echo.class, EntityDataSerializers.FLOAT);

    private final EchoPart[] parts;
    private int stateTicks, quiet, searching, untilListen = 120;
    private int rakeCooldown, screechCooldown, swoopCooldown = 60, deafCooldown, flinchCooldown;
    private float grip, alarm;
    private double liftedFrom;
    private boolean lettingGo;
    /** Whoever crouched under the swoop, and how long it climbs before it comes down. */
    @Nullable private Player ducked;
    private int climb;
    private boolean warned; // about this swoop
    private enum Hang { NOT_YET, REACHING, ON, SLIPPED }
    private Hang hang = Hang.NOT_YET;
    /** The only thing it knows about anyone. */
    @Nullable private Vec3 heard;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000;

    public Echo(EntityType<? extends Echo> type, Level level) {
        super(type, level);
        parts = new EchoPart[] {new EchoPart(this, false, 1.6f, 1.35f, 0), new EchoPart(this, true, 3.4f, 1.6f, 0.4)};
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
    public EchoPart[] getParts() {
        return parts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 280).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.SAFE_FALL_DISTANCE, 512);
    }

    public static boolean canSpawn(EntityType<Echo> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Echo.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) hang();
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
        builder.define(WINGS, 0f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Roost", state() == State.ROOST);
        tag.putFloat("TornWings", tornWings());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(WINGS, Mth.clamp(tag.getFloat("TornWings"), 0, 1));
        enter(tag.getBoolean("Roost") ? State.ROOST : State.ROAM);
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
        setNoGravity(state == State.ROOST || state == State.SWOOP || state == State.CARRY);
        stateTicks = 0;
        quiet = 0;
    }

    /** 0 whole, 1 nothing left between the fingers. */
    public float tornWings() {
        return entityData.get(WINGS);
    }

    private boolean canFly() {
        return tornWings() < GROUNDED;
    }

    /** The wings are open, so there is more of it to hit. */
    public boolean isSpread() {
        State s = state();
        return s == State.DROP || s == State.SCREECH || s == State.SWOOP || s == State.CARRY;
    }

    // ------------------------------------------------------------------ hearing

    /** Something made a sound. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (source == this || !isAlive() || source instanceof Player p && !prey(p)) return;
        switch (state()) {
            case DEAF, SCREECH, CARRY -> {}
            case ROOST -> {
                if (loudness < 0.3f) return;
                notice(pos, source);
                enter(State.DROP);
            }
            case ROAM -> {
                notice(pos, source);
                alarm = loudness;
                enter(State.LISTEN);
            }
            case LISTEN, SEARCH -> {
                notice(pos, source);
                alarm += loudness;
                if (alarm > 1.1f) enter(State.CHASE);
            }
            default -> notice(pos, source);
        }
    }

    private void notice(Vec3 pos, @Nullable Entity source) {
        heard = pos;
        quiet = 0;
        searching = 0;
        if (source instanceof LivingEntity e && prey(e)) setTarget(e);
    }

    /** Someone fired a gun, or something blew up, right beside it. */
    public void deafen() {
        State s = state();
        if (deafCooldown > 0 || s == State.DEAF || !isAlive() || isNoAi()) return;
        if (s == State.CARRY) letGo();
        getNavigation().stop();
        deafCooldown = DEAF_TICKS + 140;
        alarm = 0;
        heard = null;
        setTarget(null);
        enter(State.DEAF);
        playSound(ModSounds.ECHO_HURT.get(), 1.6f, 0.8f);
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.spared(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** The nearest heart it can hear from here. */
    @Nullable
    private Player heartbeat() {
        Player best = null;
        double near = Double.MAX_VALUE;
        for (Player p : level().players()) {
            double reach = Pulse.reach(p) * (hasLineOfSight(p) ? 1 : 0.6), d = distanceTo(p);
            if (d < reach && d < near && prey(p)) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** Clicks, and hears what moved in what comes back. Someone who stands perfectly still is only another shape. */
    @Nullable
    private Player click() {
        playSound(ModSounds.ECHO_CLICK.get(), 1.4f, 0.95f + random.nextFloat() * 0.1f);
        for (Player p : level().players())
            if (prey(p) && distanceToSqr(p) < 14 * 14 && Pulse.moving(p) && hasLineOfSight(p)) return p;
        return null;
    }

    /** Goes up to the ceiling above it, if there is one it can hang from. */
    private boolean hang() {
        if (!canFly()) return false;
        BlockPos.MutableBlockPos at = blockPosition().mutable();
        for (int i = 0; i < 16; i++) {
            at.move(Direction.UP);
            BlockState block = level().getBlockState(at);
            if (block.getCollisionShape(level(), at).isEmpty()) continue;
            if (i < 3 || !block.isFaceSturdy(level(), at, Direction.DOWN)) return false;
            setPos(getX(), at.getY() - HANG, getZ());
            enter(State.ROOST);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ hunting

    /** Somebody it has killed, for as long as it is still busy with them. */
    @Nullable private Ending ending;

    private boolean busy() {
        if (ending == null) return false;
        getNavigation().stop();
        int age = ending.age();
        if (age == Ending.AGAIN || age == Ending.AGAIN + 22) enter(State.RAKE);
        else if (state() != State.CHASE && (age > 14 && age < Ending.AGAIN || age == Ending.AGAIN + 17 || age == Ending.AGAIN + 39)) enter(State.CHASE);
        if (!ending.over()) return true;
        ending = null;
        rakeCooldown = 40;
        alarm = 0;
        enter(State.LISTEN);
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
                repath = 6;
                getNavigation().moveTo(to.x, to.y, to.z, speed);
            } else getNavigation().setSpeedModifier(speed);
        }

        @Override
        public void tick() {
            stateTicks++;
            if (busy()) return;
            if (rakeCooldown > 0) rakeCooldown--;
            if (screechCooldown > 0) screechCooldown--;
            if (swoopCooldown > 0) swoopCooldown--;
            if (deafCooldown > 0) deafCooldown--;
            alarm = Math.max(0, alarm - 0.006f);
            LivingEntity target = getTarget();
            if (target != null && (!prey(target) || distanceToSqr(target) > 70 * 70)) {
                if (state() == State.CARRY) {
                    letGo();
                    enter(State.DROP);
                }
                setTarget(null);
                target = null;
            }
            switch (state()) {
                case ROOST -> roost();
                case DROP -> {
                    getNavigation().stop();
                    if (stateTicks == 1) playSound(ModSounds.ECHO_WING.get(), 1.4f, 0.85f);
                    if (heard != null) face(heard, 12);
                    Vec3 v = getDeltaMovement();
                    setDeltaMovement(v.x * 0.9, canFly() ? Math.max(v.y, -0.42) : v.y, v.z * 0.9);
                    if (stateTicks > 5 && onGround() || stateTicks > 120 || isInWater()) enter(heard != null ? State.CHASE : State.LISTEN);
                }
                case ROAM -> {
                    if (feelHeart()) return;
                    if (--untilListen <= 0) {
                        untilListen = 140 + random.nextInt(160);
                        enter(State.LISTEN);
                        return;
                    }
                    if (!getNavigation().isDone()) return;
                    if (++quiet > 320 && level().getNearestPlayer(Echo.this, 24) == null && hang()) return;
                    if (random.nextInt(50) == 0) {
                        Vec3 to = DefaultRandomPos.getPos(Echo.this, 14, 6);
                        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.55);
                    }
                }
                case LISTEN -> listen();
                case SEARCH -> {
                    if (feelHeart()) return;
                    searching++;
                    if (heard != null && position().distanceToSqr(heard) > 3) go(heard, 0.85);
                    else if (stateTicks > 20 && random.nextInt(25) == 0) heard = DefaultRandomPos.getPos(Echo.this, 8, 4);
                    if (stateTicks > 70) enter(State.LISTEN);
                }
                case DEAF -> {
                    getNavigation().stop();
                    if (stateTicks % 22 == 12) playSound(ModSounds.ECHO_CHITTER.get(), 1.1f, 0.7f + random.nextFloat() * 0.2f);
                    if (stateTicks > DEAF_TICKS) enter(State.LISTEN);
                }
                case CHASE -> chase();
                case SCREECH -> screech();
                case RAKE -> rake();
                case SWOOP -> swoop();
                case CARRY -> carry(target);
            }
        }

        private void roost() {
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            if (stateTicks % 10 != 0) return;
            BlockPos above = BlockPos.containing(getX(), getY() + HANG + 0.3, getZ());
            Player p = heartbeat();
            if (p != null) notice(p.position(), p);
            if (p != null || level().getBlockState(above).getCollisionShape(level(), above).isEmpty()) enter(State.DROP);
        }

        private boolean feelHeart() {
            if (stateTicks % 5 != 0) return false;
            Player p = heartbeat();
            if (p == null) return false;
            notice(p.position(), p);
            enter(State.CHASE);
            return true;
        }

        /** Everything stops, and only the ears move. */
        private void listen() {
            getNavigation().stop();
            if (heard != null) face(heard, 8);
            if (feelHeart()) return;
            if (stateTicks == 18) {
                Player p = click();
                if (p != null) {
                    notice(p.position(), p);
                    enter(State.CHASE);
                    return;
                }
            }
            if (stateTicks < 34) return;
            if (heard != null && searching < 420) enter(State.SEARCH);
            else {
                heard = null;
                searching = 0;
                setTarget(null);
                enter(State.ROAM);
            }
        }

        private void chase() {
            if (stateTicks % 6 == 0) {
                Player p = heartbeat();
                if (p != null) notice(p.position(), p);
            }
            if (heard == null) {
                enter(State.LISTEN);
                return;
            }
            LivingEntity near = touching(1.5);
            if (near != null) {
                face(near.position(), 30);
                if (rakeCooldown == 0) {
                    notice(near.position(), near);
                    enter(State.RAKE);
                } else getNavigation().stop();
                return;
            }
            double d = position().distanceTo(heard);
            quiet++;
            if (screechCooldown == 0 && d < 13 && d > 2.5 && getTarget() != null && hasLineOfSight(getTarget())) {
                enter(State.SCREECH);
                return;
            }
            if (swoopCooldown == 0 && canFly() && quiet < 25 && d > 5 && d < 24 && open(blockPosition(), 3) && clearTo(heard)) {
                enter(State.SWOOP);
                return;
            }
            getLookControl().setLookAt(heard.x, heard.y + 1, heard.z, 40, 30);
            go(heard, getTarget() == null ? Pursuit.pace(Echo.this, 7.6) : Pursuit.pace(Echo.this, getTarget(), 7.6));
            if (stateTicks % 34 == 10) playSound(ModSounds.ECHO_CHITTER.get(), 1.4f, 1f + random.nextFloat() * 0.15f);
            if (d < 1.6 && quiet > 12 || quiet > 130) { // here, and nobody is
                alarm = 0.5f;
                enter(State.LISTEN);
            }
        }

        private void screech() {
            getNavigation().stop();
            if (heard != null && stateTicks < BLAST) face(heard, 20);
            if (stateTicks == 6) playSound(ModSounds.ECHO_SCREECH.get(), 4f, 0.96f + random.nextFloat() * 0.08f);
            if (stateTicks == BLAST) blast();
            if (stateTicks >= BLAST && stateTicks < BLAST + 12) ring((stateTicks - BLAST + 1) * 1.2);
            if (stateTicks < SCREECH_TICKS) return;
            screechCooldown = 320 + random.nextInt(120);
            LivingEntity target = getTarget(); // a sound like that comes back off everything in the room, and off whoever is in it
            if (target != null && distanceToSqr(target) < 24 * 24 && hasLineOfSight(target)) notice(target.position(), target);
            enter(State.CHASE);
        }

        private void rake() {
            getNavigation().stop();
            LivingEntity near = touching(2.4);
            if (near != null && stateTicks <= RAKE_HITS) Pursuit.press(Echo.this, near, 0.4);
            if (near != null && stateTicks < RAKE_HITS) face(near.position(), 18);
            if (stateTicks == 4) playSound(ModSounds.ECHO_RAKE.get(), 1.3f, 0.9f + random.nextFloat() * 0.2f);
            if (stateTicks == RAKE_HITS) {
                Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
                for (Player p : level().players()) {
                    if (!prey(p) || gap(p) > 1.9 || Math.abs(p.getY() - getY()) > 1.8 || !hasLineOfSight(p)) continue;
                    Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
                    if (to.lengthSqr() > 0.4 && to.normalize().dot(ahead) < 0.15) continue;
                    wound(p, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), 0.35f);
                    p.knockback(0.55, ahead.z * 0.7 - ahead.x * 0.7, -ahead.x * 0.7 - ahead.z * 0.7);
                    p.hurtMarked = true;
                }
            }
            if (stateTicks < RAKE_TICKS) return;
            rakeCooldown = 12;
            enter(State.CHASE);
        }

        /** Off the ground and at the last sound, feet first. It does not steer by sight, so stepping aside quietly works. */
        private void swoop() {
            getNavigation().stop();
            if (stateTicks == 1) climb();
            if (!warned) warn();
            if (stateTicks % 11 == 1) playSound(ModSounds.ECHO_WING.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
            if (heard == null || !canFly() || isInWater()) {
                land();
                return;
            }
            boolean over = ducked != null && ducked.position().subtract(position()).horizontalDistance() < 4;
            Vec3 to = heard.add(0, over ? 2.7 : 0.7, 0).subtract(position());
            face(heard, 14);
            Vec3 want = stateTicks < climb ? new Vec3(to.x, 0, to.z).normalize().scale(0.18).add(0, stateTicks < 9 ? 0.30 : 0.04, 0) : to.normalize().scale(0.85);
            setDeltaMovement(getDeltaMovement().lerp(want, 0.28));
            hasImpulse = true;
            if (stateTicks > 6) for (Player p : level().players()) {
                if (!prey(p) || p == ducked || !getBoundingBox().inflate(0.45, 0.6, 0.45).intersects(p.getBoundingBox())) continue;
                Prompts.miss(Echo.this);
                notice(p.position(), p);
                if (!p.isPassenger() && open(p.blockPosition().above(), 7)) take(p);
                else {
                    wound(p, 6, 0.3f);
                    p.knockback(0.9, -getDeltaMovement().x, -getDeltaMovement().z);
                    p.hurtMarked = true;
                    land();
                }
                return;
            }
            if (stateTicks > climb + 3 && (to.lengthSqr() < 1.5 || horizontalCollision || onGround()) || stateTicks > climb + 51) land();
        }

        private int flight() {
            return heard == null ? 0 : (int) (position().distanceTo(heard) / 0.85);
        }

        private void climb() {
            ducked = null;
            warned = false;
            climb = getTarget() instanceof Player p ? Math.max(9, Prompts.window(p, 16) - flight()) : 9;
        }

        /** Whoever it is coming for hears it, and has until it gets there to be lower than its feet. */
        private void warn() {
            if (!(getTarget() instanceof Player p) || heard == null || p.position().distanceToSqr(heard) > 9 || !Prompts.free(p)) return;
            int need = Prompts.window(p, 16), left = Math.max(0, climb - stateTicks) + flight();
            if (left > need) return; // not until it is nearly there
            warned = true;
            Prompts.press(p, Echo.this, Prompts.Action.SNEAK, Math.max(left, 6), false, "duck", ok -> {
                if (!ok || state() != State.SWOOP) return;
                ducked = p;
                Vec3 on = p.position().subtract(position()).multiply(1, 0, 1).normalize();
                heard = p.position().add(on.scale(9)); // the air it felt move went that way
            });
        }

        private void land() {
            Prompts.cancel(Echo.this);
            swoopCooldown = 130 + random.nextInt(80);
            enter(State.DROP);
        }

        /** Up, as far as there is room, a moment to be looked at, and then it opens its feet. */
        private void carry(@Nullable LivingEntity target) {
            getNavigation().stop();
            if (target == null || target.getVehicle() != Echo.this || grip <= 0 || !canFly()) {
                letGo();
                land();
                return;
            }
            if (hang == Hang.ON) { // it cannot stay up with someone on its leg
                setDeltaMovement(getDeltaMovement().lerp(new Vec3(0, -0.34, 0), 0.2));
                hasImpulse = true;
                if (stateTicks % 10 == 1) playSound(ModSounds.ECHO_WING.get(), 1.8f, 1.1f + random.nextFloat() * 0.1f);
                if (getY() > liftedFrom + 0.2 && !verticalCollision && ++quiet < 120) return;
                heard = target.position();
                letGo();
                land();
                return;
            }
            if (stateTicks % 10 == 1) playSound(ModSounds.ECHO_WING.get(), 1.8f, 0.85f + random.nextFloat() * 0.1f);
            boolean top = getY() - liftedFrom >= LIFT || stateTicks > 10 && !open(blockPosition().above(), 2) || stateTicks > 130;
            setDeltaMovement(getDeltaMovement().lerp(new Vec3(0, top ? 0.02 : 0.36, 0), 0.2));
            hasImpulse = true;
            if (stateTicks == 26) wound(target, 3, 0.2f);
            if (!top) {
                quiet = 0;
                return;
            }
            if (++quiet == 4) playSound(ModSounds.ECHO_CHITTER.get(), 1.3f, 0.8f);
            if (hang == Hang.NOT_YET) {
                hang = Hang.REACHING;
                Prompts.press(target, Echo.this, Prompts.Action.USE, Prompts.unhurried(target, 16), false, "hang", ok -> {
                    if (state() != State.CARRY) return;
                    hang = ok ? Hang.ON : Hang.SLIPPED;
                    quiet = ok ? 0 : quiet;
                });
            }
            if (hang == Hang.REACHING ? quiet < 90 : quiet < 16) return;
            heard = target.position().add(0, liftedFrom - getY(), 0);
            letGo();
            land();
        }
    }

    /** Nothing solid for this many blocks up from here. */
    private boolean open(BlockPos from, int up) {
        for (int i = 0; i < up; i++) if (!level().getBlockState(from.above(i)).getCollisionShape(level(), from.above(i)).isEmpty()) return false;
        return true;
    }

    private boolean clearTo(Vec3 at) {
        return level().clip(new net.minecraft.world.level.ClipContext(position().add(0, 1.6, 0), at.add(0, 1, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Empty space between it and someone. */
    private double gap(LivingEntity e) {
        return Math.max(0, e.position().subtract(position()).horizontalDistance() - e.getBbWidth() / 2 - 0.45);
    }

    /** Whoever is within reach. This close it needs no sound: it feels the air move. */
    @Nullable
    private LivingEntity touching(double reach) {
        Player best = null;
        for (Player p : level().players())
            if (prey(p) && gap(p) < reach && Math.abs(p.getY() - getY()) < 1.8 && (Pulse.moving(p) || gap(p) < 0.6) && hasLineOfSight(p) && (best == null || gap(p) < gap(best))) best = p;
        return best;
    }

    private void face(Vec3 at, float max) {
        if (at.subtract(position()).horizontalDistanceSqr() < 0.05) return;
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    private void wound(LivingEntity target, float damage, float gore) {
        target.invulnerableTime = 0;
        if (target.getVehicle() == this) damage = Math.max(0.01f, Math.min(damage, target.getHealth() + target.getAbsorptionAmount() - 1)); // the floor does that
        if (!target.hurt(new DamageSource(level().registryAccess().holderOrThrow(BEHEADED), this), damage)) return;
        if (!target.isAlive() && ending == null && (ending = Ending.begin(Ending.Kind.BEHEAD, this, target)) != null) {
            setTarget(null);
            heard = null;
        }
        if (target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(gore));
    }

    /** One screech knocks a whole room back. */
    private void blast() {
        Vec3 mouth = position().add(0, 1.4, 0);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SCREECH_REACH))) {
            double d = e.distanceTo(this);
            if (e == this || d > SCREECH_REACH || e instanceof Player p && (p.isSpectator() || Infection.spared(p)) || !hasLineOfSight(e)) continue;
            float k = (float) (1 - d / SCREECH_REACH);
            Vec3 away = e.position().add(0, 0.9, 0).subtract(mouth).normalize();
            e.push(away.x * (0.3 + 0.8 * k), 0.14 + 0.22 * k, away.z * (0.3 + 0.8 * k));
            e.hurtMarked = true;
            if (e instanceof Player p && prey(p)) e.hurt(damageSources().mobAttack(this), Math.max(0.01f, Math.min(1 + 4 * k, p.getHealth() + p.getAbsorptionAmount() - 1))); // nobody dies of the noise
            if (e instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new HearingPayload(Pulse.get(player), 0.45f + 0.55f * k));
        }
    }

    /** The dust it lifts off the floor, going outwards. */
    private void ring(double r) {
        if (!(level() instanceof ServerLevel server)) return;
        int n = (int) (10 + r * 4);
        for (int i = 0; i < n; i++) {
            double a = (i + random.nextFloat()) * Mth.TWO_PI / n, x = getX() + Math.cos(a) * r, z = getZ() + Math.sin(a) * r;
            BlockPos floor = BlockPos.containing(x, getY() - 0.5, z);
            BlockState block = level().getBlockState(floor);
            if (block.isAir() || !level().getBlockState(floor.above()).getCollisionShape(level(), floor.above()).isEmpty()) continue;
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), x, floor.getY() + 1.05, z, 2, 0.15, 0.02, 0.15, 0.12);
            if (i % 5 == 0) server.sendParticles(com.halcyon.registry.ModParticles.HAZE.get(), x, floor.getY() + 1.15, z, 0, Math.cos(a), 0.15, Math.sin(a), 0.10);
        }
    }

    // ------------------------------------------------------------------ carrying

    private void take(Player p) {
        setPos(p.getX(), p.getY() + 1.25, p.getZ());
        setDeltaMovement(getDeltaMovement().multiply(0.3, 0, 0.3));
        liftedFrom = getY();
        grip = GRIP;
        hang = Hang.NOT_YET;
        enter(State.CARRY);
        p.stopSleeping();
        p.stopUsingItem();
        p.startRiding(this, true);
        playSound(ModSounds.ECHO_CHITTER.get(), 1.8f, 1.2f);
        wound(p, 3, 0.25f);
        Prompts.mash(p, this, Prompts.Action.JUMP, "loose", () -> 1 - grip / GRIP, () -> grip -= 4);
    }

    private void letGo() {
        Prompts.cancel(this);
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
    }

    /** Nobody climbs down from this by crouching. */
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Echo echo && !echo.level().isClientSide && !echo.lettingGo && !echo.isRemoved()
                && echo.isAlive() && echo.state() == State.CARRY && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot).scale(0.2);
        move.accept(rider, getX() + ahead.x, getY() + 0.42 - rider.getBbHeight() * 0.85, getZ() + ahead.z);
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

    /** A point given as left, up, forward in its own space. */
    private Vec3 toWorld(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    /** Where its head and the tips of its ears are in what it is doing now. */
    private Vec3[] headAndEars() {
        return switch (state()) {
            case ROOST -> new Vec3[] {toWorld(0, 0.42, -0.10), toWorld(0, 0.40, -0.5)};
            case SCREECH, RAKE -> new Vec3[] {toWorld(0, 1.28, 0.22), toWorld(0, 1.72, 0.08)};
            case SWOOP, DROP -> new Vec3[] {toWorld(0, 1.28, 0.42), toWorld(0, 1.55, 0.12)};
            case CARRY -> new Vec3[] {toWorld(0, 1.62, 0.25), toWorld(0, 1.95, 0.30)};
            case DEAF -> new Vec3[] {toWorld(0, 0.45, 0.45), toWorld(0, 0.72, 0.20)};
            default -> new Vec3[] {toWorld(0, 0.80, 0.50), toWorld(0, 1.24, 0.42)};
        };
    }

    public Vec3 center(Zone zone) {
        Vec3[] head = headAndEars();
        return switch (zone) {
            case HEAD -> head[0];
            case EAR -> head[0].lerp(head[1], 0.75);
            case BODY -> state() == State.ROOST ? toWorld(0, 0.95, 0) : toWorld(0, isSpread() ? 0.95 : 0.60, 0);
            case WING -> toWorld(isSpread() ? 1.15 : 0.55, isSpread() ? 1.15 : 0.75, 0.05);
        };
    }

    private static double miss(Vec3 a, Vec3 b, Vec3 from, Vec3 dir) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i <= 6; i++) {
            Vec3 p = a.lerp(b, i / 6.0).subtract(from);
            best = Math.min(best, p.subtract(dir.scale(p.dot(dir))).length());
        }
        return best;
    }

    /** Called for every bullet before its damage is dealt. */
    public Zone shot(float damage, Vec3 from, Vec3 dir, @Nullable Entity by) {
        Vec3[] head = headAndEars();
        Vec3 body = center(Zone.BODY), along = state() == State.ROOST ? new Vec3(0, 0.3, 0) : Vec3.directionFromRotation(0, yBodyRot).scale(0.35);
        Zone zone = by != null && by.getVehicle() == this ? Zone.BODY
                : miss(head[0], head[0], from, dir) < 0.16 ? Zone.HEAD
                : miss(head[0].lerp(head[1], 0.3), head[1], from, dir) < 0.17 ? Zone.EAR
                : miss(body.subtract(along), body.add(along), from, dir) < 0.25 ? Zone.BODY : Zone.WING;
        if (zone == Zone.WING) entityData.set(WINGS, Math.min(1, tornWings() + damage / (isSpread() ? 60f : 110f)));
        Blood.aim(this, center(zone), from, dir, zone == Zone.WING ? 0.35f : 1);
        if (zone == Zone.EAR) deafen();
        return zone;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive() || isNoAi()) return hit;
        grip -= amount * 1.5f;
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 24;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        State s = state();
        if (s != State.DEAF && source.getEntity() instanceof LivingEntity by && prey(by)) { // it can tell which way that came from
            notice(by.position(), by);
            if (s == State.ROAM || s == State.LISTEN || s == State.SEARCH) enter(State.CHASE);
        }
        if (s == State.ROOST) enter(State.DROP);
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        letGo();
        super.die(source);
        setNoGravity(false);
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
            ((ServerLevel) level()).sendParticles(com.halcyon.registry.ModParticles.HAZE.get(), getX(), getY() + 0.3, getZ(), 12, 0.8, 0.15, 0.8, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        for (EchoPart part : parts) {
            Vec3 old = part.position();
            part.setPos(getX(), getY() + part.up, getZ());
            part.xo = part.xOld = old.x;
            part.yo = part.yOld = old.y;
            part.zo = part.zOld = old.z;
        }
        if (level().isClientSide) clientFlinchAge++;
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
        return state() != State.ROOST && state() != State.CARRY && super.isPushable();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.2, 1.4, 2.2);
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        boolean fast = state() == State.CHASE;
        playSound(ModSounds.ECHO_STEP.get(), fast ? 0.9f : 0.35f, (fast ? 0.85f : 1f) + random.nextFloat() * 0.15f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        State s = state();
        return s == State.ROAM || s == State.SEARCH || s == State.ROOST && random.nextInt(3) == 0 ? ModSounds.ECHO_CHITTER.get() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 150;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ECHO_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.ECHO_DEATH.get();
    }
}
