package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Prop;
import com.halcyon.deco.StorageEntity;
import com.halcyon.facility.Lodgings;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Somebody who hid in a locker once and was never let out. As long as nobody opens the door there is nothing here: only a mark on the
 * locker (see {@link StorageEntity#lodge}), so nothing can show it on a map. Whoever opens it is pulled in, legs first, and goes further in all
 * the time. Others can take hold of them and pull. Alone, they have to do it themselves. It never leaves its locker except for another one.
 */
public class Lodger extends Monster {
    public enum State {
        /** Folded up in there. Only for looking at it. */
        SLEEP,
        /** It has hold of someone, and is bringing them in. */
        GRAB,
        HOLD,
        /** They are all the way in. */
        GULP,
        /** It hangs out of the door and feels about for what it had. */
        REEL,
        /** Back in, and gone. */
        HIDE
    }

    /** Ticks. The clips in art/creatures/lodger.py have the same times. */
    public static final int GRAB = 10, GULP = 40, HIDE = 16;
    /** Its open middle and the way out of it, from the middle of the floor of the locker: left, up, forward. */
    public static final Vec3 MAW = new Vec3(0, 1.02, 0.16), OUT = new Vec3(0, 0.34, 0.94);
    /** It stands this far in front of the middle of the locker, for whoever shoots at it to hit it and not the locker. */
    public static final double AHEAD = 0.35;
    public static final byte EVENT_FLINCH = 76, EVENT_PULLED = 77;
    public static final ResourceKey<DamageType> FOLDED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("folded"));

    private static final float START = 0.4f, SINK = 0.6f / 360, PULL = 0.022f;
    private static final int ROBBED = 60, FLUSHED = 80;
    /** How near somebody has to be to be any help. */
    private static final double HELP = 48, REACH = 3.4;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Lodger.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DEEP = SynchedEntityData.defineId(Lodger.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Lodger.class, EntityDataSerializers.VECTOR3);

    @Nullable private BlockPos home;
    private int stateTicks, reels, ask, round, flinchCooldown;
    private boolean lettingGo;
    private final Set<ServerPlayer> pulling = new HashSet<>();
    @Nullable private Ending ending;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge = 1000, clientPullAge = 1000;
    private float shownDeep = START, shownDeepOld = START;

    public Lodger(EntityType<? extends Lodger> type, Level level) {
        super(type, level);
        xpReward = 25;
        noPhysics = true;
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    // ------------------------------------------------------------------ out of the locker

    /** The door has been opened on it. Whoever did it is in reach. */
    public static boolean take(StorageEntity locker, ServerPlayer who) {
        if (!prey(who)) return false;
        Lodger l = appear(locker, State.GRAB);
        if (l == null) return false;
        l.grab(who);
        return true;
    }

    /** Somebody has shot at the locker, or hit it. */
    public static void flush(StorageEntity locker) {
        Lodger l = appear(locker, State.REEL);
        if (l == null) return;
        l.reels = FLUSHED;
        l.playSound(ModSounds.LODGER_SHRIEK.get(), 1.6f, 1);
    }

    @Nullable
    private static Lodger appear(StorageEntity locker, State state) {
        if (!(locker.getLevel() instanceof ServerLevel level) || level.getDifficulty() == Difficulty.PEACEFUL) return null;
        Lodger l = ModEntities.LODGER.get().create(level);
        if (l == null) return null;
        Direction out = locker.getBlockState().getValue(Prop.FACING);
        Vec3 at = Vec3.atBottomCenterOf(locker.getBlockPos()).add(out.getStepX() * AHEAD, 0, out.getStepZ() * AHEAD);
        l.moveTo(at.x, at.y, at.z, out.toYRot(), 0);
        l.yBodyRot = l.yHeadRot = l.yBodyRotO = l.yHeadRotO = out.toYRot();
        l.home = locker.getBlockPos();
        l.enter(state);
        locker.out = l;
        level.addFreshEntity(l);
        l.playSound(ModSounds.LODGER_DOOR.get(), 1.5f, l.pitch());
        return l;
    }

    @Nullable
    public StorageEntity locker() {
        BlockPos at = home != null ? home : BlockPos.containing(toWorld(new Vec3(0, 0.1, 0)));
        return level().getBlockEntity(at) instanceof StorageEntity s && s.kind() == com.halcyon.deco.Storage.Kind.LOCKER ? s : null;
    }

    private static boolean prey(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !Infection.immune(p) && Infection.get(p) < Infection.KIN && !p.isPassenger();
    }

    /** It is not in this one any more. */
    private void leave(int quiet) {
        StorageEntity s = locker();
        if (s != null) {
            s.lodge(false);
            s.out = null;
        }
        if (level() instanceof ServerLevel server) Lodgings.quiet(server, blockPosition(), quiet);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.SLEEP.ordinal());
        builder.define(DEEP, START);
        builder.define(FROM, new Vector3f(0, 0, 1.4f));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s); // to look at it with NoAI
        if (tag.contains("Deep")) entityData.set(DEEP, tag.getFloat("Deep"));
    }

    @Override
    protected void registerGoals() {}

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    @Nullable
    public Player victim() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** How far in they are: 0 is out, 1 is eaten. */
    public float deep(float partial) {
        return level().isClientSide ? Mth.lerp(partial, shownDeepOld, shownDeep) : entityData.get(DEEP);
    }

    private void slide(float by) {
        entityData.set(DEEP, Mth.clamp(entityData.get(DEEP) + by, 0, 1));
    }

    /** Where they stood when they opened it, from the middle of the floor of the locker. */
    public Vector3f from() {
        return entityData.get(FROM);
    }

    /** 0 to 1: how far they have been brought to it. */
    public float brought(float partial) {
        return state() != State.GRAB ? 1 : Tearing.ramp((level().isClientSide ? clientStateAge - 1 + partial : stateTicks), 3, GRAB);
    }

    /** How far along the way out the hips of someone this far in are. */
    public static float hips(float deep) {
        return 0.45f - 1.2f * deep;
    }

    /** Whether the door stands open, for the locker on the client. */
    private boolean opens() {
        if (!isAlive()) return deathTime < 90;
        return switch (state()) {
            case SLEEP -> false;
            case GRAB, HOLD, REEL -> true;
            case GULP -> clientStateAge < Ending.DOOR_SHUT || clientStateAge > Ending.DOOR_OPEN && clientStateAge < Ending.DOOR_LAST;
            case HIDE -> clientStateAge < 8;
        };
    }

    /** A point given from the middle of the floor of the locker as left, up, forward. */
    public Vec3 toWorld(Vec3 p) {
        return position().add(p.subtract(0, 0, AHEAD).yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    private Vec3 toLocal(Vec3 world) {
        return world.subtract(position()).yRot(yBodyRot * Mth.DEG_TO_RAD).add(0, 0, AHEAD);
    }

    private float pitch() {
        return 0.94f + random.nextFloat() * 0.12f;
    }

    // ------------------------------------------------------------------ what it does

    @Override
    protected void customServerAiStep() {
        stateTicks++;
        StorageEntity s = locker();
        if (s == null || home == null) { // its locker is gone, and so is it
            letGo(true);
            discard();
            return;
        }
        Player p = victim();
        switch (state()) {
            case SLEEP -> enter(State.HIDE);
            case GRAB -> {
                if (p == null) robbed();
                else if (stateTicks >= GRAB) {
                    enter(State.HOLD);
                    playSound(ModSounds.GORE_CRUNCH.get(), 1.4f, 1.1f);
                    playSound(ModSounds.ENDING_SQUELCH.get(), 1.6f, 0.9f);
                    Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.6f, 1.05f);
                    bite(p, 3);
                    ask = 24;
                }
            }
            case HOLD -> hold(p);
            case GULP -> {
                if (ending != null ? ending.age() < Ending.Kind.FOLD.length - 4 && !ending.over() : stateTicks < 60) return;
                leave(20 * 180);
                discard();
            }
            case REEL -> {
                if (stateTicks % 26 == 4) playSound(ModSounds.LODGER_GROAN.get(), 1.4f, 1.1f);
                if (stateTicks < reels) return;
                enter(State.HIDE);
                playSound(ModSounds.LODGER_SHRIEK.get(), 0.9f, 1.25f);
            }
            case HIDE -> {
                if (stateTicks == 9) playSound(ModSounds.LODGER_DOOR.get(), 1.6f, 0.8f);
                if (stateTicks < HIDE + 4) return;
                leave(20 * 60);
                discard();
            }
        }
    }

    private void grab(ServerPlayer p) {
        p.stopSleeping();
        p.stopUsingItem();
        p.closeContainer();
        Vec3 at = toLocal(p.position());
        entityData.set(FROM, new Vector3f((float) Mth.clamp(at.x, -4, 4), (float) Mth.clamp(at.y, -2, 2), (float) Mth.clamp(at.z, 0.6, 5)));
        entityData.set(DEEP, START);
        p.startRiding(this, true);
        playSound(ModSounds.LODGER_SHRIEK.get(), 1.8f, 1);
        playSound(ModSounds.GORE_GRAB.get(), 1.6f, 0.9f);
    }

    private void hold(@Nullable Player p) {
        if (p == null || !p.isAlive()) {
            robbed();
            return;
        }
        boolean alone = true;
        for (Player other : level().players()) {
            if (other == p || !other.isAlive() || other.isSpectator() || Infection.get(other) >= Infection.KIN || other.distanceToSqr(this) > HELP * HELP || Math.abs(other.getY() - getY()) > 12) continue;
            alone = false;
            if (!(other instanceof ServerPlayer friend)) continue;
            boolean can = reaches(friend);
            if (pulling.contains(friend)) {
                if (can) continue;
                pulling.remove(friend);
                Prompts.cancel(this, friend);
            } else if (can && Prompts.free(friend)) {
                pulling.add(friend);
                Prompts.mash(friend, this, Prompts.Action.USE, "pull", () -> 1 - entityData.get(DEEP), () -> pull(friend));
            } else if (stateTicks % 50 == 1) friend.displayClientMessage(Component.translatable("halcyon.lodger.help", p.getDisplayName()), true);
        }
        pulling.removeIf(f -> f.isRemoved() || !f.isAlive());
        if (stateTicks % 34 == 20) playSound(random.nextBoolean() ? ModSounds.LODGER_GROAN.get() : ModSounds.STOMACH_GULP.get(), 1.4f, pitch());
        if (stateTicks % 70 == 40) Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, pitch());
        if (--ask <= 0 && Prompts.free(p)) ask(p, alone);
        if (entityData.get(DEEP) <= 0) {
            robbed();
            return;
        }
        slide(SINK);
        if (entityData.get(DEEP) >= 1) swallow(p);
    }

    /** Near enough to get hold of them, and turned to them. */
    private boolean reaches(ServerPlayer friend) {
        if (friend.isPassenger()) return false;
        Vec3 them = toWorld(MAW.add(OUT.scale(0.7))), eye = friend.getEyePosition(), to = them.subtract(eye);
        return to.length() < REACH && (to.length() < 1.2 || to.normalize().dot(friend.getViewVector(1)) > 0.55);
    }

    private void pull(ServerPlayer friend) {
        if (state() != State.HOLD || !reaches(friend)) return;
        slide(-PULL);
        level().broadcastEntityEvent(this, EVENT_PULLED);
        if (random.nextInt(4) == 0) playSound(random.nextInt(3) == 0 ? ModSounds.GORE_STRETCH.get() : ModSounds.ENDING_SQUELCH.get(), 1.1f, pitch());
    }

    /** What they can do about it themselves. With others about it only gains them time. */
    private void ask(Player p, boolean alone) {
        ask = 60;
        java.util.function.Consumer<Boolean> done = ok -> {
            if (state() != State.HOLD || p.getVehicle() != this) return;
            ask = alone ? 16 : 26;
            if (ok) {
                if (alone) slide(-0.19f);
                else if (entityData.get(DEEP) > 0.3f) slide(-Math.min(0.08f, entityData.get(DEEP) - 0.3f));
                playSound(ModSounds.ENDING_SQUELCH.get(), 1.2f, pitch());
                level().broadcastEntityEvent(this, EVENT_FLINCH);
                return;
            }
            slide(0.08f);
            playSound(ModSounds.STOMACH_GULP.get(), 1.4f, 1.1f);
            Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, pitch());
            bite(p, 2);
        };
        if (round++ % 3 == 1) Prompts.timing(p, this, Prompts.Action.JUMP, Prompts.window(p, 32), 0.52f, 0.78f, "ribs", done::accept);
        else Prompts.press(p, this, random.nextBoolean() ? Prompts.Action.LEFT : Prompts.Action.RIGHT, Prompts.window(p, 25), true, "frame", done::accept);
    }

    /** Ribs. They never finish anyone. */
    private void bite(Player p, float damage) {
        damage = Math.min(damage, p.getHealth() + p.getAbsorptionAmount() - 1);
        if (damage < 0.5f) return;
        p.invulnerableTime = 0;
        if (!p.hurt(InnerHarm.of(FOLDED, this), damage)) return;
        Blood.hit(p, toWorld(MAW.add(OUT.scale(0.3))), new Vec3(0, -0.4, 0), 9, Blood.Style.BURST);
        if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(0.2f));
    }

    /** They have been taken away from it. */
    private void robbed() {
        Player p = victim();
        letGo(true);
        reels = ROBBED;
        enter(State.REEL);
        playSound(ModSounds.LODGER_SHRIEK.get(), 1.9f, 0.9f);
        if (p != null) {
            playSound(ModSounds.GORE_TEAR.get(), 1.2f, 1.2f);
            Ending.voice(this, ModSounds.ENDING_GASP.get(), 1.6f, 1);
        }
    }

    private void swallow(Player p) {
        Prompts.miss(this);
        pulling.clear();
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(FOLDED, this), (p.getMaxHealth() + p.getAbsorptionAmount()) * 20);
        if (p.isAlive()) { // something they had with them would not have it
            robbed();
            return;
        }
        letGo(false);
        Vec3 out = toWorld(new Vec3(0, 0.1, Ending.LOCKER));
        p.moveTo(out.x, out.y, out.z);
        ending = Ending.begin(Ending.Kind.FOLD, this, p);
        enter(State.GULP);
        playSound(ModSounds.STOMACH_GULP.get(), 2, 0.8f);
    }

    private static final String SPARED = "HalcyonLodgerSpared";

    private void letGo(boolean alive) {
        if (alive && victim() != null) victim().getPersistentData().putLong(SPARED, level().getGameTime() + 40);
        if (level().isClientSide) return;
        Prompts.cancel(this);
        pulling.clear();
        Player p = victim();
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
        if (p == null || !alive || !p.isAlive() || p.isRemoved()) return;
        Vec3 eye = toWorld(new Vec3(0, 0.7, 0.6)), ahead = Vec3.directionFromRotation(0, yBodyRot);
        double clear = Math.max(0.1, level().clip(new ClipContext(eye, eye.add(ahead.scale(1.4)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation().distanceTo(eye) - 0.4);
        Vec3 at = toWorld(new Vec3(0, 0.05, 0.6 + clear));
        p.teleportTo(at.x, at.y, at.z);
        p.setDeltaMovement(ahead.x * 0.3, 0.2, ahead.z * 0.3);
        p.hurtMarked = true;
        p.fallDistance = 0;
    }

    // ------------------------------------------------------------------ whoever it has

    /** Nobody gets out of this by crouching. */
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Lodger l && !l.level().isClientSide && !l.lettingGo && !l.isRemoved() && l.isAlive()
                && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    /** Leaving the game is one way out, and not into the floor. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof Lodger l) l.robbed();
    }

    /** Nothing else gets at them. A bullet meant for it goes through to it. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        // the rest of the burst that freed them is not for them
        if (event.getSource().getEntity() instanceof Player && event.getEntity() instanceof Player freed && freed != event.getSource().getEntity()
                && freed.level().getGameTime() < freed.getPersistentData().getLong(SPARED)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity().getVehicle() instanceof Lodger l) || event.getSource().is(FOLDED) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        event.setCanceled(true);
        if (!(event.getSource().getEntity() instanceof Player by) || by == event.getEntity()) return;
        l.invulnerableTime = 0;
        l.hurt(event.getSource(), event.getAmount() * 0.85f);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        Vec3 there = MAW.add(OUT.scale(hips(deep(1)) + 0.70)), here = new Vec3(from()).add(0, 1.62, 0);
        Vec3 at = toWorld(here.lerp(there, brought(1)));
        move.accept(rider, at.x, at.y - 1.62, at.z);
        if (rider instanceof LivingEntity e) e.yBodyRot = yBodyRot;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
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
        return toWorld(state() == State.REEL ? new Vec3(0, 1.45, 0.62) : new Vec3(0, 1.66, 0.42));
    }

    public Vec3 bodyAt() {
        return toWorld(new Vec3(0, 1.05, 0.30));
    }

    /** Called for every bullet before its damage is dealt. Gives how much of that damage counts; above 1 for the head. */
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = Swallower.miss(headAt(), from, dir) < 0.22;
        Blood.aim(this, head ? headAt() : bodyAt(), from, dir, 1);
        return head ? 2 : 0.85f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_FALL) || source.getEntity() != null && source.getEntity() == victim()) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (state() == State.HOLD) slide(-Math.min(amount, 20) * 0.004f);
        if (flinchCooldown == 0 && amount >= 3) {
            flinchCooldown = 20;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        return true;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        letGo(true);
        leave(20 * 180);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            letGo(true);
            StorageEntity s = home != null && level().isLoaded(home) ? locker() : null;
            if (s != null && s.out == this) s.out = null;
        }
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 100 && !level().isClientSide && !isRemoved()) {
            ((ServerLevel) level()).sendParticles(ModParticles.HAZE.get(), getX(), getY() + 0.5, getZ(), 14, 0.4, 0.4, 0.4, 0.01);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (flinchCooldown > 0) flinchCooldown--;
        if (!level().isClientSide) return;
        clientFlinchAge++;
        clientStateAge++;
        clientPullAge++;
        shownDeepOld = shownDeep;
        shownDeep = clientStateAge < 2 && state() == State.GRAB ? shownDeepOld = entityData.get(DEEP) : shownDeep + (entityData.get(DEEP) - shownDeep) * 0.35f;
        StorageEntity s = opens() ? locker() : null;
        if (s != null) s.hold();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else if (id == EVENT_PULLED) clientPullAge = 0;
        else super.handleEntityEvent(id);
    }

    /** Its arms, and whoever they are round. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.6);
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Dead, it is no longer in the way of the locker. */
    @Override
    public boolean isPickable() {
        return isAlive() && state() != State.GULP;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.LODGER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.LODGER_DEATH.get();
    }
}
