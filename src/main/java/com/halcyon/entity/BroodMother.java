package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.hunt.Stamina;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A mini boss. She was a prisoner, and above the waist she still is. She sleeps in the middle of a room full of the others, who are
 * alive and have her young in them. When she calls, they hatch, one after another. When nobody is left to hatch she lays more
 * herself, and what has hatched gets into any body that is lying about, and makes that into more of them.
 * Shoot what she drags behind her. When it bursts, what was in it comes out at once, and she has nothing left to slow her down.
 */
public class BroodMother extends Butcher {
    public static final ResourceKey<DamageType> HOLLOWED = damage("hollowed");

    /** What is known about a place where one was put. */
    public enum Nest { NONE, ALIVE, DEAD }

    /** In blocks: how far from where she sleeps she hunts, and how far while she is being shot at. */
    private static final double HOME = 24, ANGRY = 40;
    /** It bursts when she has less than this much of her health. */
    private static final float BURSTS = 0.5f;
    // the same as in art/creatures/brood.py
    private static final int RISE_TICKS = 56, CALL_TICKS = 70, CALL_FROM = 14, CALL_TO = 56, HURTS = 28, LAY_TICKS = 60;
    private static final int[] BIRTHS = {21, 31, 41};
    private static final double CALL_REACH = 9;
    /** This much hurt before the first of them has heard her stops the call. */
    private static final float CHOKES = 26;
    private static final int[] HEARD = {30, 44, 55};

    private static final EntityDataAccessor<Boolean> FULL = SynchedEntityData.defineId(BroodMother.class, EntityDataSerializers.BOOLEAN);

    private final BroodPart[] parts;
    @Nullable private BlockPos home, nest;
    private final Set<UUID> covered = new HashSet<>();
    private float homeYaw, choked;
    private int callIn = 60, angry;
    private boolean begun;
    @Nullable private Ending ending;

    public BroodMother(EntityType<? extends BroodMother> type, Level level) {
        super(type, level);
        xpReward = 80;
        parts = new BroodPart[] {new BroodPart(this)};
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 420).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    // ------------------------------------------------------------------ her room

    /**
     * Puts her asleep in the middle of a room, with the prisoners round her. For building the world, and safe to call as often as
     * anyone likes: where one has been put already, alive or dead, nothing happens and this gives null.
     */
    @Nullable
    public static BroodMother nest(ServerLevel level, BlockPos pos, float yaw) {
        Nests nests = Nests.get(level);
        if (nests.at(pos) != Nest.NONE || level.getDifficulty() == Difficulty.PEACEFUL) return null;
        BroodMother m = new BroodMother(ModEntities.BROOD_MOTHER.get(), level);
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        m.setYBodyRot(yaw);
        m.setYHeadRot(yaw);
        m.settle();
        m.nest = pos.immutable();
        if (!level.addFreshEntity(m)) return null;
        nests.set(pos, Nest.ALIVE);
        int placed = 0;
        for (double[] at : new double[][] {{6.2, 3.6}, {-6.2, -3.8}, {3.8, -6.3}, {-3.6, 6.4}, {-6.4, 4.2}, {6.3, -4.4}, {4.0, 6.5}, {-4.2, -6.2}}) { // never in the middle of a wall, where the doors are
            BlockPos to = BlockPos.containing(m.getX() + at[0], pos.getY(), m.getZ() + at[1]);
            if (placed == 6 || !free(level, to)) continue;
            Host.prisoner(level, to.getBottomCenter(), (float) (Mth.atan2(at[1], at[0]) * Mth.RAD_TO_DEG) + 90 + (level.random.nextFloat() - 0.5f) * 50);
            placed++;
        }
        return m;
    }

    /** Whether there is one here, or was one. */
    public static Nest nested(ServerLevel level, BlockPos pos) {
        return Nests.get(level).at(pos);
    }

