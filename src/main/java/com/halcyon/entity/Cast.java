package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.deco.Slag;
import com.halcyon.hunt.Heat;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The boss of the Foundry. Four of the people who worked there, under one pour of iron. It kneels where it set, cold and dark, until somebody
 * comes close or makes a noise. It can be walked away from, but not stayed near: it heats the room, it pours out what is still liquid in it, and
 * when it has made up its mind it runs, and then nothing in it can stop before a wall does.
 * Bullets do little to the iron on it. Water does: hot iron that is quenched cracks.
 */
public class Cast extends Butcher {
    public static final ResourceKey<DamageType> POURED = damage("poured");
    /** In blocks: how far from where it kneels it hunts, and how far while it is being shot at. */
    private static final double HOME = 26, ANGRY = 42;
    /** The thick iron comes off when it has less than this much of its health. */
    private static final float SHELL = 0.55f;
    // the same as in art/creatures/cast.py
    private static final int RISE_TICKS = 70, STRIKE_TICKS = 24, STRIKE_LANDS = 13, SLAM_TICKS = 40, SLAM_LANDS = 20, POUR_TICKS = 100;
    public static final int POUR_FROM = 24, POUR_TO = 84;
    /** How long it leans into it before it runs, and how long it runs when nothing is in the way. */
    private static final int RUN_UP = 24, RUN = 44;
    /** In blocks a second: walking, and running. The first is slower than anybody walks. */
    private static final double SLOW = 3.7, FAST = 8.6;
    private static final double SLAM_REACH = 5.2, WAVE = 0.6, WARMTH = 7;
    /** This much hurt while it pours stops it, and it swallows the rest. */
    private static final float CHOKES = 18;
    /** For how long quenched iron is brittle, and how long until water does the same to it again. */
    private static final int BRITTLE = 170, AGAIN = 420;

    private static final EntityDataAccessor<Boolean> SHELLED = SynchedEntityData.defineId(Cast.class, EntityDataSerializers.BOOLEAN);
    /** 0 to 64. */
    private static final EntityDataAccessor<Integer> HEAT = SynchedEntityData.defineId(Cast.class, EntityDataSerializers.INT);

    @Nullable private BlockPos home, place;
    private float homeYaw, choked, heat = 0.06f;
    private int slamIn = 80, pourIn = 140, chargeIn = 20, angry, quenched, brittle;
    private boolean begun, struck;
    private Vec3 aim = Vec3.ZERO;
    @Nullable private Ending ending;
    private final Set<UUID> clear = new HashSet<>(), asked = new HashSet<>();
    private final Map<UUID, Integer> scalded = new HashMap<>();

    /** On the client: the same as HEAT, but it changes slowly. */
    public float clientHeat = -1, clientHeatOld;

    public Cast(EntityType<? extends Cast> type, Level level) {
        super(type, level);
        xpReward = 100;
        setPathfindingMalus(PathType.WATER, -1); // it knows what that does, and only forgets it when it runs
        setPathfindingMalus(PathType.WATER_BORDER, 8);
        setPathfindingMalus(PathType.LAVA, 0);
        setPathfindingMalus(PathType.DAMAGE_FIRE, 0);
        setPathfindingMalus(PathType.DANGER_FIRE, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 540).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 10)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    // ------------------------------------------------------------------ where it kneels

    /**
     * Puts one there, cold and asleep, unless this part of the dimension has had one already. May be called as often as wanted.
     * It needs about five blocks of free floor around it, and something to look at in front of it, which is where yaw points.
     */
    @Nullable
    public static Cast keep(ServerLevel level, BlockPos pos, float yaw) {
        Casts casts = Casts.get(level);
        if (casts.near(pos, com.halcyon.lift.Lift.below(level) ? 900 : 48) || level.getDifficulty() == Difficulty.PEACEFUL) return null;
        Cast cast = new Cast(ModEntities.CAST.get(), level);
        cast.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        cast.setYBodyRot(yaw);
        cast.setYHeadRot(yaw);
        cast.settle();
        cast.place = pos.immutable();
        if (!level.addFreshEntity(cast)) return null;
        casts.set(pos, true);
        return cast;
    }

    /** For when this dimension gets a new layout: nothing in it has ever happened. */
    public static void forget(ServerLevel level) {
        Casts.get(level).clear();
    }

