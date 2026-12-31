package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.BodyZone;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.network.PinPayload;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Technician O. Brand, six feet of glossy black canine. Hunts by sound, follows at the edge of
 * the light, and either leaves lacquer in the wound or does not leave anything at all.
 */
public class Inkhound extends Prowler {
    public enum State { ROAM, SEARCH, STALK, STARE, SCREAM, CHASE, BITE, POUNCE, MAUL }

    public static final byte EVENT_FLINCH = 71;
    public static final byte EVENT_SPEAK = 72;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Inkhound.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> SEVERED = SynchedEntityData.defineId(Inkhound.class, EntityDataSerializers.BYTE);
    /** Damage a leg takes before it comes off. */
    private static final float LEG_HEALTH = 16f;
    /** One turn of the maul clip, in ticks. Its jaws close on the ninth. */
    private static final int MAUL_LOOP = 17, MAUL_SNAP = 9;
    private static final int HOLDS_TO_KICK = 3;

    private final HoundPart[] parts;
    private final float[] legDamage = new float[4];
    private int stateTicks;
    private int patience;
    private int pounceCooldown;
    private int biteCooldown;
    private int speakCooldown = 200;
    private int lostSight;
    private int gripDamage;
    private int flinchCooldown;
    /** Ticks until it leaps, and ticks it stands there after missing or being kicked. */
    private int coil, dazed;
    /** Where it was going to land when its target got out of the way. */
    @Nullable private Vec3 dodged;
    /** The next bite while it has someone down, how many they have held off, and whether they are holding this one. */
    private int biteAt, held;
    private boolean holding;
    private Prompts.Action lastSide = Prompts.Action.BACK;
    @Nullable private Vec3 heard;
    @Nullable private String formerName;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientSpeakTicks;
    public int clientFlinchAge = 1000;

