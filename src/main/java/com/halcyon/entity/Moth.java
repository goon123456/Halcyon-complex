package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.compat.GasMask;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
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
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Soft, velvety and quiet. It comes to light, stands still while it is watched, and folds its wings around
 * whoever it reaches. It does no harm at all: it only leaves its dust in them, and that is enough.
 * When it is hurt it shakes itself and is gone, unless its wings are too torn to do it.
 */
public class Moth extends Monster {
    public enum State { ROOST, DROP, ROAM, SEARCH, GONE, STALK, STILL, VEIL, HUG, HOLD }

    /** Where a bullet lands. */
    public enum Zone { HEAD, BODY, WING }

    public static final byte EVENT_FLINCH = 73;
    /** With this much of its wings shot away it can no longer vanish. */
    public static final float TATTERED = 0.75f;
    private static final float HEIGHT = 2.0f;
    private static final float GRIP = 28;
    private static final int HUG_CLOSES = 13, HOLD_TICKS = 100, VEIL_TICKS = 20, GONE_TICKS = 110;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Moth.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> WINGS = SynchedEntityData.defineId(Moth.class, EntityDataSerializers.FLOAT);

    private final MothPart[] parts;
    private int stateTicks, lostSight, quiet, watched;
    private int hugCooldown, veilCooldown, flinchCooldown, speakCooldown = 200, flutter;
    private float grip, sting;
    @Nullable private Vec3 heard, hiding, cloud;
    private int cloudTicks;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000;