    private void settle() {
        begun = true;
        home = blockPosition();
        homeYaw = getYRot();
        setPersistenceRequired();
        super.enter(State.REST);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SHELLED, true);
        builder.define(HEAT, 4);
    }

    /** Whether the thick iron is still on it. */
    public boolean shelled() {
        return entityData.get(SHELLED);
    }

    /** How hot it is, 0 to 1. */
    public float heat(float partial) {
        return level().isClientSide && clientHeat >= 0 ? Mth.lerp(partial, clientHeatOld, clientHeat) : entityData.get(HEAT) / 64f;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Shell", shelled());
        if (place != null) tag.put("Place", NbtUtils.writeBlockPos(place));
        if (home == null) return;
        tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putFloat("HomeYaw", homeYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Shell")) entityData.set(SHELLED, tag.getBoolean("Shell"));
        if (tag.contains("Heat")) warm(tag.getFloat("Heat")); // to look at it with NoAI
        NbtUtils.readBlockPos(tag, "Place").ifPresent(at -> place = at);
        NbtUtils.readBlockPos(tag, "Home").ifPresent(at -> {
            home = at;
            homeYaw = tag.getFloat("HomeYaw");
        });
        begun = home != null || tag.contains("Pose");
        if (home != null && !tag.contains("Pose")) super.enter(State.REST); // whoever it was after is not here any more
    }

    private void warm(float now) {
        heat = Mth.clamp(now, 0, 1);
        entityData.set(HEAT, Math.round(heat * 64));
    }

    /** What it is going towards. */
    private float warming() {
        if (brittle > BRITTLE - 60) return 0.02f;
        float all = shelled() ? 0.58f : 0.80f;
        return switch (state()) {
            case REST -> 0.06f;
            case REVEAL -> stateTicks < 12 ? 0.1f : 0.5f;
            case INHALE -> stateTicks > 8 && stateTicks < POUR_TO + 4 ? 1 : all;
            case CHARGE, KILL -> 1;
            case ROAM, SEARCH -> all * 0.7f;
            default -> all;
        };
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !begun) settle();
        if (!level().isClientSide && home == null) {
            home = blockPosition();
            homeYaw = getYRot();
        }
        super.tick();
        if (level().isClientSide) shimmer();
        else if (!isAlive()) warm(heat - 0.012f);
    }

    private void shimmer() {
        float to = entityData.get(HEAT) / 64f;
        if (clientHeat < 0) clientHeat = to;
        clientHeatOld = clientHeat;
        clientHeat += (to - clientHeat) * 0.3f;
        if (random.nextFloat() < clientHeat * 0.7f) {
            Vec3 at = toWorld(random.nextGaussian() * 0.35, 0.6 + random.nextDouble() * 1.4, random.nextGaussian() * 0.25);
            level().addParticle(ModParticles.EMBER.get(), at.x, at.y, at.z, random.nextGaussian() * 0.015, 0.02 + random.nextDouble() * 0.04, random.nextGaussian() * 0.015);
        }
        if (random.nextFloat() < clientHeat * 0.10f) level().addParticle(ModParticles.HAZE.get(), getX(), getY() + 2, getZ(), 0, 0.03, 0);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ------------------------------------------------------------------ what it does

    @Nullable @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return STRIKE_TICKS; }
    @Override protected int strikeLands() { return STRIKE_LANDS; }
    @Override protected double strikeReach() { return 1.8; }
    @Override protected ResourceKey<DamageType> death() { return POURED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.CAST_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.CAST_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.CAST_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return shelled() ? ModSounds.CAST_CHIP.get() : ModSounds.CAST_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.CAST_DEATH.get(); }

    /** Nothing gets it straight off its knees. */
    @Override
    protected void enter(State state) {
        if (state() == State.REST && (state == State.CHASE || state == State.SEARCH)) state = State.REVEAL;
        if (state == State.STRIKE && slamIn == 0 && onGround()) state = State.SLAM;
        if (state == State.REVEAL) playSound(ModSounds.CAST_WAKE.get(), 3f, 0.97f + random.nextFloat() * 0.06f);
        choked = 0;
        clear.clear();
        asked.clear();
        scalded.clear();
        struck = false;
        super.enter(state);
    }

    private double fromHome(Vec3 at) {
        return home == null ? 0 : at.distanceTo(home.getBottomCenter());
    }

    private boolean allowed(LivingEntity e) {
        return fromHome(e.position()) < (angry > 0 ? ANGRY : HOME);
    }

    private void wake(Player p) {
        setTarget(p);
        enter(State.REVEAL);
    }

    @Override
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (state() != State.REST) super.hear(pos, loudness, source);
        else if (isAlive() && !isNoAi() && sated == 0 && source instanceof Player p && prey(p) && position().distanceTo(pos) < 14) wake(p);
    }

    @Override
    protected void roam() {
        Player p = sated > 0 || stateTicks % 5 != 0 ? null : nearest(22, true);
        if (p != null && allowed(p)) {
            setTarget(p);
            enter(State.CHASE);
            return;
        }
        if (home == null) return;
        if (fromHome(position()) > 1.6) {
            go(home.getBottomCenter(), Pursuit.pace(this, 2.6));
            if (stateTicks < 900) return;
            home = blockPosition(); // it cannot get back, so it lives here now
        }
        if (stateTicks < 40) return;
        getNavigation().stop();
        enter(State.REST);
    }

    @Override
    protected void special(State state, @Nullable Player p) {
        switch (state) {
            case REST -> rest();
            case REVEAL -> {
                getNavigation().stop();
                if (p != null && stateTicks > 44) face(p.position(), 6);
                if (stateTicks == 4 || stateTicks == 24 || stateTicks == 40) chips(18, 0.7);
                if (stateTicks >= RISE_TICKS) enter(p == null ? State.ROAM : State.CHASE);
            }
            case SLAM -> slam(p);
            case INHALE -> pour(p);
            case CHARGE -> charge(p);
            default -> enter(State.CHASE);
        }
    }

    private void rest() {
        getNavigation().stop();
        if (stateTicks < 3) {
            setYRot(homeYaw);
            setYBodyRot(homeYaw);
            setYHeadRot(homeYaw);
        }
        if (getHealth() < getMaxHealth() && stateTicks % 20 == 0 && shelled()) heal(2);
        if (sated > 0 || stateTicks < 20 || stateTicks % 5 != 0) return;
        Player p = nearest(4.2, true);
        if (p != null) wake(p);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        if (!allowed(target)) {
            setTarget(null);
            trail = null;
            enter(State.ROAM);
            return;
        }
        boolean level = Math.abs(target.getY() - getY()) < 1.4 && onGround();
        if (seen && level && chargeIn == 0 && gap > 6 && gap < 16) enter(State.CHARGE);
        else if (seen && level && pourIn == 0 && brittle == 0 && gap > 1.5 && gap < 7) enter(State.INHALE);
        else if (seen && level && slamIn == 0 && gap < SLAM_REACH - 1.6) enter(State.SLAM);
        else go(Pursuit.cutOff(this, target, SLOW), Pursuit.pace(this, target, brittle > 0 ? SLOW * 0.7 : SLOW));
    }

    /** Whoever it hits goes some way, and is hot where it hit them. */
    @Override
    protected void wound(Player p) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        super.wound(p);
        if (p.getHealth() + p.getAbsorptionAmount() >= before) return;
        Vec3 out = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        p.push(out.x * 0.55, 0.18, out.z * 0.55);
        p.hurtMarked = true;
        p.playSound(ModSounds.GORE_CRUNCH.get(), 1.1f, 0.8f);
        Heat.add(p, 0.12f * heat);
    }

    private float bearable(Player p, float damage) {
        return Math.min(damage, p.getHealth() + p.getAbsorptionAmount() - 1);
    }

    /** The lump, from over its head. The floor jumps, and what was on it splashes. */
    private void slam(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (t == 1) playSound(growl(), 2f, 0.85f);
        if (t < SLAM_LANDS - 4 && target != null) {
            face(target.position(), 12);
            Pursuit.press(this, target, 1.2, 3.2);
        }
        ServerLevel server = (ServerLevel) level();
        Vec3 from = toWorld(-0.25, 0, 1.1);
        for (Player p : server.players()) {
            double d = p.position().subtract(from).horizontalDistance();
            if (asked.contains(p.getUUID()) || !prey(p) || d > SLAM_REACH || Math.abs(p.getY() - getY()) > 1.3 || !hasLineOfSight(p) || !Prompts.free(p)) continue;
            int arrives = SLAM_LANDS + (int) (d / WAVE) - t + 1;
            if (arrives > Prompts.window(p, 18) || arrives < 10) continue; // not yet, or too late to be fair
            asked.add(p.getUUID());
            Prompts.timing(p, this, Prompts.Action.JUMP, arrives, Mth.clamp((arrives - 10f) / arrives, 0.3f, 0.7f), 0.96f, "wave", ok -> {
                if (ok) clear.add(p.getUUID());
            });
        }
        if (t == SLAM_LANDS) {
            playSound(ModSounds.CAST_SLAM.get(), 3f, 0.95f + random.nextFloat() * 0.1f);
            server.sendParticles(ModParticles.EMBER.get(), from.x, from.y + 0.2, from.z, 40, 0.3, 0.1, 0.3, 0.16);
            for (int i = 0; i < (shelled() ? 6 : 11) && brittle == 0; i++) {
                double a = random.nextDouble() * Mth.TWO_PI, d = 0.6 + random.nextDouble() * 3.2;
                Slag.spill(server, BlockPos.containing(from.x + Math.cos(a) * d, getY() + 0.2, from.z + Math.sin(a) * d));
            }
        }
        double r = (t - SLAM_LANDS + 1) * WAVE;
        if (r > 0 && r <= SLAM_REACH + WAVE) {
            for (int i = 0, n = (int) (8 + r * 5); i < n; i++) {
                double a = (i + random.nextFloat()) * Mth.TWO_PI / n, x = from.x + Math.cos(a) * r, z = from.z + Math.sin(a) * r;
                BlockPos floor = BlockPos.containing(x, getY() - 0.5, z);
                if (!server.getBlockState(floor).isAir()) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, server.getBlockState(floor)), x, floor.getY() + 1.1, z, 3, 0.15, 0.1, 0.15, 0.16);
            }
            for (Player p : server.players()) {
                double d = p.position().subtract(from).horizontalDistance();
                if (!prey(p) || d > r || d < r - WAVE * 2.5 || Math.abs(p.getY() - getY()) > 1.3 || !p.onGround() || !hasLineOfSight(p) || !clear.add(p.getUUID())) continue;
                float damage = bearable(p, (float) (12 - d * 1.2));
                p.invulnerableTime = 0;
                if (damage > 0.5f && p.hurt(damageSources().mobAttack(this), damage)) gore(p, 0.2f);
                Vec3 out = p.position().subtract(from).multiply(1, 0, 1).normalize();
                p.setDeltaMovement(out.x * 0.55, 0.42, out.z * 0.55);
                p.hurtMarked = true;
            }
        }
        if (t < SLAM_TICKS) return;
        slamIn = 170 + random.nextInt(80);
        strikeCooldown = 8;
        enter(State.CHASE);
    }

    // ---- what is still liquid in it

    /** Where what it pours comes down, in its own space, this many ticks into it. art/creatures/cast.py turns it the same way. */
    public static Vec3 lands(float t) {
        double a = 26 * Mth.sin((t - POUR_FROM) * Mth.TWO_PI / 40) * Mth.DEG_TO_RAD, d = 1.6 + 4.4 * Tearing.ramp(t, POUR_FROM, POUR_FROM + 26) - 1.6 * Tearing.ramp(t, POUR_TO - 18, POUR_TO);
        return new Vec3(Math.sin(a) * d, 0, Math.cos(a) * d);
    }

    private void pour(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (target != null) face(target.position(), t < POUR_FROM ? 9 : 1.4f);
        if (t == 3) playSound(growl(), 2f, 0.7f);
        if (t == POUR_FROM - 8) playSound(ModSounds.CAST_POUR.get(), 2.6f, 1);
        if (t >= POUR_FROM && t <= POUR_TO) {
            ServerLevel server = (ServerLevel) level();
            Vec3 mouth = headAt(), rel = lands(t), at = toWorld(rel.x, 0, rel.z);
            var wall = server.clip(new net.minecraft.world.level.ClipContext(mouth, at.add(0, 0.3, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, this));
            boolean stopped = wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
            Vec3 end = stopped ? wall.getLocation() : at;
            if (!stopped) {
                Slag.spill(server, BlockPos.containing(at.x, getY() + 0.2, at.z));
                if (t % 2 == 0) Slag.spill(server, BlockPos.containing(at.x + random.nextGaussian() * 0.8, getY() + 0.2, at.z + random.nextGaussian() * 0.8));
            }
            server.sendParticles(ModParticles.EMBER.get(), end.x, end.y + 0.1, end.z, 5, 0.15, 0.05, 0.15, 0.10);
            if (server.getFluidState(BlockPos.containing(end)).is(FluidTags.WATER)) steam(end, 4);
            for (ServerPlayer p : server.players()) {
                if (!prey(p) || scalded.getOrDefault(p.getUUID(), -99) > t - 12) continue;
                boolean hit = p.position().subtract(end).horizontalDistance() < 1.05 && Math.abs(p.getY() - end.y) < 1.2 || p.getBoundingBox().inflate(0.25).clip(mouth, end).isPresent();
                if (!hit) continue;
                scalded.put(p.getUUID(), t);
                p.invulnerableTime = 0;
                float damage = bearable(p, 6);
                if (damage > 0.5f && p.hurt(damageSources().mobAttack(this), damage)) gore(p, 0.15f);
                if (!p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE)) p.igniteForSeconds(3);
                Heat.add(p, 0.3f);
            }
        }
        if (t < POUR_TICKS) return;
        poured();
        enter(State.CHASE);
    }

    private void poured() {
        pourIn = 260 + random.nextInt(120);
    }

    // ---- when it runs

    /** A straight line, once it has started. Out of the way of it, or behind something, is where to be. In front of water is better. */
    private void charge(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (t <= RUN_UP) {
            if (target != null && t < RUN_UP - 5) {
                face(target.position(), 12);
                aim = Pursuit.ahead(target, 8).subtract(position()).multiply(1, 0, 1).normalize();
            }
            if (t == 2) playSound(ModSounds.CAST_CHARGE.get(), 3f, 1);
            if (t < RUN_UP) return;
            if (aim.lengthSqr() < 0.5) aim = Vec3.directionFromRotation(0, getYRot());
        }
        double pace = FAST * com.halcyon.Config.CREATURE_SPEED.get() / 20;
        for (Player p : level().players()) { // whoever stands in the way of it gets to choose a side
            Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
            double along = to.dot(aim), off = to.subtract(aim.scale(along)).length();
            int arrives = (int) ((along - 1) / pace);
            if (struck || !prey(p) || asked.contains(p.getUUID()) || along < 1 || off > 1.3 || !hasLineOfSight(p) || !Prompts.free(p) || arrives > Prompts.window(p, 15) + 4) continue;
            if (arrives < 9) continue;
            asked.add(p.getUUID());
            boolean left = random.nextBoolean();
            Prompts.press(p, this, left ? Prompts.Action.LEFT : Prompts.Action.RIGHT, arrives - 3, true, "charge", ok -> {
                if (!ok) return;
                clear.add(p.getUUID());
                Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + (left ? -90 : 90)), across = new Vec3(-aim.z, 0, aim.x);
                p.push(across.x * 0.85 * Math.signum(across.dot(side)), 0.16, across.z * 0.85 * Math.signum(across.dot(side)));
                p.hurtMarked = true;
            });
        }
        face(position().add(aim.scale(4)), 20);
        setDeltaMovement(aim.x * pace, getDeltaMovement().y, aim.z * pace);
        hasImpulse = true;
        if (t % 5 == 0) playSound(step(), 1.8f, 0.85f + random.nextFloat() * 0.1f);
        for (Player p : level().players()) {
            if (struck || !prey(p) || clear.contains(p.getUUID()) || !getBoundingBox().inflate(0.3, 0, 0.3).move(aim.scale(0.3)).intersects(p.getBoundingBox())) continue;
            struck = true;
            playSound(ModSounds.CAST_SLAM.get(), 1.8f, 1.25f);
            float damage = bearable(p, 13);
            p.invulnerableTime = 0;
            if (damage > 0.5f && p.hurt(damageSources().mobAttack(this), damage)) {
                gore(p, 0.35f);
                Heat.add(p, 0.2f);
            }
            p.setDeltaMovement(aim.x * 1.1, 0.42, aim.z * 1.1);
            p.hurtMarked = true;
        }
        boolean wall = horizontalCollision && t > RUN_UP + 3;
        if (wall) {
            playSound(ModSounds.CAST_CRASH.get(), 3f, 0.95f + random.nextFloat() * 0.1f);
            chips(50, 1);
            level().broadcastEntityEvent(this, EVENT_FLINCH);
            for (Player p : level().players()) if (prey(p) && distanceTo(p) < 10) p.playSound(ModSounds.CAST_CRASH.get(), 0.4f, 0.6f);
        }
        if (!wall && t < RUN_UP + RUN && !(struck && t % 6 == 0)) return;
        chargeIn = 190 + random.nextInt(90);
        strikeCooldown = Math.max(strikeCooldown, 14);
        enter(wall ? State.DAZED : State.CHASE);
    }

    // ---- water

    /** It goes to the bottom, and that is where it walks. */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(goal -> goal instanceof net.minecraft.world.entity.ai.goal.FloatGoal);
    }

    @Override
    protected int decreaseAirSupply(int air) {
        return air;
    }

    /** Hot iron in water. It goes dark all at once, and it does not go dark evenly. */
    private void quench() {
        quenched = AGAIN;
        brittle = BRITTLE;
        warm(0.02f);
        playSound(ModSounds.CAST_QUENCH.get(), 3f, 0.97f + random.nextFloat() * 0.06f);
        steam(position().add(0, 0.8, 0), 40);
        burst();
        super.hurt(damageSources().generic(), 26);
        if (!isAlive() || state() == State.KILL || state() == State.HOLD || isNoAi()) return;
        Prompts.cancel(this);
        if (state() == State.CHARGE) chargeIn = 200;
        if (state() == State.INHALE) poured();
        getNavigation().stop();
        enter(State.DAZED);
    }

    private void steam(Vec3 at, int much) {
        ((ServerLevel) level()).sendParticles(ModParticles.STEAM.get(), at.x, at.y, at.z, much, 0.5, 0.5, 0.5, 0.05);
    }

    /** The thick iron goes, all of it at once. */
    private void burst() {
        if (!shelled()) {
            chips(30, 0.9);
            return;
        }
        entityData.set(SHELLED, false);
        chips(130, 1.6);
        playSound(ModSounds.CAST_BREAK.get(), 3f, 1);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (slamIn > 0) slamIn--;
        if (pourIn > 0) pourIn--;
        if (chargeIn > 0) chargeIn--;
        if (angry > 0) angry--;
        if (quenched > 0) quenched--;
        if (brittle > 0) brittle--;
        float to = warming();
        warm(heat + Mth.clamp(to - heat, -0.02f, 0.022f));
        if (quenched == 0 && isInWater() && heat > 0.2f) quench();
        if (brittle > BRITTLE - 80 && tickCount % 4 == 0) steam(position().add(0, 1.2, 0), 1);
        if (heat < 0.2f || state() == State.REST) return;
        for (Player p : level().players()) { // it is an oven with legs
            double d = distanceTo(p);
            if (d < WARMTH && prey(p) && hasLineOfSight(p)) Heat.add(p, (float) (0.016 * heat * (1 - d / WARMTH)));
        }
    }

    // ------------------------------------------------------------------ the end of it

    @Override
    protected void finish() {
        getNavigation().stop();
        if (stateTicks == 1) {
            ServerPlayer p = getTarget() instanceof ServerPlayer had && had.isAlive() && had.getVehicle() == this ? had : null;
            letGo();
            if (p == null) {
                enter(State.CHASE);
                return;
            }
            Vec3 at = toWorld(0, 0, Ending.UNDER_IT);
            p.moveTo(at.x, getY() + 0.05, at.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
            if (p.isAlive()) { // a totem, or something else that would not have it
                throwOff(p);
                return;
            }
            ending = Ending.begin(Ending.Kind.POUR, this, p);
            setTarget(null);
        }
        if (ending != null && !ending.over()) return;
        ending = null;
        sated = 300;
        trail = null;
        setTarget(null);
        enter(State.ROAM);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server && place != null) Casts.get(server).set(place, false);
        super.die(source);
    }

    /** Peaceful difficulty takes it away, and does not kill it. */
    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.DISCARDED && place != null && level() instanceof ServerLevel server && isAlive()) Casts.get(server).remove(place);
        super.remove(reason);
    }

    /** It sets where it is, and stays there for some minutes, like everything else that was cast in that room. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime < 20 * 60 * 3 || level().isClientSide || isRemoved()) return;
        chips(60, 0.8);
        remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ being hurt

    /** At arm's length, which is where it wants them for the rest too. Any nearer and they would be inside the hat. */
    @Override
    protected void positionRider(net.minecraft.world.entity.Entity rider, MoveFunction move) {
        Vec3 at = new Vec3(0, 0.05, Ending.UNDER_IT + 0.04).yRot(-yBodyRot * Mth.DEG_TO_RAD);
        move.accept(rider, getX() + at.x, getY() + at.y, getZ() + at.z);
        if (rider instanceof net.minecraft.world.entity.LivingEntity e) e.yBodyRot = yBodyRot + 180;
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case REST -> new Vec3(0, 1.28, 0.72);
            case CHARGE -> stateTicks > RUN_UP ? new Vec3(0, 1.75, 0.85) : new Vec3(0, 1.95, 0.5);
            case SLAM -> stateTicks > SLAM_LANDS - 3 && stateTicks < SLAM_TICKS - 8 ? new Vec3(0, 1.45, 0.95) : new Vec3(0, 2.2, 0.15);
            case INHALE -> stateTicks < POUR_FROM - 4 ? new Vec3(0, 2.1, 0.15) : new Vec3(0, 1.95, 0.55);
            default -> new Vec3(0, 1.98, 0.50);
        };
    }

    @Override
    public Vec3 chestAt() {
        return state() == State.REST ? toWorld(0, 0.95, 0.2) : toWorld(-0.05, 1.45, 0.15);
    }

    /** Iron over iron. What gets through is what goes in where it is open, and what hits it while it is still ringing from the water. */
    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.27, front = dir.dot(Vec3.directionFromRotation(0, yBodyRot)) < -0.35, open = state() == State.INHALE && stateTicks >= POUR_FROM - 6 && stateTicks <= POUR_TO && front;
        float much = open ? 1.5f : shelled() ? head ? 0.75f : 0.42f : head ? 1.1f : 0.85f;
        if (brittle > 0) much = Math.max(much, 0.9f) * 1.5f;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, much * 0.7f);
        return much;
    }

    private void chips(int count, double spread) {
        if (!(level() instanceof ServerLevel server)) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.POLISHED_BLACKSTONE.defaultBlockState()), getX(), getY() + (state() == State.REST ? 0.8 : 1.3), getZ(), count, spread * 0.5, spread * 0.6, spread * 0.5, 0.15);
        if (heat > 0.3f) server.sendParticles(ModParticles.EMBER.get(), getX(), getY() + 1.3, getZ(), count / 3, spread * 0.4, spread * 0.5, spread * 0.4, 0.12);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) return false;
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (source.getDirectEntity() instanceof ThrownPotion && !level().isClientSide && quenched == 0 && heat > 0.2f) quench();
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (source.getEntity() instanceof Player) angry = 200;
        if (shelled()) chips(4, 0.7);
        if (shelled() && getHealth() < getMaxHealth() * SHELL) {
            burst();
            if (state() != State.KILL && state() != State.HOLD && state() != State.REST && !isNoAi()) {
                Prompts.cancel(this);
                if (state() == State.INHALE) poured();
                enter(State.DAZED);
            }
        }
        if (state() == State.INHALE && stateTicks >= POUR_FROM - 6 && (choked += before - getHealth()) > CHOKES && !isNoAi()) {
            Prompts.cancel(this);
            poured();
            playSound(ModSounds.CAST_HURT.get(), 2.2f, 0.8f);
            enter(State.DAZED);
        }
        return hit;
    }

    /** It may stand up under a low roof, and it has been through worse than fire. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || super.isInvulnerableTo(source);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return state() == State.REST ? ModSounds.CAST_SLEEP.get() : super.getAmbientSound();
    }

    /** The lump swings wide, and the light it gives goes further than it does. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.6, 1.4, 2.6);
    }

    /** So that a bottle of it thrown at it does something too. */
    @Override
    public boolean isSensitiveToWater() {
        return true;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return level().getDifficulty() == Difficulty.PEACEFUL;
    }
}
