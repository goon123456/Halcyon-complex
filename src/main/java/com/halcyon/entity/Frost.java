package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.compat.GasMask;
import com.halcyon.deco.Rime;
import com.halcyon.hunt.Chill;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.hunt.Stamina;
import com.halcyon.registry.ModBlocks;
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
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A mini boss. A starved, frozen fox on its hind legs, whose two tails are made of the people it has caught. It sleeps curled up in one
 * place, wakes when somebody comes close or makes a noise, and does not go far from there. It freezes the floor under you, sweeps
 * the room with its tails, and pulls the breath out of anyone who stands where it can see their face.
 * The ice on it has to be shot off before bullets do much. While it breathes in, its throat is open.
 */
public class Frost extends Butcher {
    public static final ResourceKey<DamageType> SHATTERED = damage("shattered");
    /** In blocks: how far from where it sleeps it hunts, and how far while it is being shot at. */
    private static final double HOME = 24, ANGRY = 40;
    /** The ice comes off when it has less than this much of its health. */
    private static final float CRUST = 0.62f;
    // the same as in art/creatures/frost.py
    private static final int RISE_TICKS = 50, SWEEP_TICKS = 34, SWEEP_HITS = 17, SLAM_TICKS = 28, SLAM_LANDS = 13, INHALE_TICKS = 90, INHALE_FROM = 18, INHALE_TO = 80;
    private static final double SWEEP_REACH = 4.3, INHALE_REACH = 10.5, FROST_REACH = 7;
    /** This much hurt while its throat is open stops it. */
    private static final float CHOKES = 13;

    private static final EntityDataAccessor<Boolean> CRUSTED = SynchedEntityData.defineId(Frost.class, EntityDataSerializers.BOOLEAN);

    @Nullable private BlockPos home;
    private float homeYaw, choked;
    private int sweepIn, slamIn = 60, inhaleIn = 100, angry;
    private boolean begun;
    @Nullable private Ending ending;
    private final Set<UUID> clear = new HashSet<>();
    /** Until when someone is holding their breath, in its own ticks. */
    private final Map<UUID, Integer> held = new HashMap<>();

    public Frost(EntityType<? extends Frost> type, Level level) {
        super(type, level);
        xpReward = 80;
        setPathfindingMalus(PathType.POWDER_SNOW, 0);
        setPathfindingMalus(PathType.DANGER_POWDER_SNOW, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 500).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    /** Puts one there asleep, for as long as nobody kills it. Also for building the world. */
    public static Frost sleepAt(ServerLevelAccessor level, BlockPos pos, float yaw) {
        Frost frost = new Frost(ModEntities.FROST.get(), level.getLevel());
        frost.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        frost.setYBodyRot(yaw);
        frost.setYHeadRot(yaw);
        frost.settle();
        level.addFreshEntityWithPassengers(frost);
        return frost;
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
        builder.define(CRUSTED, true);
    }

    /** Whether the ice is still on it. */
    public boolean crusted() {
        return entityData.get(CRUSTED);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Crust", crusted());
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
            tag.putFloat("HomeYaw", homeYaw);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Crust")) entityData.set(CRUSTED, tag.getBoolean("Crust"));
        NbtUtils.readBlockPos(tag, "Home").ifPresent(at -> {
            home = at;
            homeYaw = tag.getFloat("HomeYaw");
        });
        begun = home != null || tag.contains("Pose");
        if (home != null && !tag.contains("Pose")) super.enter(State.REST); // whoever it was after is not here any more
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !begun) settle();
        if (!level().isClientSide && home == null) {
            home = blockPosition();
            homeYaw = getYRot();
        }
        super.tick();
        if (level().isClientSide && isAlive() && random.nextInt(state() == State.REST ? 3 : 1) == 0) { // it makes its own weather
            Vec3 at = position().add(random.nextGaussian() * 0.8, random.nextDouble() * (state() == State.REST ? 1 : 2.3), random.nextGaussian() * 0.8);
            level().addParticle(ModParticles.FLAKE.get(), at.x, at.y, at.z, random.nextGaussian() * 0.01, -0.01, random.nextGaussian() * 0.01);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ------------------------------------------------------------------ what it does

    @Nullable @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 8; }
    @Override protected double strikeReach() { return 1.65; }
    @Override protected ResourceKey<DamageType> death() { return SHATTERED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.FROST_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.FROST_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.FROST_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return crusted() ? ModSounds.FROST_CHIP.get() : ModSounds.FROST_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.FROST_DEATH.get(); }

    /** Nothing gets it straight out of its sleep. It has to get up first, and the ice cracks. */
    @Override
    protected void enter(State state) {
        if (state() == State.REST && (state == State.CHASE || state == State.SEARCH)) state = State.REVEAL;
        if (state == State.STRIKE && onGround()) state = sweepIn == 0 ? State.SWEEP : slamIn == 0 ? State.SLAM : state; // it has more than teeth, however close they are
        if (state == State.REVEAL) playSound(ModSounds.FROST_WAKE.get(), 2.8f, 0.97f + random.nextFloat() * 0.06f);
        choked = 0;
        clear.clear();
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
            go(home.getBottomCenter(), 0.75);
            if (stateTicks < 600) return;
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
                if (p != null && stateTicks > 20) face(p.position(), 8);
                if (stateTicks == 2 || stateTicks == 9) chips(20, 0.8);
                if (stateTicks >= RISE_TICKS) enter(p == null ? State.ROAM : State.CHASE);
            }
            case SWEEP -> sweep(p);
            case SLAM -> slam(p);
            case INHALE -> inhale(p);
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
        if (getHealth() < getMaxHealth() && stateTicks % 20 == 0 && crusted()) heal(2);
        if (sated > 0 || stateTicks < 20 || stateTicks % 5 != 0) return;
        Player p = nearest(3.8, true);
        if (p != null) wake(p);
    }