    /** For when this dimension gets a new layout: nothing in it has ever happened. */
    public static void forget(ServerLevel level) {
        Nests.get(level).clear();
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() && p.distManhattan(at) < 2) return false;
        return level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP);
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
        builder.define(FULL, true);
    }

    /** Whether what she drags behind her is still whole. */
    public boolean full() {
        return entityData.get(FULL);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Full", full());
        if (nest != null) tag.put("Nest", NbtUtils.writeBlockPos(nest));
        if (home == null) return;
        tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putFloat("HomeYaw", homeYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Full")) entityData.set(FULL, tag.getBoolean("Full"));
        NbtUtils.readBlockPos(tag, "Nest").ifPresent(at -> nest = at);
        NbtUtils.readBlockPos(tag, "Home").ifPresent(at -> {
            home = at;
            homeYaw = tag.getFloat("HomeYaw");
        });
        begun = home != null || tag.contains("Pose");
        if (home != null && !tag.contains("Pose")) super.enter(State.REST); // whoever she was after is not here any more
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !begun) settle();
        if (!level().isClientSide && home == null) {
            home = blockPosition();
            homeYaw = getYRot();
        }
        super.tick();
        for (BroodPart part : parts) {
            Vec3 old = part.position(), at = bellyAt();
            part.full(full());
            part.setPos(at.x, at.y - part.getBbHeight() / 2, at.z);
            part.xo = part.xOld = old.x;
            part.yo = part.yOld = old.y;
            part.zo = part.zOld = old.z;
        }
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
    public BroodPart[] getParts() {
        return parts;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ------------------------------------------------------------------ what she does

    @Nullable @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 18; }
    @Override protected int strikeLands() { return 9; }
    @Override protected double strikeReach() { return 1.5; }
    @Override protected ResourceKey<DamageType> death() { return HOLLOWED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.BROOD_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.BROOD_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.BROOD_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.BROOD_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.BROOD_DEATH.get(); }

    /** Nothing gets her straight out of her sleep. She has to get up first. */
    @Override
    protected void enter(State state) {
        if (state() == State.REST && (state == State.CHASE || state == State.SEARCH)) state = State.REVEAL;
        if (state == State.STRIKE && state() == State.CHASE && more(70) instanceof State more) state = more; // with somebody right against her she would only ever claw
        if (state == State.REVEAL) playSound(ModSounds.BROOD_WAKE.get(), 2.8f, 0.97f + random.nextFloat() * 0.06f);
        choked = 0;
        covered.clear();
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
        if (fromHome(position()) > 1.8) {
            go(home.getBottomCenter(), 0.75);
            if (stateTicks < 600) return;
            home = blockPosition(); // she cannot get back, so she lives here now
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
                if (p != null && stateTicks > 24) face(p.position(), 7);
                if (stateTicks >= RISE_TICKS) enter(p == null ? State.ROAM : State.CHASE);
            }
            case INHALE -> call(p);
            case SLAM -> lay();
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
        if (getHealth() < getMaxHealth() && stateTicks % 20 == 0 && full()) heal(2);
        if (sated > 0 || stateTicks < 20 || stateTicks % 5 != 0) return;
        Player p = nearest(4.2, true);
        if (p != null) wake(p);
    }

    /** Without what was behind her she is as quick as they are. */
    private double speed() {
        return full() ? Pursuit.HEAVY : 6.6;
    }

    /** How she would get more of them, if it is this many ticks past the time for it, or null if she would not. */
    @Nullable
    private State more(int late) {
        if (callIn > -late || !onGround() || getTarget() == null || Prompts.frozen(getTarget())) return null;
        int about = Crawler.about(level(), position());
        if (about < 7 && !asleep().isEmpty()) return State.INHALE;
        if (full() && about < 5) return State.SLAM;
        callIn = 40 - late; // or looks again
        return null;
    }

    /** The ones who could still hatch, nearest to whoever she is after first. */
    private List<Host> asleep() {
        List<Host> all = new ArrayList<>(level().getEntitiesOfClass(Host.class, getBoundingBox().inflate(20, 6, 20), h -> h.isAlive() && h.waiting()));
        Vec3 by = getTarget() == null ? position() : getTarget().position();
        all.sort(Comparator.comparingDouble(h -> h.position().distanceToSqr(by)));
        return all;
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        if (!allowed(target)) {
            setTarget(null);
            trail = null;
            enter(State.ROAM);
            return;
        }
        State more = seen && gap > 1.8 ? more(0) : null;
        if (more != null) {
            enter(more);
            return;
        }
        go(Pursuit.cutOff(this, target, speed()), Pursuit.pace(this, target, speed()));
    }

    /** She calls them, and they come out. Anyone near her who is not down on the floor with their arms round their head feels it, and anyone who hurts her enough before they have heard her stops it. */
    private void call(@Nullable Player target) {
        getNavigation().stop();
        int t = stateTicks;
        if (target != null) face(target.position(), t < CALL_FROM ? 10 : 1.5f);
        if (t == 4) playSound(ModSounds.BROOD_CALL.get(), 3.4f, 1);
        for (Player p : level().players()) // as late as is fair, so that it ends when it starts to hurt
            if (t == Math.max(2, HURTS - 1 - Prompts.window(p, 20)) && prey(p) && distanceTo(p) < CALL_REACH && Prompts.free(p)) Prompts.press(p, this, Prompts.Action.SNEAK, HURTS - 1 - t, false, "ears", ok -> {
                if (ok) covered.add(p.getUUID());
            });
        if (t == HURTS) for (Player p : level().players()) {
            if (!prey(p) || distanceTo(p) > CALL_REACH || covered.contains(p.getUUID()) || p.isCrouching()) continue;
            p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 110, 0, false, false), this);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, false), this);
            Stamina.steal(p, 0.35f);
            gore(p, 0.08f);
        }
        for (int i = 0; i < HEARD.length; i++) if (t == HEARD[i] && (i < 2 || !full())) { // the angrier she is, the more of them hear it
            List<Host> all = asleep();
            if (!all.isEmpty()) all.getFirst().call(this);
        }
        if (t < CALL_TICKS) return;
        callIn = 260 + random.nextInt(120);
        enter(State.CHASE);
    }

    /** Out of herself, for as long as there is something in there. */
    private void lay() {
        getNavigation().stop();
        int t = stateTicks;
        if (t == 4) playSound(ModSounds.BROOD_LAY.get(), 2.2f, 1);
        for (int b : BIRTHS) if (t == b && Crawler.room(level(), position())) {
            Vec3 at = toWorld(random.nextGaussian() * 0.15, 0.25, -2.3), out = toWorld(random.nextGaussian() * 0.6, 0, -3).subtract(toWorld(0, 0, -2)).normalize();
            Crawler.hatch((ServerLevel) level(), at, yBodyRot + 180, out.scale(0.22).add(0, 0.1, 0));
            Blood.burst((ServerLevel) level(), at, out.add(0, 0.2, 0), 9, Blood.Kind.RED);
        }
        if (t < LAY_TICKS) return;
        callIn = 300 + random.nextInt(120);
        enter(State.CHASE);
    }

    /** All of it at once. */
    private void burst() {
        ServerLevel server = (ServerLevel) level();
        Vec3 at = bellyAt();
        entityData.set(FULL, false);
        playSound(ModSounds.BROOD_BURST.get(), 3f, 1);
        for (int i = 0; i < 9; i++) Blood.burst(server, at.add(random.nextGaussian() * 0.4, random.nextGaussian() * 0.3, random.nextGaussian() * 0.4), new Vec3(random.nextGaussian(), 0.5 + random.nextDouble() * 0.5, random.nextGaussian()), 22, Blood.Kind.RED);
        for (int i = 0; i < 4 && Crawler.room(server, at); i++) {
            double a = (i + random.nextDouble() * 0.6) * Mth.HALF_PI;
            Crawler.hatch(server, at.add(Math.cos(a) * 0.4, -0.2, Math.sin(a) * 0.4), (float) (a * Mth.RAD_TO_DEG) - 90, new Vec3(Math.cos(a) * 0.26, 0.24, Math.sin(a) * 0.26));
        }
        for (Player p : server.players()) if (p.distanceToSqr(at) < 20) gore(p, 0.5f);
        callIn = Math.max(callIn, 120);
        if (state() == State.KILL || state() == State.HOLD || isNoAi()) return;
        Prompts.cancel(this);
        enter(state() == State.REST ? State.REVEAL : State.DAZED);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        callIn--;
        if (angry > 0) angry--;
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
            Vec3 at = toWorld(0, 0, Ending.HELD);
            p.moveTo(at.x, getY() + 0.05, at.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
            if (p.isAlive()) { // a totem, or something else that would not have it
                throwOff(p);
                return;
            }
            ending = Ending.begin(Ending.Kind.BROOD, this, p);
            setTarget(null);
        }
        if (ending != null && !ending.over()) return;
        ending = null;
        sated = 260;
        trail = null;
        setTarget(null);
        enter(State.ROAM);
    }

    /** Whoever was in the room has nobody to listen to any more, and what has hatched does not last long without her. */
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server) {
            if (nest != null) Nests.get(server).set(nest, Nest.DEAD);
            for (Crawler c : server.getEntitiesOfClass(Crawler.class, getBoundingBox().inflate(40))) c.orphan();
        }
        super.die(source);
    }

    /** Peaceful difficulty takes her away, and does not kill her. */
    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.DISCARDED && nest != null && level() instanceof ServerLevel server && isAlive()) Nests.get(server).set(nest, Nest.NONE);
        super.remove(reason);
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case REST -> new Vec3(0, 0.95, 0.75);
            case CHASE -> new Vec3(0, 2.05, 0.55);
            case INHALE -> new Vec3(0, 2.2, 0.05);
            case SLAM -> new Vec3(0, 1.95, 0.55);
            default -> new Vec3(0, 2.18, 0.28);
        };
    }

    @Override
    public Vec3 chestAt() {
        return state() == State.REST ? toWorld(0, 0.9, 0.2) : toWorld(0, 1.62, 0);
    }

    /** The middle of what she carries them in. */
    public Vec3 bellyAt() {
        return toWorld(0, state() == State.REST ? 0.72 : 0.78, full() ? -1.40 : -1.0);
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.24, belly = !head && full() && miss(bellyAt(), from, dir) < 0.85 && miss(bellyAt(), from, dir) < miss(chestAt(), from, dir) + 0.35;
        Blood.aim(this, head ? headAt() : belly ? bellyAt() : chestAt(), from, dir, belly ? 1.3f : 0.8f);
        return head ? 1.1f : belly ? 1 : full() ? 0.62f : 0.9f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 1.6f;
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (source.getEntity() instanceof Player) angry = 200;
        if (full() && getHealth() < getMaxHealth() * BURSTS) burst();
        if (state() == State.INHALE && stateTicks < HEARD[0] && (choked += before - getHealth()) > CHOKES && !isNoAi()) {
            Prompts.cancel(this);
            callIn = 170 + random.nextInt(60);
            playSound(ModSounds.BROOD_HURT.get(), 2f, 0.85f);
            enter(State.DAZED);
        }
        return hit;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || super.isInvulnerableTo(source);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return state() == State.REST ? ModSounds.BROOD_SLEEP.get() : super.getAmbientSound();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3, 1, 3);
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return level().getDifficulty() == Difficulty.PEACEFUL;
    }
}
