package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the four on every fifth floor have in common, and nothing about how they look or fight: there is one to a layout, it is made of
 * several parts that can be hit, it takes hold of people, and it is never pushed about.
 */
public abstract class Titan extends Monster {
    public static final byte EVENT_FLINCH = 78;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Titan.class, EntityDataSerializers.INT);
    /** Whoever is being held. */
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(Titan.class, EntityDataSerializers.INT);

    private final TitanPart[] parts;
    protected final Set<UUID> hostile = new HashSet<>();
    protected int stateTicks;
    /** Those who came first have seen it wake. */
    protected boolean shown;
    @Nullable protected BlockPos place;
    @Nullable protected ServerPlayer held;
    private float grip, facing;
    private int gripped, flinches;

    /** Only used on the client. */
    public Object clientAnimation;
    public int clientStateAge = 1000, clientFlinchAge = 1000;

    protected Titan(EntityType<? extends Titan> type, Level level, int count) {
        super(type, level);
        parts = new TitanPart[count];
        for (int i = 0; i < count; i++) parts[i] = new TitanPart(this, i);
        setId(ENTITY_COUNTER.getAndAdd(count + 1) + 1);
        xpReward = 300;
        setPersistenceRequired();
        noCulling = true;
    }

    // ------------------------------------------------------------------ one to a layout

    /** What the ones there have been are written down under. */
    protected abstract String book();

    /** Puts one there, unless this layout has had it already. May be called as often as wanted. */
    @Nullable
    protected static <T extends Titan> T keep(ServerLevel level, BlockPos pos, float yaw, Function<ServerLevel, T> make) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return null;
        T one = make.apply(level);
        Casts all = Casts.get(level, one.book());
        if (all.near(pos, com.halcyon.lift.Lift.below(level) ? 900 : 48)) return null;
        one.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        one.setYBodyRot(yaw);
        one.setYHeadRot(yaw);
        one.place = pos.immutable();
        one.placed();
        if (!level.addFreshEntity(one)) return null;
        all.set(pos, true);
        return one;
    }

    /** It has been given its place, and is not in the world yet. */
    protected void placed() {}

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
        builder.define(HELD, -1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    protected int stateIndex() {
        return entityData.get(STATE);
    }

    protected void enter(Enum<?> state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    /** For the tests, and for looking at it with NoAI. */
    public abstract Enum<?> state();

    protected abstract Enum<?>[] states();

    /** For the tests: where to aim, and what else there is to say about it. */
    public Vec3 aimed(Vec3 from) {
        return getBoundingBox().getCenter();
    }

    public String about() {
        return "";
    }

    @Nullable
    public Entity held() {
        int id = entityData.get(HELD);
        return id < 0 ? null : level().getEntity(id);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (place != null) tag.put("Place", NbtUtils.writeBlockPos(place));
        tag.putBoolean("Shown", shown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        NbtUtils.readBlockPos(tag, "Place").ifPresent(at -> place = at);
        shown = tag.getBoolean("Shown");
        for (Enum<?> s : states()) if (s.name().equals(tag.getString("Pose"))) enter(s);
    }

    @Override public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return true; }
    @Override public TitanPart[] getParts() { return parts; }

    @Override
    public void tick() {
        super.tick();
        arrange();
        if (!level().isClientSide) return;
        clientStateAge++;
        clientFlinchAge++;
    }

    /** Puts every part where it belongs. Both sides. */
    protected abstract void arrange();

    @Override protected void registerGoals() {}

    @Override
    protected void customServerAiStep() {
        stateTicks++;
    }

    // ------------------------------------------------------------------ who it is after

    protected boolean prey(@Nullable Entity e) {
        return e instanceof Player p && Spit.prey(p) && (Infection.get(p) < Infection.KIN || hostile.contains(p.getUUID()));
    }

    protected List<ServerPlayer> about(double range, boolean seen) {
        List<ServerPlayer> all = new ArrayList<>();
        for (ServerPlayer p : ((ServerLevel) level()).players()) if (prey(p) && p.distanceToSqr(this) < range * range && (!seen || sees(p))) all.add(p);
        return all;
    }

    protected boolean sees(LivingEntity e) {
        return clear(getEyePosition(), e.getEyePosition());
    }

    protected boolean clear(Vec3 from, Vec3 to) {
        return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Somebody has made a noise somewhere. */
    public abstract void hear(Vec3 pos, double radius, @Nullable Entity source);

    /** On whoever has their hands in it. */
    protected static void splash(@Nullable ServerPlayer p, float much) {
        if (p != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.halcyon.network.GorePayload(much));
    }

    protected void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
        level().playSound(null, at.x, at.y, at.z, sound, getSoundSource(), volume, pitch * (0.95f + random.nextFloat() * 0.1f));
    }

    // ------------------------------------------------------------------ taking hold of somebody

    protected static boolean loose(ServerPlayer p) {
        return Prompts.free(p) && !Prompts.frozen(p) && !p.isPassenger();
    }

    /** A blow, and whether it got through. Blows alone never kill here, so one that finds nothing left to take counts as well. */
    protected boolean wound(ServerPlayer p, float amount) {
        p.invulnerableTime = 0;
        DamageSource how = damageSources().mobAttack(this);
        return p.hurt(how, amount) || p.isAlive() && p.getHealth() <= 1.01f && !p.isInvulnerableTo(how) && !p.isDamageSourceBlocked(how) && !p.getAbilities().invulnerable;
    }

    /** They cannot get away from now on, other than by what the prompt says. */
    protected void seize(ServerPlayer p, String caption) {
        held = p;
        entityData.set(HELD, p.getId());
        gripped = 0;
        grip = 0;
        facing = p.getYRot();
        p.stopRiding();
        p.playSound(ModSounds.GORE_GRAB.get(), 1.4f, 0.9f);
        Prompts.mashFrozen(p, this, Prompts.Action.JUMP, caption, () -> grip, () -> grip += 0.085f);
    }

    /** Every tick for as long as it holds somebody: 1 they are free, -1 it has them, 0 it is not decided. After the first two it no longer holds them. */
    protected int struggle(int ticks) {
        ServerPlayer p = held;
        if (p == null || !prey(p) || p.level() != level()) {
            release();
            return 1;
        }
        gripped++;
        float swung = Mth.degreesDifferenceAbs(facing, p.getYRot());
        facing = p.getYRot();
        if (swung > 9) grip += Math.min(0.05f, swung / 900);
        grip = Math.max(0, grip - 0.003f);
        if (gripped % 12 == 0) p.playSound(ModSounds.GORE_STRETCH.get(), 0.9f, 1);
        if (grip >= 1) {
            release();
            return 1;
        }
        if (gripped < Prompts.unhurried(p, ticks)) return 0;
        Prompts.miss(this);
        release();
        return -1;
    }

    protected void release() {
        if (held != null) Prompts.cancel(this, held);
        held = null;
        entityData.set(HELD, -1);
    }

    protected static void fling(ServerPlayer p, Vec3 v) {
        p.setDeltaMovement(v);
        p.hurtMarked = true;
    }

    /** The end of them, unless something they carry will not have it. */
    protected boolean finish(ServerPlayer p, ResourceKey<DamageType> how, Ending.Kind scene) {
        Prompts.cancel(this, p);
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(how, this), Float.MAX_VALUE);
        return !p.isAlive() && Ending.begin(scene, this, p) != null;
    }

    // ------------------------------------------------------------------ being hurt

    /** A bullet that has hit it somewhere: how much of it counts. Over 1 is where it hurts most. */
    public abstract float shot(Vec3 from, Vec3 dir);

    protected static boolean bullet(DamageSource source) {
        return source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("tacz")).orElse(false);
    }

    /** One of its parts has been hit by something. For a bullet, shot() has been asked first. */
    boolean struck(int part, DamageSource source, float amount) {
        return hurt(source, amount);
    }

    protected static boolean harmless(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypeTags.IS_FREEZING) || source.getEntity() instanceof Monster;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (harmless(source)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (source.getEntity() instanceof Player p && Spit.prey(p)) {
            hostile.add(p.getUUID());
            provoked(p);
        }
        if (tickCount - flinches > 6) {
            flinches = tickCount;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        return hit;
    }

    protected void provoked(Player by) {
        if (getTarget() == null || random.nextInt(12) == 0) setTarget(by);
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        if (tickCount % 3 == 0) super.playHurtSound(source);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server) {
            Prompts.cancel(this);
            release();
            if (place != null) Casts.get(server, book()).set(place, false);
        }
        super.die(source);
    }

    /** Peaceful difficulty takes it away, and does not kill it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) Prompts.cancel(this);
        if (reason == RemovalReason.DISCARDED && place != null && level() instanceof ServerLevel server && isAlive()) Casts.get(server, book()).remove(place);
        super.remove(reason);
    }

    /** What is left of it stays for a long time. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (!level().isClientSide && deathTime > 20 * 60 * 15 && !isRemoved()) remove(RemovalReason.KILLED);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public void push(double x, double y, double z) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override protected boolean isSunBurnTick() { return false; }
    @Override protected float getSoundVolume() { return 2.2f; }
    @Override public boolean canAttack(LivingEntity target) { return target instanceof Player && super.canAttack(target); }
}