    /** Quicker once it has nothing on it to carry. Walking never gets anyone away from it, and running does, for as long as they have breath. */
    private double speed() {
        return crusted() ? Pursuit.HEAVY : 6.6;
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        if (!allowed(target)) {
            setTarget(null);
            trail = null;
            enter(State.ROAM);
            return;
        }
        boolean level = Math.abs(target.getY() - getY()) < 2.2;
        if (seen && inhaleIn == 0 && gap > 2.6 && gap < INHALE_REACH - 2) enter(State.INHALE);
        else if (seen && level && onGround() && slamIn == 0 && gap < 5) enter(State.SLAM);
        else if (seen && level && onGround() && sweepIn == 0 && gap < SWEEP_REACH - 1.2) enter(State.SWEEP);
        else go(Pursuit.cutOff(this, target, speed()), Pursuit.pace(this, target, speed()));
    }

    /** Like the others, but it is cold. */
    @Override
    protected void wound(Player p) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        super.wound(p);
        if (p.getHealth() + p.getAbsorptionAmount() < before) Chill.add(p, 0.22f);
    }

    /** Once round with both tails, along the floor. Whoever is in the air when they come past is all right. */
    private void sweep(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (t == 1) playSound(growl(), 1.6f, 1.15f);
        for (Player p : level().players())
            if (t == Math.max(2, SWEEP_HITS - 1 - Prompts.window(p, 15)) && prey(p) && gap(p) < SWEEP_REACH + 1 && hasLineOfSight(p) && Prompts.free(p))
                Prompts.timing(p, this, Prompts.Action.JUMP, SWEEP_HITS - t, 0.42f, 0.90f, "leap", ok -> {
                    if (ok) clear.add(p.getUUID());
                });
        if (t < 8 && target != null) face(target.position(), 12);
        if (t == 11) playSound(ModSounds.FROST_SWEEP.get(), 2f, 1);
        if (t == SWEEP_HITS) {
            for (Player p : level().players()) {
                if (!prey(p) || gap(p) > SWEEP_REACH || Math.abs(p.getY() - getY()) > 1.4 || !hasLineOfSight(p)) continue;
                if (clear.contains(p.getUUID()) || p.getY() - getY() > 0.65) continue;
                float damage = Math.min((float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.25f, p.getHealth() + p.getAbsorptionAmount() - 1);
                p.invulnerableTime = 0;
                if (damage < 0.5f || !p.hurt(damageSources().mobAttack(this), damage)) continue;
                Vec3 out = p.position().subtract(position()).multiply(1, 0, 1).normalize();
                p.push(out.x * 0.75, 0.32, out.z * 0.75);
                p.hurtMarked = true;
                p.playSound(ModSounds.GORE_DROP.get(), 1.2f, 1.1f);
                Chill.add(p, 0.15f);
                gore(p, 0.25f);
            }
        }
        if (t < SWEEP_TICKS) return;
        sweepIn = 90 + random.nextInt(50);
        strikeCooldown = 6;
        enter(State.CHASE);
    }

    /** Both hands on the floor, and it freezes, further and further out. */
    private void slam(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (t == 1) playSound(growl(), 1.6f, 0.85f);
        if (t < SLAM_LANDS - 3 && target != null) face(target.position(), 14);
        ServerLevel server = (ServerLevel) level();
        Vec3 from = toWorld(0, 0, 0.9);
        if (t == SLAM_LANDS) {
            playSound(ModSounds.FROST_SLAM.get(), 2.2f, 1);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.RIME.get().defaultBlockState()), from.x, from.y + 0.1, from.z, 40, 0.6, 0.1, 0.6, 0.2);
        }
        double r = (t - SLAM_LANDS) * 0.55;
        if (r >= 0 && r <= FROST_REACH) {
            for (int i = 0; i < 4 + r * 9; i++) {
                double a = random.nextDouble() * Mth.TWO_PI, d = r + random.nextDouble() * 0.8;
                Rime.freeze(server, BlockPos.containing(from.x + Math.cos(a) * d, getY() + 0.2, from.z + Math.sin(a) * d), 0.45f);
            }
            for (Player p : server.players()) {
                double d = p.position().subtract(from).horizontalDistance();
                if (!prey(p) || d < r - 0.5 || d > r + 0.6 || !p.onGround() || Math.abs(p.getY() - getY()) > 1.5 || !clear.add(p.getUUID())) continue;
                Chill.add(p, 0.45f); // it takes hold of the feet for a moment
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 24, 2, false, false), this);
                p.playSound(ModSounds.FROST_CHIP.get(), 1, 0.7f);
            }
        }
        if (t < SLAM_TICKS) return;
        slamIn = 200 + random.nextInt(80);
        enter(State.CHASE);
    }

    /** Whether it is getting at the air in somebody: they are in front of it, and nothing is in between. */
    private boolean reaches(Player p) {
        if (!prey(p) || distanceTo(p) > INHALE_REACH) return false;
        Vec3 to = p.getEyePosition().subtract(headAt());
        return to.normalize().dot(Vec3.directionFromRotation(0, getYRot())) > 0.45 && hasLineOfSight(p);
    }

    /** It opens everything it has and pulls. Get behind something, hold your breath, or shoot it in the throat. */
    private void inhale(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (target != null) face(target.position(), t < INHALE_FROM ? 12 : 1.6f);
        if (t == 6) playSound(ModSounds.FROST_INHALE.get(), 3f, 1);
        if (t == 7) for (Player p : level().players())
            if (reaches(p) && Prompts.free(p)) Prompts.press(p, this, Prompts.Action.SNEAK, Prompts.window(p, 24), false, "scent", ok -> {
                if (ok) held.put(p.getUUID(), tickCount + 60);
            });
        if (t >= INHALE_FROM && t <= INHALE_TO) {
            ServerLevel server = (ServerLevel) level();
            Vec3 mouth = headAt();
            for (ServerPlayer p : server.players()) {
                if (!reaches(p)) continue;
                boolean holding = held.getOrDefault(p.getUUID(), 0) > tickCount;
                Vec3 to = mouth.subtract(p.getEyePosition()), way = to.normalize();
                if (t % 2 == 0) for (int i = 0; i < (holding ? 1 : 3); i++) { // what it takes can be seen
                    Vec3 at = p.getEyePosition().add(way.scale(0.4 + random.nextDouble() * 0.5 * to.length())).add(0, -0.15, 0);
                    server.sendParticles(holding ? ModParticles.FLAKE.get() : ModParticles.BREATH.get(), at.x, at.y, at.z, 0, way.x, way.y, way.z, 0.35);
                }
                if (to.length() > 2.5 && p.onGround()) {
                    p.push(way.x * 0.022, 0, way.z * 0.022);
                    p.hurtMarked = true;
                }
                Chill.add(p, 0.006f);
                if (GasMask.filters(p)) continue;
                Stamina.steal(p, holding ? 0.004f : 0.020f);
                p.setAirSupply(Math.max(0, p.getAirSupply() - (holding ? 7 : 14)));
                if (p.getAirSupply() == 0 && t % 12 == 0 && p.getHealth() > 2) { // nothing left in them
                    p.invulnerableTime = 0;
                    if (p.hurt(damageSources().mobAttack(this), 2)) gore(p, 0.05f);
                }
            }
        }
        if (t < INHALE_TICKS) return;
        inhaleDone();
        enter(State.CHASE);
    }

    private void inhaleDone() {
        inhaleIn = 230 + random.nextInt(120);
        held.clear();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (sweepIn > 0) sweepIn--;
        if (slamIn > 0) slamIn--;
        if (inhaleIn > 0) inhaleIn--;
        if (angry > 0) angry--;
        if (state() == State.CHASE && onGround() && tickCount % 7 == 0) Rime.freeze((ServerLevel) level(), blockPosition(), 0.3f);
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
            Vec3 at = toWorld(0, 0, 1.18);
            p.moveTo(at.x, getY() + 0.05, at.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
            if (p.isAlive()) { // a totem, or something else that would not have it
                throwOff(p);
                return;
            }
            ending = Ending.begin(Ending.Kind.SHATTER, this, p);
            setTarget(null);
        }
        if (ending != null && !ending.over()) return;
        ending = null;
        sated = 300;
        trail = null;
        setTarget(null);
        enter(State.ROAM);
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case REST -> new Vec3(0, 0.75, 0.75);
            case CHASE -> new Vec3(0, 1.70, 0.85);
            case SLAM -> stateTicks > SLAM_LANDS - 3 && stateTicks < SLAM_TICKS - 6 ? new Vec3(0, 1.10, 1.05) : new Vec3(0, 2.1, 0.4);
            case INHALE -> new Vec3(0, 1.98, 0.55);
            default -> new Vec3(0, 1.98, 0.60);
        };
    }

    @Override
    public Vec3 chestAt() {
        return state() == State.REST ? toWorld(0, 0.6, 0) : toWorld(0, 1.45, state() == State.CHASE ? 0.3 : 0.1);
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.27, open = state() == State.INHALE && stateTicks >= INHALE_FROM - 4 && stateTicks <= INHALE_TO;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, head && open ? 1.2f : crusted() ? 0.25f : 0.8f);
        return head ? open ? 1.5f : crusted() ? 0.85f : 1.05f : crusted() ? 0.62f : 0.9f;
    }

    private void chips(int count, double spread) {
        if (level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.RIME.get().defaultBlockState()), getX(), getY() + (state() == State.REST ? 0.7 : 1.4), getZ(), count, spread * 0.6, spread * 0.6, spread * 0.6, 0.15);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FREEZING)) return false;
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 2.5f;
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (source.getEntity() instanceof Player) angry = 200;
        if (crusted()) chips(4, 0.7);
        if (crusted() && getHealth() < getMaxHealth() * CRUST) { // all of it at once
            entityData.set(CRUSTED, false);
            chips(120, 1.6);
            playSound(ModSounds.FROST_BREAK.get(), 2.6f, 1);
            if (state() != State.KILL && state() != State.HOLD && state() != State.REST && !isNoAi()) {
                Prompts.cancel(this);
                if (state() == State.INHALE) inhaleDone();
                enter(State.DAZED);
            }
        }
        if (state() == State.INHALE && (choked += before - getHealth()) > CHOKES && !isNoAi()) {
            Prompts.cancel(this);
            inhaleDone();
            playSound(ModSounds.FROST_HURT.get(), 1.8f, 0.85f);
            enter(State.DAZED);
        }
        return hit;
    }

    /** It may stand up under a low roof, and the cold is its own. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    // ------------------------------------------------------------------ the rest

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return state() == State.REST ? ModSounds.FROST_SLEEP.get() : super.getAmbientSound();
    }

    /** The tails are as long as the rest of it. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3.4, 1.8, 3.4);
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return level().getDifficulty() == Difficulty.PEACEFUL;
    }
}