    public Moth(EntityType<? extends Moth> type, Level level) {
        super(type, level);
        parts = new MothPart[] {new MothPart(this)};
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
    public MothPart[] getParts() {
        return parts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 190).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.4).add(Attributes.SAFE_FALL_DISTANCE, 512);
    }

    public static boolean canSpawn(EntityType<Moth> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return level.getDifficulty() != Difficulty.PEACEFUL;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getLevel().getEntitiesOfClass(Moth.class, new AABB(pos).inflate(96)).isEmpty();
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
        if (tag.getBoolean("Roost")) enter(State.ROOST);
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
        setNoGravity(state == State.ROOST);
        stateTicks = 0;
        quiet = 0;
        watched = 0;
    }

    /** 0 whole, 1 nothing left but veins. */
    public float tornWings() {
        return entityData.get(WINGS);
    }

    /** The wings are out, so there is more of it to hit. */
    public boolean isSpread() {
        State s = state();
        return s == State.DROP || s == State.HUG || s == State.VEIL || s != State.ROOST && s != State.HOLD && getDeltaMovement().horizontalDistanceSqr() > 0.003;
    }

    // ------------------------------------------------------------------ hunting

    /** Something made a sound. It does not care much for sound, but it will come and see. */
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (source == this) return;
        switch (state()) {
            case ROOST -> {
                if (loudness > 0.55f) enter(State.DROP);
                heard = pos;
            }
            case ROAM, SEARCH -> {
                if (loudness < 0.25f) return;
                heard = pos;
                enter(State.SEARCH);
            }
            case STALK, STILL -> {
                if (source == getTarget()) lostSight = 0;
            }
            default -> {}
        }
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.immune(p) && Infection.get(p) < Infection.KIN
                && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    /** How brightly someone shows, 0 to 1: the light they stand in, or the light they carry. */
    private float glow(Player p) {
        int light = level().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition()));
        for (InteractionHand hand : InteractionHand.values())
            if (p.getItemInHand(hand).getItem() instanceof BlockItem item) light = Math.max(light, item.getBlock().defaultBlockState().getLightEmission());
        if (p.getData(com.halcyon.registry.ModAttachments.SHINING)) light = Math.max(light, 14);
        if (com.halcyon.item.FlareItem.burns(p.getMainHandItem(), level()) || com.halcyon.item.FlareItem.burns(p.getOffhandItem(), level())) light = 15;
        else if (light < 13 && Flare.lights(level(), p.position(), 7)) light = 13;
        return Math.min(light, 15) / 15f;
    }

    /** It sees light, not people. Someone in the dark has to be almost under it. */
    @Nullable
    private Player drawnTo(double dark, double bright) {
        Player best = null;
        double near = Double.MAX_VALUE;
        for (Player p : level().players()) {
            if (!prey(p)) continue;
            double range = Mth.lerp(glow(p), dark, bright) * (p.isCrouching() ? 0.7 : 1), d = distanceToSqr(p);
            if (d < range * range && d < near && hasLineOfSight(p)) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** A flare on the ground is brighter than anyone, unless they are almost within reach. */
    @Nullable
    private Flare lure(@Nullable LivingEntity instead, double range) {
        if (instead != null && gap(instead) < 5) return null;
        return Flare.nearest(this, range);
    }

    private boolean watchedBy(LivingEntity e) {
        Vec3 to = position().add(0, 1.2, 0).subtract(e.getEyePosition());
        return to.lengthSqr() < 32 * 32 && to.normalize().dot(e.getViewVector(1f)) > 0.80 && e.hasLineOfSight(this);
    }

    private boolean canVeil() {
        return veilCooldown == 0 && tornWings() < TATTERED;
    }

    /** Goes up to the ceiling above it, if there is one it can hang from. */
    private boolean hang() {
        BlockPos.MutableBlockPos at = blockPosition().mutable();
        for (int i = 0; i < 12; i++) {
            at.move(Direction.UP);
            BlockState block = level().getBlockState(at);
            if (block.getCollisionShape(level(), at).isEmpty()) continue;
            if (i < 3 || !block.isFaceSturdy(level(), at, Direction.DOWN)) return false;
            setPos(getX(), at.getY() - HEIGHT - 0.05, getZ());
            enter(State.ROOST);
            return true;
        }
        return false;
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
            speed *= 1 - 0.35 * tornWings();
            if (--repath <= 0 || getNavigation().isDone()) {
                repath = 7;
                getNavigation().moveTo(to.x, to.y, to.z, speed);
            } else getNavigation().setSpeedModifier(speed);
        }

        @Override
        public void tick() {
            stateTicks++;
            if (hugCooldown > 0) hugCooldown--;
            if (veilCooldown > 0) veilCooldown--;
            LivingEntity target = getTarget();
            State s = state();
            if (target != null && (!prey(target) || distanceToSqr(target) > 60 * 60)) {
                letGo(target);
                setTarget(null);
                target = null;
            }
            if (target == null && (s == State.STALK || s == State.STILL || s == State.HUG || s == State.HOLD)) {
                getNavigation().stop();
                enter(State.ROAM);
                return;
            }
            if (getNavigation().isInProgress() && s != State.GONE && --flutter <= 0) {
                flutter = 22;
                playSound(ModSounds.MOTH_FLUTTER.get(), 0.45f, 0.9f + random.nextFloat() * 0.2f);
            }
            switch (s) {
                case ROOST -> roost();
                case DROP -> {
                    getNavigation().stop();
                    if (stateTicks == 1) playSound(ModSounds.MOTH_FLUTTER.get(), 0.9f, 0.7f);
                    if (target != null) faceTarget(target, 16);
                    Vec3 v = getDeltaMovement();
                    setDeltaMovement(v.x * 0.8, Math.max(v.y, -0.34), v.z * 0.8);
                    if (stateTicks > 8 && onGround() || stateTicks > 90) enter(target != null ? State.STALK : State.SEARCH);
                }
                case ROAM -> {
                    if (notice()) return;
                    if (!getNavigation().isDone()) return;
                    if (++quiet > 300 && level().getNearestPlayer(Moth.this, 28) == null && hang()) return;
                    if (random.nextInt(70) == 0) {
                        Vec3 to = DefaultRandomPos.getPos(Moth.this, 14, 6);
                        if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.6);
                    }
                }
                case SEARCH -> {
                    if (notice()) return;
                    if (heard != null && position().distanceToSqr(heard) > 5) go(heard, 0.75);
                    else if (stateTicks > 50 && random.nextInt(50) == 0) heard = DefaultRandomPos.getPos(Moth.this, 9, 4);
                    if (stateTicks > 500) enter(State.ROAM);
                }
                case STALK -> stalk(target);
                case STILL -> still(target);
                case HUG -> hug(target);
                case HOLD -> hold(target);
                case VEIL -> veil();
                case GONE -> gone(target);
            }
        }

        private void roost() {
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            if (stateTicks % 10 != 0) return;
            BlockPos above = BlockPos.containing(getX(), getY() + HEIGHT + 0.3, getZ());
            if (level().getBlockState(above).getCollisionShape(level(), above).isEmpty()) {
                enter(State.DROP);
                return;
            }
            Player p = drawnTo(4, 9);
            Flare fire = lure(p, 12);
            if (fire != null) {
                heard = fire.position();
                enter(State.DROP);
                return;
            }
            if (p == null || p.position().subtract(position()).horizontalDistance() > 6) return;
            if (watchedBy(p)) return; // it waits until they look down again
            setTarget(p);
            enter(State.DROP);
        }

        private boolean notice() {
            if (stateTicks % 8 != 0) return false;
            Player p = drawnTo(7, 30);
            Flare fire = lure(p, 30);
            if (fire != null) {
                heard = fire.position();
                if (state() == State.SEARCH) return false;
                enter(State.SEARCH);
                return true;
            }
            if (p == null) return false;
            setTarget(p);
            lostSight = 0;
            enter(State.STALK);
            return true;
        }

        private void stalk(LivingEntity target) {
            getLookControl().setLookAt(target, 20, 30);
            boolean sees = hasLineOfSight(target);
            Flare fire = stateTicks % 10 == 5 ? lure(target, 24) : null;
            if (fire != null) {
                heard = fire.position();
                setTarget(null);
                enter(State.SEARCH);
                return;
            }
            lostSight = sees ? 0 : lostSight + 1;
            if (lostSight > 300) {
                heard = target.position();
                setTarget(null);
                enter(State.SEARCH);
                return;
            }
            maybeSpeak(target);
            double d = gap(target);
            boolean level = Math.abs(target.getY() - getY()) < 1.5;
            if (sees && level && d < 1.5 && hugCooldown == 0 && !target.isPassenger()) {
                enter(State.HUG);
                playSound(ModSounds.MOTH_HUG.get(), 1.1f, 0.95f + random.nextFloat() * 0.1f);
                return;
            }
            if (sees && d > 4 && stateTicks > 15 && tornWings() < TATTERED && watchedBy(target)) {
                getNavigation().stop();
                enter(State.STILL);
                return;
            }
            if (hugCooldown > 0 && d < 6) getNavigation().stop(); // not yet
            else go(Pursuit.cutOff(Moth.this, target, 5.4), Pursuit.pace(Moth.this, target, 5.4));
        }

        /** Being looked at. It stands with its wings closed and waits, and if that takes too long it leaves. */
        private void still(LivingEntity target) {
            getNavigation().stop();
            getLookControl().setLookAt(target, 6, 20);
            faceTarget(target, 3);
            watched = watchedBy(target) ? watched + 1 : Math.max(0, watched - 4);
            if (watched > 60 && canVeil()) enter(State.VEIL);
            else if (stateTicks > 8 && watched == 0 || gap(target) < 3 || watched > 160) enter(State.STALK);
        }

        private void hug(LivingEntity target) {
            getNavigation().stop();
            if (stateTicks < HUG_CLOSES + 5) Pursuit.press(Moth.this, target, 0.5);
            if (stateTicks < HUG_CLOSES) faceTarget(target, 14);
            if (stateTicks == HUG_CLOSES - 3) {
                Vec3 to = Pursuit.ahead(target, 4).subtract(position()).multiply(1, 0, 1);
                setDeltaMovement(to.normalize().scale(Mth.clamp((to.length() - 0.8) * 0.45, 0, 0.62)).add(0, getDeltaMovement().y, 0));
                hasImpulse = true;
            }
            if (stateTicks >= HUG_CLOSES && stateTicks < HUG_CLOSES + 5 && gap(target) < 0.95 && Math.abs(target.getY() - getY()) < 1.3 && ahead(target)) {
                take(target);
                return;
            }
            if (stateTicks > 24) {
                hugCooldown = 30;
                enter(State.STALK);
            }
        }

        /** Nothing hurts in here. It is quiet. */
        private void hold(LivingEntity target) {
            getNavigation().stop();
            if (grip <= 0 || distanceToSqr(target) > 9 || target.isPassenger() || stateTicks > HOLD_TICKS) {
                release(target);
                return;
            }
            Vec3 at = target.position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(0.72));
            setDeltaMovement(Mth.clamp(at.x - getX(), -0.5, 0.5), getDeltaMovement().y, Mth.clamp(at.z - getZ(), -0.5, 0.5));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            if (stateTicks % 10 == 0 && target instanceof ServerPlayer player && !GasMask.filters(player)) Infection.add(player, 0.02f);
            if (stateTicks % 4 == 0) dust(ModParticles.MOTE.get(), target.getX(), target.getY() + 1.5, target.getZ(), 3, 0.35, 0.3, 0);
        }

        /** Shakes itself, and there is only the dust. */
        private void veil() {
            getNavigation().stop();
            if (stateTicks == 1) playSound(ModSounds.MOTH_VEIL.get(), 1.5f, 0.95f + random.nextFloat() * 0.1f);
            if (stateTicks == 4) {
                cloud = position().add(0, 1, 0);
                cloudTicks = 90;
            }
            if (stateTicks > 3 && stateTicks < 14) {
                dust(ModParticles.HAZE.get(), getX(), getY() + 1.1, getZ(), 5, 0.6, 0.6, 0.02);
                dust(ModParticles.MOTE.get(), getX(), getY() + 1.2, getZ(), 24, 0.7, 0.7, 0.05);
            }
            if (stateTicks < VEIL_TICKS) return;
            veilCooldown = 260;
            hugCooldown = Math.max(hugCooldown, 60);
            hiding = null;
            enter(State.GONE);
        }

        /** Still there, and still solid: a thin trail of dust gives it away. */
        private void gone(@Nullable LivingEntity target) {
            if (stateTicks % 5 == 0) dust(ModParticles.MOTE.get(), getX(), getY() + 1.1, getZ(), 2, 0.3, 0.5, 0);
            if (target != null && (hiding == null || stateTicks % 30 == 0)) hiding = behind(target);
            if (hiding != null && position().distanceToSqr(hiding) > 3) go(hiding, 1.7);
            else getNavigation().stop();
            boolean seen = target != null && watchedBy(target);
            if (stateTicks > GONE_TICKS + 80 || stateTicks > GONE_TICKS && !seen) {
                playSound(ModSounds.MOTH_CHIRR.get(), 0.6f, 0.9f);
                enter(target != null ? State.STALK : State.ROAM);
            }
        }

        @Nullable
        private Vec3 behind(LivingEntity target) {
            Vec3 back = Vec3.directionFromRotation(0, target.getYRot()).scale(-1);
            for (int i = 0; i < 8; i++) {
                Vec3 at = target.position().add(back.yRot((random.nextFloat() - 0.5f) * 1.8f).scale(6 + random.nextInt(5)));
                BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable().move(0, 2, 0);
                for (int k = 0; k < 5; k++, pos.move(Direction.DOWN))
                    if (level().getBlockState(pos.below()).isFaceSturdy(level(), pos.below(), Direction.UP) && level().noCollision(Moth.this, getDimensions(getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos))))
                        return Vec3.atBottomCenterOf(pos);
            }
            return null;
        }
    }

    private void dust(ParticleOptions what, double x, double y, double z, int count, double wide, double tall, double speed) {
        if (level() instanceof ServerLevel server) server.sendParticles(what, x, y, z, count, wide, tall, wide, speed);
    }

    /** Empty space between it and its target. */
    private double gap(LivingEntity target) {
        return Math.max(0, target.position().subtract(position()).horizontalDistance() - target.getBbWidth() / 2 - 0.3);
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
        enter(State.HOLD);
        if (target instanceof ServerPlayer player) {
            player.stopSleeping();
            player.stopUsingItem();
            PacketDistributor.sendToPlayer(player, new PinPayload(getId()));
            Prompts.mash(player, this, Prompts.Action.JUMP, "loose", () -> 1 - grip / GRIP, () -> grip -= 2);
        }
    }

    private void letGo(LivingEntity target) {
        Prompts.cancel(this);
        if (state() == State.HOLD && target instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new PinPayload(-1));
    }

    private void release(LivingEntity target) {
        letGo(target);
        hugCooldown = 160;
        Vec3 dir = Vec3.directionFromRotation(0, getYRot());
        setDeltaMovement(dir.x * -0.3, 0.12, dir.z * -0.3);
        dust(ModParticles.HAZE.get(), target.getX(), target.getY() + 1.2, target.getZ(), 4, 0.4, 0.4, 0.01);
        enter(tornWings() < TATTERED ? State.VEIL : State.STALK);
    }

    private void maybeSpeak(LivingEntity target) {
        if (--speakCooldown > 0 || distanceToSqr(target) > 18 * 18) return;
        speakCooldown = 400 + random.nextInt(500);
        playSound(ModSounds.SPEAK.get(), 0.7f, 1.12f + random.nextFloat() * 0.08f);
    }

    // ------------------------------------------------------------------ being hurt

    /** A point given as left, up, forward in its own space. Hanging, it is the other way up. */
    private Vec3 toWorld(double x, double y, double z) {
        Vec3 v = state() == State.ROOST ? new Vec3(x, HEIGHT - y, -z) : new Vec3(x, y, z);
        return position().add(v.yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    public Vec3 center(Zone zone) {
        return switch (zone) {
            case HEAD -> toWorld(0, 1.78, 0.1);
            case BODY -> toWorld(0, 1.35, 0);
            case WING -> toWorld(isSpread() ? 0.75 : 0.42, 1.3, 0);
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
        Zone zone = state() == State.HOLD && by != null && by == getTarget() ? Zone.BODY
                : miss(toWorld(0, 1.73, 0.05), toWorld(0, 1.86, 0.1), from, dir) < 0.15 ? Zone.HEAD
                : miss(toWorld(0, 0.95, 0), toWorld(0, 1.58, 0), from, dir) < 0.20 ? Zone.BODY
                : miss(toWorld(0, 0.05, 0), toWorld(0, 0.95, 0), from, dir) < 0.17 ? Zone.BODY : Zone.WING;
        Vec3 at = center(zone);
        if (zone == Zone.WING) entityData.set(WINGS, Math.min(1, tornWings() + damage / 70f));
        dust(ModParticles.MOTE.get(), at.x, at.y, at.z, zone == Zone.WING ? 14 : 9, 0.15, 0.15, 0.06);
        Blood.aim(this, at, from, dir, zone == Zone.WING ? 0 : 0.4f); // there is not much left in it
        return zone;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        if (source.is(DamageTypeTags.IS_FIRE)) {
            amount *= 2; // it is dry as paper
            if (!level().isClientSide) entityData.set(WINGS, Math.min(1, tornWings() + amount / 40f));
        }
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive() || isNoAi()) return hit;
        State s = state();
        grip -= amount * 1.5f;
        sting += amount;
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 20;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (source.getEntity() instanceof LivingEntity by && prey(by) && getTarget() == null) {
            setTarget(by);
            lostSight = 0;
        }
        if (s == State.ROOST) enter(State.DROP);
        else if (s == State.GONE) enter(getTarget() != null ? State.STALK : State.SEARCH); // the dust comes off it
        else if (s != State.VEIL && s != State.HOLD && s != State.DROP && sting > 14 && canVeil()) {
            sting = 0;
            getNavigation().stop();
            enter(State.VEIL);
        } else if ((s == State.ROAM || s == State.SEARCH || s == State.STILL) && getTarget() != null) enter(State.STALK);
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (getTarget() != null) letGo(getTarget());
        setNoGravity(false);
        super.die(source);
        dust(ModParticles.HAZE.get(), getX(), getY() + 1.1, getZ(), 12, 0.5, 0.6, 0.02);
        dust(ModParticles.MOTE.get(), getX(), getY() + 1.1, getZ(), 60, 0.6, 0.7, 0.05);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && getTarget() != null) letGo(getTarget());
        super.remove(reason);
    }

    /** It lies there for a while, then there is only what it was made of. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (level().isClientSide || isRemoved()) return;
        if (deathTime > 70 && deathTime % 4 == 0) dust(ModParticles.MOTE.get(), getX(), getY() + 0.2, getZ(), 8, 0.7, 0.1, 0.01);
        if (deathTime >= 120) remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (flinchCooldown > 0) flinchCooldown--;
        for (MothPart part : parts) {
            Vec3 old = part.position();
            part.setPos(getX(), getY() + MothPart.UP, getZ());
            part.xo = part.xOld = old.x;
            part.yo = part.yOld = old.y;
            part.zo = part.zOld = old.z;
        }
        if (level().isClientSide) {
            clientFlinchAge++;
            return;
        }
        sting = Math.max(0, sting - 0.06f);
        if (cloudTicks > 0 && cloud != null) { // the dust it left hangs in the air, and goes on working
            cloudTicks--;
            if (cloudTicks % 6 == 0) dust(ModParticles.HAZE.get(), cloud.x, cloud.y, cloud.z, 1, 0.9, 0.6, 0.005);
            if (cloudTicks % 10 == 0) for (Player p : level().players())
                if (p instanceof ServerPlayer player && player.isAlive() && player.getEyePosition().distanceToSqr(cloud) < 2.4 * 2.4 && !GasMask.filters(player)) Infection.add(player, 0.004f);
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
        return state() != State.ROOST && super.isPushable();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.5, 0.6, 1.5);
    }

    /** Its feet do not touch the floor. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    @Override
    protected SoundEvent getAmbientSound() {
        State s = state();
        return s == State.GONE || s == State.HOLD || s == State.ROOST && random.nextInt(3) != 0 ? null : ModSounds.MOTH_CHIRR.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 180;
    }

    @Override
    protected float getSoundVolume() {
        return 0.7f;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.MOTH_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.MOTH_DEATH.get();
    }
}