    public Inkhound(EntityType<? extends Inkhound> type, Level level) {
        super(type, level);
        parts = new HoundPart[] {new HoundPart(this, 0.55f, 0.6f, 0.95, 0.95), new HoundPart(this, 0.7f, 1.1f, -0.62, 0.05)};
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        xpReward = 15;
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
    public HoundPart[] getParts() {
        return parts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 310).add(Attributes.ARMOR, 3).add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7).add(Attributes.SAFE_FALL_DISTANCE, 9);
    }

    public static boolean canSpawn(EntityType<Inkhound> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Inkhound.class, new AABB(pos).inflate(96)).size() < 2;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
        builder.define(SEVERED, (byte) 0);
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
        stateTicks = 0;
        coil = 0;
        if (state != State.POUNCE) dodged = null;
        if (state == State.STALK) patience = 100 + random.nextInt(120);
    }

    public boolean isSevered(int leg) {
        return (entityData.get(SEVERED) >> leg & 1) != 0;
    }

    public int legsLost() {
        return Integer.bitCount(entityData.get(SEVERED) & 15);
    }

    public void wasPlayer(String name) {
        formerName = name;
    }

    /** Used when a turned player gets up. */
    public void rise() {
        enter(State.SCREAM);
    }

    // ------------------------------------------------------------------ hunting

    /** Something made a sound. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        State s = state();
        if (s == State.MAUL || s == State.POUNCE || s == State.BITE || s == State.SCREAM || source == this) return;
        if (s == State.CHASE || s == State.STALK || s == State.STARE) {
            if (source == getTarget()) lostSight = 0;
            if (s != State.CHASE && loudness > 0.75f && source == getTarget()) patience -= 25;
            return;
        }
        heard = pos;
        if (s == State.ROAM) enter(State.SEARCH); else stateTicks = 0;
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.spared(p) && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Nullable
    private Player look() {
        Player best = null;
        double near = 34 * 34;
        for (Player p : level().players()) {
            double d = distanceToSqr(p);
            if (d >= near || !prey(p)) continue;
            Vec3 to = p.getEyePosition().subtract(getEyePosition()).normalize();
            boolean ahead = to.dot(getViewVector(1f)) > 0.1 || d < 36;
            double sight = p.isCrouching() ? 12 : 34; // staying low helps
            if (ahead && d < sight * sight && hasLineOfSight(p)) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    private boolean watchedBy(LivingEntity e) {
        Vec3 to = getEyePosition().subtract(e.getEyePosition());
        return to.lengthSqr() < 28 * 28 && to.normalize().dot(e.getViewVector(1f)) > 0.86 && e.hasLineOfSight(this);
    }

    /** Somebody it has killed, for as long as it is still busy with them. */
    @Nullable private Ending ending;

    private boolean busy() {
        if (ending == null) return false;
        getNavigation().stop();
        if (ending.age() == Ending.Kind.MAUL.length - 34) enter(State.ROAM); // it stands there with the leg
        if (!ending.over()) return true;
        ending = null;
        heard = null;
        enter(State.ROAM);
        return true;
    }

    /** The whole hunt, as one goal, so nothing else moves the hound. */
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
            if (pounceCooldown > 0) pounceCooldown--;
            if (biteCooldown > 0) biteCooldown--;
            LivingEntity target = getTarget();
            State s = state();
            boolean hunting = s.ordinal() >= State.STALK.ordinal() && s != State.SCREAM;
            if (hunting && (target == null || !prey(target) || distanceToSqr(target) > 60 * 60)) {
                release();
                setTarget(null);
                enter(State.ROAM);
                getNavigation().stop();
                return;
            }
            boolean kin = target instanceof Player p && Infection.get(p) >= Infection.KIN;
            switch (s) {
                case ROAM -> {
                    if (stateTicks % 5 == 0 && notice()) return;
                    if (getNavigation().isDone() && random.nextInt(110) == 0) {
                        Vec3 to = DefaultRandomPos.getPos(Inkhound.this, 16, 6);
                        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.55);
                    }
                }
                case SEARCH -> {
                    if (stateTicks % 5 == 0 && notice()) return;
                    if (heard != null && position().distanceToSqr(heard) > 6) go(heard, 0.85);
                    else if (stateTicks > 40 && random.nextInt(30) == 0) {
                        Vec3 to = DefaultRandomPos.getPos(Inkhound.this, 9, 4);
                        if (to != null) heard = to;
                    }
                    if (stateTicks > 500) enter(State.ROAM);
                }
                case STALK -> {
                    getLookControl().setLookAt(target, 30, 30);
                    double d = distanceTo(target);
                    // Follow just outside comfortable distance, in the dark.
                    double keep = kin ? 5 : 12;
                    if (d > keep + 2) go(target.position(), Pursuit.pace(Inkhound.this, target, d > 20 ? 6.4 : 5));
                    else getNavigation().stop();
                    if (kin) {
                        maybeSpeak(target);
                        return;
                    }
                    maybeSpeak(target);
                    if (stateTicks > 20 && watchedBy(target)) enter(State.STARE);
                    else if (d < 6 || stateTicks > patience) charge();
                    else if (!hasLineOfSight(target) && ++lostSight > 200) lose(target);
                    else if (hasLineOfSight(target)) lostSight = 0;
                }
                case STARE -> { // caught in the open: perfectly still, then not
                    getNavigation().stop();
                    getLookControl().setLookAt(target, 60, 60);
                    if (stateTicks > 45 + (getId() * 7 % 40) || distanceTo(target) < 7) charge();
                    else if (stateTicks > 12 && !watchedBy(target)) enter(State.STALK);
                }
                case SCREAM -> {
                    getNavigation().stop();
                    if (target != null) getLookControl().setLookAt(target, 60, 60);
                    if (stateTicks == 7) playSound(ModSounds.SCREAM.get(), 2.6f, 0.95f + random.nextFloat() * 0.1f);
                    if (stateTicks > 32) enter(target != null && prey(target) ? State.CHASE : State.ROAM);
                }
                case CHASE -> chase(target, kin);
                case BITE -> {
                    getNavigation().stop();
                    if (stateTicks <= 5) Pursuit.press(Inkhound.this, target, 0.5);
                    getLookControl().setLookAt(target, 60, 60);
                    faceTarget(target, 25);
                    if (stateTicks == 4 && reach(target) < 1.7) {
                        playSound(ModSounds.BITE.get(), 1.2f, 0.9f + random.nextFloat() * 0.2f);
                        wound(target, sparing(target, (float) getAttributeValue(Attributes.ATTACK_DAMAGE)), 0.07f);
                        if (target.isAlive() && target.getHealth() <= target.getMaxHealth() * 0.35f && !target.isPassenger()) {
                            pin(target);
                            return;
                        }
                    }
                    if (stateTicks > 13) {
                        biteCooldown = 9;
                        enter(State.CHASE);
                    }
                }
                case POUNCE -> pounce(target);
                case MAUL -> maul(target);
            }
        }

        private boolean notice() {
            Player p = look();
            if (p == null) return false;
            setTarget(p);
            lostSight = 0;
            enter(State.STALK);
            return true;
        }

        private void charge() {
            lostSight = 0;
            enter(State.SCREAM);
        }

        private void lose(LivingEntity target) {
            heard = target.position();
            setTarget(null);
            enter(State.SEARCH);
        }

        private void chase(LivingEntity target, boolean kin) {
            if (kin) {
                enter(State.STALK);
                return;
            }
            double d = reach(target);
            getLookControl().setLookAt(target, 60, 60);
            if (dazed > 0) {
                getNavigation().stop();
                if (--dazed % 11 == 6) level().broadcastEntityEvent(Inkhound.this, EVENT_FLINCH);
                return;
            }
            if (coil > 0) { // it goes low and quite still first
                getNavigation().stop();
                faceTarget(target, 30);
                if (d > 2.6) Pursuit.press(Inkhound.this, target, 2.2);
                if (--coil == 0) enter(State.POUNCE);
                return;
            }
            boolean sees = hasLineOfSight(target);
            lostSight = sees ? 0 : lostSight + 1;
            if (lostSight > 260) {
                lose(target);
                return;
            }
            go(Pursuit.cutOff(Inkhound.this, target, 7.7), Pursuit.pace(Inkhound.this, target, 7.7) * (1 - 0.2 * legsLost()));
            if (stateTicks % 26 == 0) playSound(ModSounds.GROWL.get(), 1.3f, 1.1f + random.nextFloat() * 0.15f);
            if (d < 1.5 && biteCooldown == 0) enter(State.BITE);
            else if (sees && onGround() && pounceCooldown == 0 && legsLost() < 2 && d > 2.6 && d < 6.5 && Math.abs(target.getY() - getY()) < 2.5 && !Prompts.frozen(target)) coil(target);
        }

        private void coil(LivingEntity target) {
            int time = Prompts.window(target, 18);
            coil = Math.max(4, time - 10); // the leap itself takes the rest
            dodged = null;
            if (!Prompts.free(target)) return;
            Vec3 left = Vec3.directionFromRotation(0, target.getYRot() - 90);
            boolean roomLeft = room(target, left), roomRight = room(target, left.scale(-1));
            boolean goLeft = roomLeft == roomRight ? random.nextBoolean() : roomLeft;
            Vec3 wish = goLeft ? left : left.scale(-1); // from how they stood when it began: they may turn round looking
            Prompts.press(target, Inkhound.this, goLeft ? Prompts.Action.LEFT : Prompts.Action.RIGHT, time, false, "dodge", ok -> {
                if (!ok || state() != State.POUNCE && coil == 0) return;
                dodged = target.position();
                Vec3 line = target.position().subtract(position()).multiply(1, 0, 1).normalize(), side = new Vec3(-line.z, 0, line.x);
                if (side.dot(wish) < 0) side = side.scale(-1);
                target.setDeltaMovement(side.x * 0.8, 0.2, side.z * 0.8);
                target.hurtMarked = true;
            });
        }

        private boolean room(LivingEntity target, Vec3 way) {
            return level().noCollision(target, target.getBoundingBox().expandTowards(way.scale(1.6)).move(0, 0.6, 0));
        }

        private void pounce(LivingEntity target) {
            if (stateTicks < 5) {
                getNavigation().stop();
                faceTarget(target, 40);
                Pursuit.press(Inkhound.this, target, 2.2);
            } else if (stateTicks == 5) {
                Vec3 to = (dodged != null ? dodged : Pursuit.ahead(target, 9)).subtract(position());
                double flat = Math.min(to.horizontalDistance(), 7.5);
                Vec3 dir = new Vec3(to.x, 0, to.z).normalize();
                setDeltaMovement(dir.x * (0.35 + flat * 0.13), 0.40 + Math.max(0, to.y) * 0.12, dir.z * (0.35 + flat * 0.13));
                hasImpulse = true;
                playSound(ModSounds.GROWL.get(), 1.8f, 1.35f);
            } else {
                if (dodged == null && reach(target) < 1.05 && getBoundingBox().inflate(0.6).intersects(target.getBoundingBox())) {
                    Prompts.miss(Inkhound.this);
                    pounceCooldown = 110;
                    boolean landed = wound(target, sparing(target, 3f), 0.08f); // not on a shield, whichever mod it is from
                    if (landed && target.isAlive() && !target.isPassenger()) pin(target);
                    else enter(State.CHASE);
                    return;
                }
                if (stateTicks > 8 && onGround() || stateTicks > 34) {
                    Prompts.cancel(Inkhound.this);
                    pounceCooldown = 70;
                    if (dodged != null) { // it was sure of that one
                        pounceCooldown = 130;
                        dazed = 26;
                        level().broadcastEntityEvent(Inkhound.this, EVENT_FLINCH);
                    }
                    enter(State.CHASE);
                }
            }
        }

        /** On top of the player. It lets go if it is hurt enough. */
        private void maul(LivingEntity target) {
            getNavigation().stop();
            if (gripDamage <= 0 || distanceToSqr(target) > 16 || stateTicks > 260) {
                thrownOff(target, 0.55);
                return;
            }
            Vec3 dir = target.position().subtract(position()).multiply(1, 0, 1);
            dir = dir.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : dir.normalize();
            Vec3 at = target.position().subtract(dir.scale(1.8));
            setDeltaMovement(at.x - getX(), getDeltaMovement().y, at.z - getZ());
            float yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90f;
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            if (stateTicks == biteAt) {
                if (holding) playSound(ModSounds.BITE.get(), 0.9f, 1.25f + random.nextFloat() * 0.1f); // on nothing
                else {
                    Prompts.miss(Inkhound.this);
                    held = Math.max(0, held - 1);
                    playSound(ModSounds.BITE.get(), 1.6f, 0.8f + random.nextFloat() * 0.2f);
                    wound(target, 3.5f, 0.05f);
                    if (com.halcyon.hunt.Down.is(target)) { // as good as dead, and there is another one
                        release();
                        setTarget(null);
                        enter(State.ROAM);
                        return;
                    }
                    if (!target.isAlive()) {
                        release();
                        if ((ending = Ending.begin(Ending.Kind.MAUL, Inkhound.this, target)) != null) setTarget(null);
                        return;
                    }
                }
                holding = false;
            }
            if (stateTicks == biteAt + 2) brace(target);
        }
    }

    /** The jaws come down on one side or another, and have to be pushed the right way. After enough of those there is room for a kick. */
    private void brace(LivingEntity target) {
        boolean kick = held >= HOLDS_TO_KICK;
        int need = Prompts.window(target, kick ? 24 : 14);
        biteAt = MAUL_SNAP;
        while (biteAt < stateTicks + need + 1) biteAt += MAUL_LOOP;
        int time = Math.min(need + 5, biteAt - stateTicks - 1);
        if (kick) {
            Prompts.timing(target, this, Prompts.Action.ATTACK, time, 0.55f, 0.82f, "kick", ok -> {
                if (!ok || state() != State.MAUL || getTarget() != target) return;
                thrownOff(target, 0.9);
                dazed = 40;
                target.playSound(ModSounds.PROMPT_KICK.get(), 1.2f, 0.95f + random.nextFloat() * 0.1f);
                hurt(target instanceof Player p ? damageSources().playerAttack(p) : damageSources().mobAttack(target), 8);
            });
            return;
        }
        Prompts.Action side;
        do side = Prompts.Action.values()[random.nextInt(4)]; while (side == lastSide); // left, right, forward or back
        lastSide = side;
        Prompts.press(target, this, side, time, true, "jaws", ok -> {
            if (!ok || state() != State.MAUL) return;
            holding = true;
            held++;
        });
    }

    private void thrownOff(LivingEntity target, double force) {
        release();
        pounceCooldown = 120;
        biteCooldown = 25;
        Vec3 away = position().subtract(target.position()).multiply(1, 0, 1).normalize();
        setDeltaMovement(away.x * force, 0.3, away.z * force);
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        enter(State.CHASE);
    }

    /** Distance from the hound's shoulders to the edge of its target. */
    private double reach(LivingEntity target) {
        Vec3 front = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(0.7));
        double flat = Math.max(0, target.position().subtract(front).horizontalDistance() - target.getBbWidth() / 2);
        double up = Math.max(0, Math.abs(target.getY() - getY()) - 1.2);
        return Math.hypot(flat, up);
    }

    private void faceTarget(LivingEntity target, float max) {
        float yaw = (float) (Mth.atan2(target.getZ() - getZ(), target.getX() - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
    }

    /** It finishes people on the ground, where it can take its time. */
    private static float sparing(LivingEntity target, float damage) {
        return target.isPassenger() ? damage : Math.max(0.01f, Math.min(damage, target.getHealth() + target.getAbsorptionAmount() - 1));
    }

    /** False if something stopped it. */
    private boolean wound(LivingEntity target, float damage, float infection) {
        boolean blocked = target instanceof Player p && p.isBlocking();
        DamageSource source = state() == State.MAUL
                ? new DamageSource(level().registryAccess().holderOrThrow(Infection.MAULED), this) : damageSources().mobAttack(this);
        target.invulnerableTime = 0;
        float before = target instanceof Player p ? Infection.vigour(p) : 0;
        if (!target.hurt(source, damage) || blocked) return false;
        // While pinned the camera is inside all this, so there is far less of it.
        boolean close = state() == State.MAUL;
        if (target instanceof ServerPlayer player) {
            Infection.bite(player, infection, before);
            PacketDistributor.sendToPlayer(player, new GorePayload(state() == State.MAUL ? 0.28f : 0.35f));
        }
        return true;
    }

    private void pin(LivingEntity target) {
        gripDamage = 14;
        held = 0;
        holding = false;
        enter(State.MAUL);
        if (target instanceof ServerPlayer player) {
            player.stopSleeping();
            player.setForcedPose(Pose.SWIMMING);
            PacketDistributor.sendToPlayer(player, new PinPayload(getId()));
        }
        brace(target);
    }

    private void release() {
        Prompts.cancel(this);
        if (state() == State.MAUL && getTarget() instanceof ServerPlayer player) {
            player.setForcedPose(null);
            PacketDistributor.sendToPlayer(player, new PinPayload(-1));
        }
    }

    private void maybeSpeak(LivingEntity target) {
        if (--speakCooldown > 0 || distanceToSqr(target) > 26 * 26) return;
        speakCooldown = 260 + random.nextInt(420);
        playSound(ModSounds.SPEAK.get(), 1.7f, 0.94f + random.nextFloat() * 0.1f);
        level().broadcastEntityEvent(this, EVENT_SPEAK);
    }

    // ------------------------------------------------------------------ being shot

    /** Called for every bullet that lands, before its damage is dealt. */
    public void shot(BodyZone zone, float damage, Vec3 dir) {
        if (!(level() instanceof ServerLevel server) || !isAlive()) return;
        Vec3 at = zone.center(this);
        int leg = zone.limb();
        if (leg >= 0 && !isSevered(leg)) {
            legDamage[leg] += damage;
            if (legDamage[leg] >= LEG_HEALTH && legsLost() < 3) sever(server, leg, at);
        }
        if (zone == BodyZone.HEAD || damage > 9) stagger();
    }

    public void sever(ServerLevel server, int leg, Vec3 at) {
        entityData.set(SEVERED, (byte) (entityData.get(SEVERED) | 1 << leg));
        playSound(ModSounds.SEVER.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
        Blood.hit(this, at, new Vec3(0, 0.6, 0), 16, Blood.Style.BURST);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), at.x, at.y, at.z, 10, 0.1, 0.1, 0.1, 0.25);
        gripDamage = 0;
        flinchCooldown = 0;
        stagger();
    }

    private void stagger() {
        if (flinchCooldown > 0) return;
        flinchCooldown = 22;
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        if (state() == State.CHASE) setDeltaMovement(getDeltaMovement().multiply(0.2, 1, 0.2));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide) return hit;
        gripDamage -= Math.round(amount);
        State s = state();
        if (source.getEntity() instanceof LivingEntity by && prey(by) && (s == State.ROAM || s == State.SEARCH || s == State.STALK || s == State.STARE)) {
            setTarget(by);
            lostSight = 0;
            enter(getHealth() < getMaxHealth() * 0.5f ? State.CHASE : State.SCREAM);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        release();
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) release();
        super.remove(reason);
    }

    /** The body stays for a while before the lacquer takes it back. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 160 && !level().isClientSide && !isRemoved()) {
            Blood.burst((ServerLevel) level(), position().add(0, 0.25, 0), new Vec3(0, 0.3, 0), 8, Blood.Kind.LACQUER);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        for (HoundPart part : parts) {
            Vec3 old = part.position();
            Vec3 p = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(part.forward)).add(0, part.up, 0);
            part.setPos(p);
            part.xo = part.xOld = old.x;
            part.yo = part.yOld = old.y;
            part.zo = part.zOld = old.z;
        }
        if (level().isClientSide) {
            clientFlinchAge++;
            if (clientSpeakTicks > 0) clientSpeakTicks--;
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else if (id == EVENT_SPEAK) clientSpeakTicks = 46;
        else super.handleEntityEvent(id);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.3, 0.8, 1.3);
    }

    @Override
    public int getMaxHeadYRot() {
        return 65;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        boolean fast = state() == State.CHASE;
        playSound(ModSounds.STEP.get(), fast ? 0.9f : 0.16f, fast ? 0.8f + random.nextFloat() * 0.1f : 1.1f + random.nextFloat() * 0.2f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        State s = state();
        return s == State.STARE || s == State.STALK && random.nextInt(3) != 0 ? null : ModSounds.GROWL.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 170;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEATH.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Severed", entityData.get(SEVERED));
        if (formerName != null) tag.putString("FormerName", formerName);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SEVERED, tag.getByte("Severed"));
        if (tag.contains("FormerName")) formerName = tag.getString("FormerName");
    }
}
