package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.PinPayload;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * A heavy, half-clear mass with people still in it. It is slow and it does not stop: it lies flat until
 * someone comes near, runs under closed doors, and closes over whoever it reaches. Bullets sink into
 * the clear part; only the remains inside can really be hurt.
 */
public class Seeper extends Monster {
    public enum State { POOL, RISE, ROAM, SEARCH, PURSUE, ENGULF, HOLD, SLAM, SEEP }

    public static final ResourceKey<DamageType> DISSOLVED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("dissolved"));
    public static final byte EVENT_FLINCH = 71;
    public static final byte EVENT_SPEAK = 72;
    /** How much of a bullet is left after it has gone into the gel and missed everything. */
    private static final float GEL = 0.2f;
    private static final float GRIP = 34;
    private static final int RISE_TICKS = 24, ENGULF_REACH = 12, SLAM_LANDS = 19, SEEP_FLAT = 14, SEEP_END = 40;
    private static final DustParticleOptions SLIME = new DustParticleOptions(new Vector3f(0.10f, 0.24f, 0.32f), 0.8f);
    private static final DustParticleOptions CLOT = new DustParticleOptions(new Vector3f(0.20f, 0.01f, 0.01f), 0.8f);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Seeper.class, EntityDataSerializers.INT);

    private final SeeperPart[] parts;
    private int stateTicks, quiet, lostSight, engulfCooldown, slamCooldown, flinchCooldown;
    private int speakCooldown = 160;
    private float grip;
    private boolean reached, reaching;
    /** Those who jumped over the wave that is coming. */
    private final Set<LivingEntity> clear = new HashSet<>();
    private int breath;
    @Nullable private Vec3 heard;
    private Vec3 seepFrom = Vec3.ZERO, seepTo = Vec3.ZERO;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientSpeakTicks;
    public int clientFlinchAge = 1000;

    public Seeper(EntityType<? extends Seeper> type, Level level) {
        super(type, level);
        parts = new SeeperPart[] {new SeeperPart(this)};
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        xpReward = 25;
        setPathfindingMalus(PathType.WATER, 0f);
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
    public SeeperPart[] getParts() {
        return parts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 265).add(Attributes.MOVEMENT_SPEED, 0.17).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 64);
    }

    /** Only down below, and never more than one near another. */
    public static boolean canSpawn(EntityType<Seeper> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return pos.getY() < 40 && Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Seeper.class, new AABB(pos).inflate(96)).isEmpty();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) enter(State.POOL);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Hunt());
    }

    /** Closed doors do not count. */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                nodeEvaluator = new WalkNodeEvaluator() {
                    @Override
                    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
                        PathType type = super.getPathType(context, x, y, z);
                        return type == PathType.DOOR_WOOD_CLOSED || type == PathType.DOOR_IRON_CLOSED ? PathType.DOOR_OPEN : type;
                    }
                };
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator, maxVisitedNodes);
            }
        };
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
        quiet = 0;
        if (state != State.SEEP) noPhysics = false;
    }

    /** Lying on the floor as a pool, or on its way there. */
    public boolean isFlat() {
        State s = state();
        return s == State.POOL || s == State.SEEP;
    }

    // ------------------------------------------------------------------ hunting

    /** Something made a sound. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (source == this) return;
        switch (state()) {
            case POOL -> {
                if (loudness < 0.35f) return;
                heard = pos;
                enter(State.RISE);
            }
            case ROAM, SEARCH -> {
                heard = pos;
                enter(State.SEARCH);
            }
            case PURSUE -> {
                if (source == getTarget()) lostSight = 0;
            }
            default -> {}
        }
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.immune(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** It has no eyes to speak of. It feels what is close, whichever way it is turned. */
    @Nullable
    private Player feel(double range) {
        Player best = null;
        double near = range * range;
        for (Player p : level().players()) {
            double d = distanceToSqr(p) * (p.isCrouching() ? 2.5 : 1);
            if (d < near && prey(p) && hasLineOfSight(p)) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** Somebody it has killed, for as long as it is still busy with them. */
    @Nullable private Ending ending;

    private boolean busy() {
        if (ending == null) return false;
        getNavigation().stop();
        if (stateTicks % 45 == 5) playSound(ModSounds.SEEPER_GURGLE.get(), 1.3f, 0.8f + random.nextFloat() * 0.1f);
        if (!ending.over()) return true;
        ending = null;
        engulfCooldown = 60;
        enter(State.ROAM);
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
            if (engulfCooldown > 0) engulfCooldown--;
            if (slamCooldown > 0) slamCooldown--;
            LivingEntity target = getTarget();
            State s = state();
            if (target != null && (!prey(target) || distanceToSqr(target) > 56 * 56)) {
                letGo(target);
                setTarget(null);
                target = null;
            }
            if (target == null && (s == State.PURSUE || s == State.ENGULF || s == State.HOLD || s == State.SLAM)) {
                getNavigation().stop();
                enter(State.ROAM);
                return;
            }
            switch (s) {
                case POOL -> {
                    getNavigation().stop();
                    if (stateTicks % 5 == 0) {
                        Player p = feel(6.5);
                        if (p != null) {
                            setTarget(p);
                            enter(State.RISE);
                        }
                    }
                }
                case RISE -> {
                    getNavigation().stop();
                    if (stateTicks == 1) playSound(ModSounds.SEEPER_RISE.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
                    if (target != null) faceTarget(target, 12);
                    if (stateTicks > RISE_TICKS) enter(target != null ? State.PURSUE : State.SEARCH);
                }
                case ROAM -> {
                    if (notice() || seep()) return;
                    if (getNavigation().isDone()) {
                        if (++quiet > 500) {
                            enter(State.POOL);
                            playSound(ModSounds.SEEPER_SEEP.get(), 0.7f, 0.8f);
                        } else if (random.nextInt(90) == 0) {
                            Vec3 to = DefaultRandomPos.getPos(Seeper.this, 12, 5);
                            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.7);
                        }
                    }
                }
                case SEARCH -> {
                    if (notice() || seep()) return;
                    if (heard != null && position().distanceToSqr(heard) > 5) go(heard, 0.9);
                    else if (stateTicks > 60 && random.nextInt(40) == 0) heard = DefaultRandomPos.getPos(Seeper.this, 8, 4);
                    if (stateTicks > 700) enter(State.ROAM);
                }
                case PURSUE -> pursue(target);
                case ENGULF -> engulf(target);
                case HOLD -> hold(target);
                case SLAM -> slam(target);
                case SEEP -> seeping();
            }
        }

        private boolean notice() {
            if (stateTicks % 5 != 0) return false;
            Player p = feel(18);
            if (p == null) return false;
            setTarget(p);
            lostSight = 0;
            enter(State.PURSUE);
            return true;
        }

        private void pursue(LivingEntity target) {
            getLookControl().setLookAt(target, 20, 30);
            if (seep()) return;
            boolean sees = hasLineOfSight(target);
            lostSight = sees ? 0 : lostSight + 1;
            if (lostSight > 500) {
                heard = target.position();
                setTarget(null);
                enter(State.SEARCH);
                return;
            }
            go(Pursuit.cutOff(Seeper.this, target, Pursuit.HEAVY), Pursuit.pace(Seeper.this, target, Pursuit.HEAVY));
            maybeSpeak(target);
            double d = gap(target);
            boolean level = Math.abs(target.getY() - getY()) < 1.6;
            if (!sees || !level) return;
            if (d < 1.9 && engulfCooldown == 0 && !target.isPassenger()) {
                enter(State.ENGULF);
                playSound(ModSounds.SEEPER_ENGULF.get(), 1.7f, 0.95f + random.nextFloat() * 0.1f);
            } else if (d > (engulfCooldown > 30 ? 0.0 : 1.6) && d < 4.2 && slamCooldown == 0 && onGround()) enter(State.SLAM);
        }

        /** Opens, then falls forward over whoever is standing there. */
        private void engulf(LivingEntity target) {
            getNavigation().stop();
            if (stateTicks < ENGULF_REACH + 7) Pursuit.press(Seeper.this, target, 0.4);
            if (stateTicks < ENGULF_REACH) {
                faceTarget(target, 14);
                return;
            }
            if (stateTicks == ENGULF_REACH) {
                Vec3 to = Pursuit.ahead(target, 4).subtract(position()).multiply(1, 0, 1);
                setDeltaMovement(to.normalize().scale(Math.min(0.72, 0.18 + to.length() * 0.2)).add(0, getDeltaMovement().y, 0));
                hasImpulse = true;
            }
            if (stateTicks <= ENGULF_REACH + 6 && gap(target) < 0.75 && Math.abs(target.getY() - getY()) < 1.4 && ahead(target)) {
                take(target);
                return;
            }
            if (stateTicks > 28) {
                engulfCooldown = 26;
                enter(State.PURSUE);
            }
        }

        /** Somebody is inside. It drowns them and takes them apart at the same time. */
        private void hold(LivingEntity target) {
            getNavigation().stop();
            if (grip <= 0 || distanceToSqr(target) > 9 || target.isPassenger()) {
                spit(target);
                return;
            }
            if (!reached && grip <= GRIP / 2) reach(target);
            Vec3 at = target.position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(1.0));
            setDeltaMovement(Mth.clamp(at.x - getX(), -0.5, 0.5), getDeltaMovement().y, Mth.clamp(at.z - getZ(), -0.5, 0.5));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            if (!reaching) breath = Math.max(0, breath - 4);
            target.setAirSupply(breath);
            boolean drowning = breath == 0;
            if (stateTicks % (drowning ? 10 : 20) == 0) {
                DamageSource source = InnerHarm.of(DISSOLVED, Seeper.this);
                target.invulnerableTime = 0;
                target.hurt(source, drowning ? 3f : 1.5f);
                if (target instanceof ServerPlayer player) Infection.add(player, 0.012f);
                if (level() instanceof ServerLevel server) server.sendParticles(CLOT, target.getX(), target.getY(0.25), target.getZ(), 2, 0.25, 0.4, 0.25, 0.01);
                if (!target.isAlive()) {
                    letGo(target);
                    heal(44);
                    setTarget(null);
                    if ((ending = Ending.begin(Ending.Kind.MELT, Seeper.this, target)) == null) enter(State.ROAM);
                    return;
                }
            }
            if (stateTicks % 45 == 5) playSound(ModSounds.SEEPER_GURGLE.get(), 1.3f, 0.8f + random.nextFloat() * 0.1f);
        }

        private void slam(LivingEntity target) {
            getNavigation().stop();
            if (stateTicks == 1) clear.clear();
            for (Player p : level().players()) // as late as they can still answer
                if (stateTicks == Math.max(1, SLAM_LANDS - 1 - Prompts.window(p, 18)) && prey(p) && gap(p) < 5.5 && hasLineOfSight(p) && Prompts.free(p))
                    Prompts.timing(p, Seeper.this, Prompts.Action.JUMP, SLAM_LANDS - stateTicks, 0.42f, 0.86f, "wave", ok -> {
                        if (ok) clear.add(p);
                    });
            if (stateTicks == 2) playSound(ModSounds.SEEPER_RISE.get(), 1.4f, 1.15f);
            if (stateTicks < SLAM_LANDS - 1) Pursuit.press(Seeper.this, target, 1.2);
            if (stateTicks < SLAM_LANDS - 5) faceTarget(target, 10);
            if (stateTicks == SLAM_LANDS) wave();
            if (stateTicks > 34) {
                slamCooldown = 150 + random.nextInt(60);
                enter(State.PURSUE);
            }
        }

        private void seeping() {
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            if (stateTicks == 1) playSound(ModSounds.SEEPER_SEEP.get(), 1.3f, 0.95f + random.nextFloat() * 0.1f);
            if (stateTicks >= SEEP_FLAT) {
                noPhysics = true;
                float t = Mth.clamp((stateTicks - SEEP_FLAT) / (float) (SEEP_END - SEEP_FLAT), 0, 1);
                Vec3 p = seepFrom.lerp(seepTo, t * t * (3 - 2 * t));
                setPos(p.x, p.y, p.z);
            }
            if (stateTicks >= SEEP_END) enter(getTarget() != null ? State.PURSUE : State.SEARCH);
        }

        /** If the way on is through a closed door, lie down and run under it. */
        private boolean seep() {
            Path path = getNavigation().getPath();
            if (path == null || path.isDone() || !onGround()) return false;
            for (int i = path.getNextNodeIndex(); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) {
                BlockPos pos = path.getNodePos(i);
                BlockState door = level().getBlockState(pos);
                if (!(door.getBlock() instanceof DoorBlock) || door.getValue(DoorBlock.OPEN)) continue;
                Vec3 middle = Vec3.atBottomCenterOf(pos);
                if (middle.subtract(position()).horizontalDistance() > 1.5 || Math.abs(middle.y - getY()) > 0.6) continue;
                Direction.Axis axis = door.getValue(DoorBlock.FACING).getAxis();
                double side = axis == Direction.Axis.X ? middle.x - getX() : middle.z - getZ();
                Direction on = Direction.fromAxisAndDirection(axis, side >= 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
                Vec3 to = middle.add(on.getStepX() * 1.05, 0, on.getStepZ() * 1.05);
                if (!level().noBlockCollision(Seeper.this, getDimensions(getPose()).makeBoundingBox(to).deflate(0.02))) continue;
                seepFrom = position();
                seepTo = to;
                getNavigation().stop();
                enter(State.SEEP);
                return true;
            }
            return false;
        }
    }

    /** Empty space between the front of it and its target. */
    private double gap(LivingEntity target) {
        return Math.max(0, target.position().subtract(position()).horizontalDistance() - target.getBbWidth() / 2 - 0.75);
    }

    private boolean ahead(LivingEntity target) {
        Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
        return to.lengthSqr() < 0.3 || to.normalize().dot(Vec3.directionFromRotation(0, getYRot())) > 0.35;
    }

    private void faceTarget(LivingEntity target, float max) {
        float yaw = (float) (Mth.atan2(target.getZ() - getZ(), target.getX() - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
    }

    private void take(LivingEntity target) {
        grip = GRIP;
        reached = reaching = false;
        breath = target.getMaxAirSupply();
        enter(State.HOLD);
        if (target instanceof ServerPlayer player) {
            player.stopSleeping();
            player.stopUsingItem();
            PacketDistributor.sendToPlayer(player, new PinPayload(getId()));
        }
        struggle(target);
    }

    private void struggle(LivingEntity target) {
        Prompts.mash(target, this, Prompts.Action.JUMP, "loose", () -> 1 - grip / GRIP, () -> grip -= 1.9f);
    }

    /** Half way out there is one chance to reach the air, with time enough to stop pressing the other key. Missing it costs breath, and it closes again. */
    private void reach(LivingEntity target) {
        reached = reaching = true;
        Prompts.press(target, this, Prompts.Action.FORWARD, Prompts.unhurried(target, 30), false, "air", ok -> {
            reaching = false;
            if (state() != State.HOLD || getTarget() != target) return;
            if (ok) {
                grip = 0;
                return;
            }
            grip = Math.min(GRIP, grip + 5);
            breath = Math.max(0, breath - 20);
            playSound(ModSounds.SEEPER_GURGLE.get(), 1.4f, 0.7f);
            struggle(target);
        });
    }

    private void letGo(LivingEntity target) {
        Prompts.cancel(this);
        if (state() == State.HOLD && target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new PinPayload(-1));
    }

    private void spit(LivingEntity target) {
        letGo(target);
        engulfCooldown = 90;
        slamCooldown = Math.max(slamCooldown, 50);
        Vec3 dir = Vec3.directionFromRotation(0, getYRot());
        target.setDeltaMovement(dir.x * 0.75, 0.32, dir.z * 0.75);
        target.hurtMarked = true;
        playSound(ModSounds.SEEPER_HURT.get(), 1.6f, 0.75f);
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        splash(14, 0.5);
        enter(State.PURSUE);
    }

    private void wave() {
        Prompts.miss(this);
        playSound(ModSounds.SEEPER_SLAM.get(), 2.2f, 0.95f + random.nextFloat() * 0.1f);
        if (level() instanceof ServerLevel server) {
            Vec3 at = position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.6));
            for (int i = 0; i < 64; i++) {
                double a = i * Math.PI / 32, c = Math.cos(a), s = Math.sin(a);
                server.sendParticles(SLIME, at.x + c * 0.9, at.y + 0.15, at.z + s * 0.9, 0, c, 0.12, s, 1.0);
                server.sendParticles(ParticleTypes.SPLASH, at.x + c * (1 + i % 4), at.y + 0.1, at.z + s * (1 + i % 4), 3, 0.2, 0.05, 0.2, 0.1);
            }
        }
        List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.6, 1.2, 4.6));
        for (LivingEntity e : near) {
            double d = gap(e);
            // The wave runs along the floor, so a well timed jump clears it.
            if (e == this || e instanceof Seeper || clear.contains(e) || d > 4.2 || !e.onGround() || !hasLineOfSight(e)) continue;
            float damage = (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * (1 - d / 8));
            if (e instanceof Player) damage = Math.max(0.01f, Math.min(damage, e.getHealth() + e.getAbsorptionAmount() - 1)); // it wants them whole
            if (!e.hurt(damageSources().mobAttack(this), damage)) continue;
            Vec3 away = e.position().subtract(position()).multiply(1, 0, 1).normalize();
            e.setDeltaMovement(away.x * 0.65, 0.38, away.z * 0.65);
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, false, true), this);
        }
    }

    private void splash(int count, double wide) {
        if (level() instanceof ServerLevel server) server.sendParticles(SLIME, getX(), getY() + 0.8, getZ(), count, wide, 0.45, wide, 0.1);
    }

    private void maybeSpeak(LivingEntity target) {
        if (--speakCooldown > 0 || distanceToSqr(target) > 22 * 22) return;
        speakCooldown = 300 + random.nextInt(400);
        playSound(ModSounds.SPEAK.get(), 1.3f, 0.72f + random.nextFloat() * 0.08f);
        level().broadcastEntityEvent(this, EVENT_SPEAK);
    }

    // ------------------------------------------------------------------ being hurt

    /** Points along what is left of the people inside: head, chest, hips, and the other skull. */
    private static final Vec3[] REMAINS = {new Vec3(0, 1.50, 0.28), new Vec3(0, 1.32, 0.18), new Vec3(0, 1.12, 0.10), new Vec3(0, 0.92, 0.05), new Vec3(0.32, 0.60, -0.28)};

    public Vec3 heart() {
        return position().add((isFlat() ? new Vec3(0, 0.1, 0) : REMAINS[2]).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    /** Called for every bullet before its damage is dealt. Returns how much of it counts. */
    public float shot(Vec3 from, Vec3 dir, @Nullable Entity by) {
        boolean inside = state() == State.HOLD && by != null && by == getTarget();
        boolean cored = inside;
        Vec3 hit = heart();
        if (!cored && !isFlat()) for (Vec3 r : REMAINS) {
            Vec3 at = position().add(r.yRot(-yBodyRot * Mth.DEG_TO_RAD)), p = at.subtract(from);
            if (p.subtract(dir.scale(p.dot(dir))).lengthSqr() < 0.17 * 0.17) {
                cored = true;
                hit = at;
                break;
            }
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(SLIME, hit.x - dir.x * 0.5, hit.y - dir.y * 0.5, hit.z - dir.z * 0.5, 8, 0.12, 0.12, 0.12, 0.12);
        }
        Blood.aim(this, hit, from, dir, cored ? 1 : 0); // only the people in it have any
        return cored ? 1f : GEL;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)) amount *= 1.5f; // it boils
        else if (source.is(DamageTypeTags.IS_PROJECTILE) && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow) amount *= GEL;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide) return hit;
        grip -= amount * 0.8f;
        if (flinchCooldown == 0 && amount >= 4) {
            flinchCooldown = 24;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof LivingEntity by && prey(by) && getTarget() == null) {
            setTarget(by);
            lostSight = 0;
            if (state() == State.POOL) enter(State.RISE);
            else if (state() == State.ROAM || state() == State.SEARCH) enter(State.PURSUE);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (getTarget() != null) letGo(getTarget());
        noPhysics = false;
        super.die(source);
        splash(70, 0.8);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && getTarget() != null) letGo(getTarget());
        super.remove(reason);
    }

    /** It loses its shape first, then the people in it. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 110 && !level().isClientSide && !isRemoved()) {
            ((ServerLevel) level()).sendParticles(SLIME, getX(), getY() + 0.1, getZ(), 60, 0.9, 0.05, 0.9, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        for (SeeperPart part : parts) {
            Vec3 old = part.position();
            part.flat(isFlat());
            part.setPos(position());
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

    /** The body always follows the way it is facing, also while it is sliding backwards. */
    @Override
    protected float tickHeadTurn(float yaw, float step) {
        yBodyRot = Mth.approachDegrees(yBodyRot, getYRot(), 14);
        return step;
    }

    /** It decides for itself where it goes; nothing pushes it. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isPushedByFluid(FluidType type) {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(FluidType type) {
        return false;
    }

    @Override
    protected double getDefaultGravity() {
        return state() == State.SEEP ? 0 : super.getDefaultGravity();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.4, 0.7, 1.4);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        if (!isFlat()) playSound(ModSounds.SEEPER_MOVE.get(), 0.75f, 0.85f + random.nextFloat() * 0.2f);
    }

    @Override
    protected float nextStep() {
        return moveDist + 1.6f;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return state() == State.POOL && random.nextInt(4) != 0 ? null : ModSounds.SEEPER_GURGLE.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 140;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SEEPER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.SEEPER_DEATH.get();
    }
}
