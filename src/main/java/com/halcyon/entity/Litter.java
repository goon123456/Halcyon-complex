package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.entity.Ward.Slot;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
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
 * The Litter: every dog of the kennels in one, and behind its ribs the man who fed them, who still tells them what to do. They cover him with
 * their bodies. Shoot those off and they hunt as a pack until he whistles; shoot him, and there is nobody left to keep them from each other.
 */
public class Litter extends Walker implements Showing.Staged {
    public enum State { ASLEEP, WAKE, HUNT, BITE, LEAP, SHAKE, SNATCH, PULL, CALL, RAGE }

    /** As in Ward. The first eight are anywhere, the last four lie over the hole in its side, two on each. */
    public static final Slot[] SLOTS = {
            new Slot("chest", 0.27f, 3.07f, 0.53f, 0.16f, -0.22f, 0.96f, 0.14f, 0.97f, 0.20f),
            new Slot("chest", -0.47f, 3.01f, 0.17f, -0.12f, 0.11f, -0.99f, -0.87f, 0.46f, 0.16f),
            new Slot("spine", 0.24f, 3.00f, -0.47f, 0.18f, -0.01f, 0.98f, 0.86f, 0.49f, -0.15f),
            new Slot("pelvis", -0.21f, 2.92f, -1.15f, -0.20f, -0.81f, -0.55f, -0.10f, 0.58f, -0.81f),
            new Slot("arm_l", 0.86f, 2.39f, 0.70f, 0.36f, -0.92f, 0.16f, 0.89f, 0.28f, -0.37f),
            new Slot("arm_r", -0.87f, 2.34f, 0.74f, 0.05f, -0.96f, 0.29f, -1.00f, -0.07f, -0.06f),
            new Slot("thigh_l", 0.70f, 2.05f, -1.32f, 0.25f, 0.92f, 0.30f, 0.82f, -0.04f, -0.57f),
            new Slot("thigh_r", -0.58f, 2.07f, -1.21f, 0.07f, -0.90f, 0.42f, -0.44f, -0.41f, -0.80f),
            new Slot("spine", 0.80f, 2.02f, -0.10f, 0, 0.22f, 0.97f, 1, 0.12f, 0),
            new Slot("spine", -0.80f, 2.02f, -0.16f, 0, 0.18f, 0.98f, -1, 0.12f, 0),
            new Slot("spine", 0.76f, 1.45f, -0.22f, 0, -0.10f, -0.99f, 1, -0.10f, 0),
            new Slot("spine", -0.76f, 1.45f, -0.10f, 0, 0.16f, 0.98f, -1, -0.10f, 0)};
    // the same as in art/creatures/litter.py
    public static final int WAKES = 46, BITES = 26, BIT = 12, LEAPS = 34, LANDED = 22, SHAKES = 44, SNATCHES = 24, GRABS = 12, CALLS = 50;
    private static final int ALL = (1 << SLOTS.length) - 1, MAN = 100;
    /** What one of them is worth to it, what it takes to get one off, and what he can take himself. */
    private static final float EACH = 70, HOLDS = 46, HIS = 420;
    /** Where he sits. */
    private static final Vec3 SEAT = new Vec3(0, 1.75, -0.24);
    public static final ResourceKey<DamageType> QUARTERED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("quartered"));
    private static final EntityDataAccessor<Integer> ON = SynchedEntityData.defineId(Litter.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MANNED = SynchedEntityData.defineId(Litter.class, EntityDataSerializers.BOOLEAN);

    private final float[] pulled = new float[SLOTS.length];
    private float his = HIS;
    private int aimed = -1, attackIn = 30, snatchIn = 120, leapIn = 80, shakeIn = 200, callIn = 300;
    private boolean landed;
    /** Only used on the client: how long he has been quiet. */
    public int clientSilent;

    public Litter(EntityType<? extends Litter> type, Level level) {
        super(type, level, 6);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 2600).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 10)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Nullable
    public static Litter keep(ServerLevel level, BlockPos pos, float yaw) {
        return keep(level, pos, yaw, l -> new Litter(ModEntities.LITTER.get(), l));
    }

    @Override protected String book() { return "halcyon_litters"; }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ON, ALL);
        builder.define(MANNED, true);
    }

    @Override public State state() { return State.values()[stateIndex()]; }
    @Override protected Enum<?>[] states() { return State.values(); }
    public boolean on(int slot) { return (entityData.get(ON) & 1 << slot) != 0; }
    public int on() { return Integer.bitCount(entityData.get(ON)); }
    /** Whether there is still somebody in there who tells them what to do. */
    public boolean manned() { return entityData.get(MANNED); }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("On", entityData.get(ON));
        tag.putFloat("His", his);
        if (state() != State.ASLEEP) tag.putBoolean("Up", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("On")) entityData.set(ON, tag.getInt("On"));
        if (tag.contains("His")) his = tag.getFloat("His");
        entityData.set(MANNED, his > 0);
        if (tag.getBoolean("Up")) enter(his > 0 ? State.HUNT : State.RAGE);
    }

    @Override public String about() { return "on " + on() + " his " + (level().isClientSide ? manned() ? "?" : "0" : his); }

    private boolean down() {
        return state() == State.ASLEEP || state() == State.WAKE && (level().isClientSide ? clientStateAge : stateTicks) < 24;
    }

    @Override
    protected void arrange() {
        TitanPart[] p = getParts();
        if (down()) { // on its side
            p[0].put(box(0.3, 0.7, 0.8, 1.9, 1.4));
            p[1].put(box(0.3, 0.7, -0.3, 1.8, 1.3));
            p[2].put(box(0.3, 0.7, -1.4, 1.7, 1.3));
            for (int i = 3; i < 6; i++) p[i].put(null);
            return;
        }
        p[0].put(box(0, 2.35, 0.8, 1.6, 1.7));
        p[1].put(box(0, 1.9, -0.2, 1.5, 2.1));
        p[2].put(box(0, 2.1, -1.35, 1.4, 1.6));
        p[3].put(box(0, 2.6, 2.05, 1.9, 2.2));
        p[4].put(box(0, 0.7, 0.85, 1.5, 1.4));
        p[5].put(box(0, 0.7, -1.4, 1.5, 1.4));
    }

    private Vec3 slotAt(int i) {
        Slot s = SLOTS[i];
        return local(s.x() + s.nx() * 0.2, s.y() + s.ny() * 0.2, s.z() + s.nz() * 0.2);
    }

    @Override
    public Vec3 aimed(Vec3 from) {
        if (down()) return local(0.3, 0.8, 0.2);
        Vec3 side = from.subtract(position()).yRot(yBodyRot * Mth.DEG_TO_RAD);
        if (manned() && Math.abs(side.x) > Math.abs(side.z) * 0.7) {
            for (int i = side.x > 0 ? 8 : 9; i < 12; i += 2) if (on(i)) return slotAt(i);
            return local(SEAT.x, SEAT.y, SEAT.z);
        }
        Vec3 best = local(0, 2.5, 0.9);
        double least = 1e9;
        for (int i = 0; i < 8; i++) if (on(i) && slotAt(i).distanceTo(from) < least) least = (best = slotAt(i)).distanceTo(from);
        return best;
    }

    // ------------------------------------------------------------------ what it does

    @Override
    public void hear(Vec3 pos, double radius, @Nullable Entity source) {
        if (state() == State.ASLEEP && isAlive() && prey(source) && pos.distanceTo(position()) < Math.min(24, radius + 5)) wake((LivingEntity) source);
    }

    private void wake(LivingEntity by) {
        if (state() != State.ASLEEP || Showing.busy(this)) return;
        setTarget(by);
        if (!shown && Showing.intro(Showing.Kind.LITTER_WAKES, this, position(), yBodyRot)) {
            shown = true;
            return;
        }
        shown = true;
        enter(State.WAKE);
        sound(position().add(0, 1, 0), ModSounds.LITTER_WHISTLE.get(), 4, 1);
        Halcyon.LOGGER.info("CHECK litter wakes for {}", by.getName().getString());
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        int t = stateTicks;
        if (attackIn > 0) attackIn--;
        if (snatchIn > 0) snatchIn--;
        if (leapIn > 0) leapIn--;
        if (shakeIn > 0) shakeIn--;
        if (callIn > 0) callIn--;
        State state = state();
        if (Showing.busy(this) && state != State.WAKE) { // whoever is here cannot do anything either
            halt();
            return;
        }
        if (state == State.ASLEEP) {
            halt();
            if (tickCount % 10 == 0) for (ServerPlayer p : about(shown ? 8 : 14, true)) if (!p.isCrouching() || p.distanceTo(this) < 3.6) {
                wake(p);
                break;
            }
            if (tickCount % 60 == 0) sound(position().add(0, 0.8, 0), ModSounds.LITTER_BREATHE.get(), 0.9f, 0.9f);
            return;
        }
        if (tickCount % 80 == 0 && state != State.RAGE) sound(getEyePosition(), random.nextInt(3) == 0 ? ModSounds.LITTER_GROWL.get() : ModSounds.LITTER_BREATHE.get(), 2, 1);
        ServerPlayer target = quarry(44);
        switch (state) {
            case WAKE -> {
                halt();
                if (t == 30) sound(getEyePosition(), ModSounds.LITTER_BARK.get(), 5, 0.95f);
                if (t >= WAKES) rest(14);
            }
            case HUNT -> hunt(target);
            case BITE -> {
                if (target != null && t < BIT - 2) face(target.position(), 8);
                if (t < BIT && t > 6 && (target == null || target.distanceTo(this) > 2.7)) step(0.12);
                else halt();
                if (t == BIT - 5) sound(local(0, 2, 2.4), ModSounds.LITTER_BITE.get(), 2.6f, 1);
                if (t == BIT) beat(local(0.4, 1.1, 2.9), 1.3, 9, 0.5, 0.2);
                if (t == BIT + 3) beat(local(-0.5, 1.1, 2.8), 1.2, 6, 0.7, 0.2);
                if (t >= BITES) rest(16);
            }
            case LEAP -> leap(level, target, t);
            case SHAKE -> {
                halt();
                if (t == 4) sound(getEyePosition(), ModSounds.LITTER_SHAKE.get(), 3.4f, 1);
                if (t > 12 && t < 34 && t % 5 == 0 && on() > 2) {
                    int i = random.nextInt(SLOTS.length);
                    for (int k = 0; k < SLOTS.length && !on(i); k++) i = (i + 1) % SLOTS.length;
                    tear(i, Vec3.ZERO);
                }
                if (t % 9 == 0) Blood.burst(level, local(random.nextGaussian() * 0.5, 2, random.nextGaussian()), new Vec3(random.nextGaussian() * 0.5, 0.4, random.nextGaussian() * 0.5), 9, Blood.Kind.RED);
                if (t >= SHAKES) rest(10);
            }
            case SNATCH -> {
                if (target != null && t < GRABS - 2) face(target.position(), 10);
                if (t < GRABS && t > 5 && (target == null || target.distanceTo(this) > 2.5)) step(0.14);
                else halt();
                if (t == 3) sound(getEyePosition(), ModSounds.LITTER_GROWL.get(), 3, 1.2f);
                if (t == GRABS || t == GRABS + 1) {
                    ServerPlayer p = catching(local(0, 1.1, 2.7), 1.25);
                    if (p != null && wound(p, 4) && p.isAlive()) {
                        enter(State.PULL);
                        seize(p, "litter");
                        return;
                    }
                }
                if (t >= SNATCHES) rest(22);
            }
            case PULL -> {
                halt();
                ServerPlayer p = held;
                if (p != null) {
                    carry(local(0, 0.7, 2.35));
                    if (t % 13 == 7) {
                        sound(p.getEyePosition(), t % 2 == 0 ? ModSounds.DOG_GROWL.get() : ModSounds.GORE_STRETCH.get(), 1.5f, 0.9f);
                        p.invulnerableTime = 0;
                        p.hurt(damageSources().mobAttack(this), 1);
                        Blood.burst(level, p.position().add(0, 1.2, 0), new Vec3(random.nextGaussian() * 0.4, 0.2, random.nextGaussian() * 0.4), 6, Blood.Kind.RED);
                    }
                }
                int how = struggle(62);
                if (how == 0) return;
                snatchIn = 220 + random.nextInt(120);
                rest(30);
                if (p == null) return;
                if (how > 0) fling(p, Vec3.directionFromRotation(0, getYRot()).scale(0.8).add(0, 0.2, 0));
                else if (finish(p, QUARTERED, Ending.Kind.QUARTERED)) attackIn = Ending.Kind.QUARTERED.length;
            }
            case CALL -> {
                halt();
                if (t == 6) sound(local(SEAT.x, SEAT.y, SEAT.z), ModSounds.LITTER_WHISTLE.get(), 5, 1);
                if (t >= CALLS) rest(8);
            }
            case RAGE -> rage(level, target, t);
            default -> {}
        }
    }

    private void step(double much) {
        Vec3 d = Vec3.directionFromRotation(0, getYRot()).scale(much);
        setDeltaMovement(d.x, getDeltaMovement().y, d.z);
    }

    private void rest(int ticks) {
        enter(manned() ? State.HUNT : State.RAGE);
        attackIn = ticks - (on() < 5 ? 6 : 0);
    }

    private void leap(ServerLevel level, @Nullable ServerPlayer target, int t) {
        if (target != null && t < 9) face(target.position(), 9);
        if (t < 10) halt();
        if (t == 6) sound(getEyePosition(), ModSounds.LITTER_LEAP.get(), 3.6f, 1);
        if (t == 10) {
            landed = false;
            Vec3 to = target == null ? local(0, 0, 8) : Pursuit.ahead(target, 12), d = to.subtract(position()).multiply(1, 0, 1);
            double far = Mth.clamp(d.horizontalDistance() - 2.0, 2, 13);
            d = d.normalize().scale(far / 11);
            jump = d;
            setDeltaMovement(d.x, 0.52, d.z);
        }
        if (t > 10 && !landed) {
            setDeltaMovement(jump.x, getDeltaMovement().y, jump.z);
            if (t > 14 && onGround() || t > 30) {
                landed = true;
                sound(local(0, 0.3, 1.5), ModSounds.LITTER_LAND.get(), 4, 1);
                Vec3 at = local(0, 0.3, 1.9);
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y, at.z, 60, 1.2, 0.1, 1.2, 0.15);
                beat(at, 2.0, 13, 0.9, 0.4);
            }
        } else if (landed) halt();
        if (t >= LEAPS) rest(18);
    }

    private Vec3 jump = Vec3.ZERO;

    private void hunt(@Nullable ServerPlayer target) {
        if (attackIn > 200) { // it is busy with somebody
            halt();
            return;
        }
        long loose = pack().size();
        if (attackIn == 0 && callIn == 0 && loose >= 3) {
            callIn = 520;
            enter(State.CALL);
            return;
        }
        if (target == null) {
            if (loose > 0 && callIn == 0) {
                callIn = 300;
                enter(State.CALL);
            } else if (place != null && position().distanceTo(Vec3.atBottomCenterOf(place)) > 2.5) go(Vec3.atBottomCenterOf(place), 2.6, 5);
            else halt();
            return;
        }
        double d = target.position().subtract(position()).horizontalDistance();
        float off = Mth.degreesDifferenceAbs(getYRot(), yaw(target.position().subtract(position())));
        boolean level_ = Math.abs(target.getY() - getY()) < 2;
        if (attackIn == 0) {
            if (shakeIn == 0 && on() >= 7 && loose < 3 && d < 18) {
                shakeIn = 640;
                callIn = Math.max(callIn, 260);
                enter(State.SHAKE);
                return;
            }
            if (off < 28 && level_ && d < 4.4) {
                enter(snatchIn == 0 && loose(target) ? State.SNATCH : State.BITE);
                return;
            }
            if (off < 18 && leapIn == 0 && d > 6 && d < 15 && sees(target)) {
                leapIn = 150 + random.nextInt(80);
                enter(State.LEAP);
                return;
            }
        }
        if (d > 3.3 || off > 40) go(target.position(), d > 12 ? 6.2 : off > 60 ? 3 : 4.6, 5.5f); // it is long, and it does not turn well: that is how to get at his side
        else {
            if (d < 1.9) step(-0.13);
            else halt();
            face(target.position(), 5);
        }
        if (tickCount % 9 == 0 && getDeltaMovement().horizontalDistanceSqr() > 0.003) sound(position(), ModSounds.LITTER_STEP.get(), 1.7f, 1);
        if (random.nextInt(170) == 0) sound(getEyePosition(), ModSounds.LITTER_BARK.get(), 3, 1);
    }

    /** They are at each other. It throws itself about, and there is less of it every moment. */
    private void rage(ServerLevel level, @Nullable ServerPlayer target, int t) {
        if (attackIn > 200) {
            halt();
            return;
        }
        if (tickCount % 34 == 0) sound(getEyePosition(), ModSounds.LITTER_RAGE.get(), 4, 1);
        if (tickCount % 7 == 0) Blood.burst(level, local(random.nextGaussian() * 0.6, 1.6 + random.nextDouble() * 1.4, random.nextGaussian() * 1.4), new Vec3(random.nextGaussian() * 0.5, 0.35, random.nextGaussian() * 0.5), 10, Blood.Kind.RED);
        eaten(2.2f);
        if (!isAlive()) return;
        float swing = 7 * Mth.sin(t * 0.13f) + 5 * Mth.sin(t * 0.31f);
        setYRot(getYRot() + swing);
        yBodyRot = yHeadRot = getYRot();
        if (target != null && t % 90 < 55) go(target.position(), 5.2, 6);
        else step(0.13);
        if (t % 24 == 12) beat(local(0.7 * Mth.sin(t), 1.1, 2.4), 1.8, 8, 0.8, 0.3);
    }

    /** What is torn off it by its own. */
    void eaten(float much) {
        if (!isAlive() || manned()) return;
        if (getHealth() > much) setHealth(getHealth() - much);
        else kill();
    }

    // ------------------------------------------------------------------ who is on it

    private List<Dog> pack() {
        return level().getEntitiesOfClass(Dog.class, getBoundingBox().inflate(40), d -> d.isAlive() && getUUID().equals(d.owner));
    }

    public boolean calls() {
        return state() == State.CALL;
    }

    /** One of them has come when it was called. */
    boolean takes(Dog d) {
        if (!manned() || down() || d.position().subtract(position()).horizontalDistance() > 2.3) return false;
        for (int k = 0; k < SLOTS.length; k++) {
            int i = (8 + k) % SLOTS.length; // him first
            if (on(i)) continue;
            pulled[i] = 0;
            entityData.set(ON, entityData.get(ON) | 1 << i);
            heal(EACH * 0.6f);
            sound(slotAt(i), ModSounds.GORE_STRETCH.get(), 1.8f, 0.8f);
            Halcyon.LOGGER.info("CHECK litter has {} back, {} on", i, on());
            d.discard();
            return true;
        }
        return false;
    }

    public void tear(int slot, Vec3 way) {
        if (!on(slot) || !(level() instanceof ServerLevel level)) return;
        entityData.set(ON, entityData.get(ON) & ~(1 << slot));
        pulled[slot] = 0;
        Vec3 at = slotAt(slot), out = at.subtract(position()).multiply(1, 0, 1).normalize();
        Dog.off(level, this, at.add(out.scale(0.5)), out.add(way.scale(-0.3)).normalize());
        Blood.burst(level, at, out.scale(0.6).add(0, 0.2, 0), 20, Blood.Kind.RED);
        sound(at, ModSounds.LITTER_RIP.get(), 2.6f, 1);
        setHealth(Math.max(1, getHealth() - EACH));
        Halcyon.LOGGER.info("CHECK litter loses {}, {} on, health {}", slot, on(), getHealth());
    }

    /** For the command: those who cover him first. */
    public boolean tear() {
        if (state() == State.ASLEEP) return false;
        for (int k = 0; k < SLOTS.length; k++) if (on((8 + k) % SLOTS.length)) {
            tear((8 + k) % SLOTS.length, Vec3.ZERO);
            return true;
        }
        return false;
    }

    /** He is dead, and they notice. */
    public void silence() {
        if (!manned()) return;
        his = 0;
        entityData.set(MANNED, false);
        if (held != null) release();
        sound(local(SEAT.x, SEAT.y, SEAT.z), ModSounds.LITTER_SILENT.get(), 5, 1);
        Halcyon.LOGGER.info("CHECK litter has nobody left, health {}", getHealth());
        for (int i = 0; i < SLOTS.length; i++) if (on(i) && i % 3 != 1) tear(i, Vec3.ZERO); // the rest are too busy eating
        enter(State.RAGE);
        attackIn = 0;
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        List<Vec3> at = new ArrayList<>();
        for (int i = 0; i < SLOTS.length; i++) at.add(on(i) && !down() ? slotAt(i) : null);
        int one = first(from, dir, at, 0.5);
        aimed = one;
        Vec3 seat = local(SEAT.x, SEAT.y, SEAT.z);
        if (manned() && !down() && one < 0 && first(from, dir, List.of(seat), 0.42) == 0) {
            Vec3 side = from.subtract(position()).yRot(yBodyRot * Mth.DEG_TO_RAD); // only through its ribs, not through all the rest of it
            if (Math.abs(side.x) > Math.abs(side.z) * 0.62) aimed = MAN;
        }
        Vec3 where = aimed == MAN ? seat : aimed >= 0 ? at.get(aimed) : from.add(dir.scale(Math.max(0, local(0, 2.1, 0).subtract(from).dot(dir) - 0.6)));
        Blood.aim(this, where, from, dir, aimed >= 0 ? 1.2f : 0.7f);
        return aimed == MAN ? 1 : aimed >= 0 ? 0.6f : manned() ? 0.5f : 1.4f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        int slot = aimed;
        aimed = -1;
        if (state() == State.ASLEEP && !level().isClientSide && source.getEntity() instanceof LivingEntity by) wake(by);
        if (!super.hurt(source, amount)) return false;
        if (level().isClientSide || !isAlive() || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        Vec3 way = source.getEntity() == null ? Vec3.ZERO : position().subtract(source.getEntity().position()).normalize();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            for (int i = 0, n = 0; i < SLOTS.length && n < amount / 14; i++) if (on(i)) {
                tear(i, way);
                n++;
            }
        } else if (slot == MAN && manned()) {
            his -= amount;
            sound(local(SEAT.x, SEAT.y, SEAT.z), ModSounds.LITTER_MAN.get(), 3, 1);
            Halcyon.LOGGER.info("CHECK litter's man hit, {} left", his);
            if (his <= 0) silence();
        } else if (slot >= 0 && slot < SLOTS.length && on(slot) && (pulled[slot] += amount) > HOLDS) tear(slot, way);
        return true;
    }

    @Override
    protected void provoked(Player by) {
        super.provoked(by);
        wake(by);
    }

    @Override
    public void staged(Showing.Kind kind, int t, @Nullable ServerPlayer lead) {
        ServerLevel level = (ServerLevel) level();
        if (kind == Showing.Kind.LITTER_WAKES) {
            if (t == 8) sound(position().add(0, 0.8, 0), ModSounds.LITTER_BREATHE.get(), 1.6f, 0.9f);
            if (t == 15) sound(position().add(0, 1, 0), ModSounds.LITTER_WHISTLE.get(), 4, 1);
            if (t >= Showing.UP && state() == State.ASLEEP) {
                enter(State.WAKE);
                sound(position().add(0, 1, 0), ModSounds.LITTER_GROWL.get(), 2.4f, 0.9f);
            }
            return;
        }
        Vec3 mouth = local(0, 1.45, 2.15), out = Vec3.directionFromRotation(0, yBodyRot);
        if (t == 2) sound(mouth, ModSounds.LITTER_HURT.get(), 3, 0.8f);
        if (t == Showing.JAWS) sound(mouth, ModSounds.GORE_GRAB.get(), 1.8f, 0.9f);
        if (t == Showing.JAWS + 2) sound(mouth, ModSounds.LITTER_GROWL.get(), 3, 1.2f);
        for (int i = 0; i < 2; i++) if (t == Showing.PRIES[i]) {
            sound(mouth, ModSounds.GORE_STRETCH.get(), 1.8f, 0.9f - 0.15f * i);
            sound(mouth, ModSounds.LITTER_HURT.get(), 2.4f, 1.15f);
            Blood.burst(level, mouth, out.scale(0.25), 10 + 10 * i, Blood.Kind.RED);
        }
        if (t == Showing.PRIES[2]) {
            sound(mouth, ModSounds.ENDING_SNAP.get(), 2.6f, 0.8f);
            sound(mouth, ModSounds.ENDING_BONES.get(), 2, 0.9f);
            sound(mouth, ModSounds.GORE_TEAR.get(), 2, 1);
            Blood.burst(level, mouth, out.scale(0.5), 44, Blood.Kind.RED);
            splash(lead, 0.28f);
        }
        if (t == Showing.THROAT) sound(mouth, ModSounds.ENDING_SQUELCH.get(), 2, 0.8f);
        for (int i = 0; i < 3; i++) if (t == Showing.ROPE[i]) {
            sound(mouth, i == 2 ? ModSounds.GORE_TEAR.get() : ModSounds.GORE_STRETCH.get(), 2.2f, 1 - 0.1f * i);
            sound(mouth, ModSounds.ENDING_SLOUGH.get(), 1.8f, 1.1f - 0.1f * i);
            Blood.burst(level, mouth, out.scale(0.35 + 0.1 * i), 22 + 12 * i, Blood.Kind.RED);
            splash(lead, 0.10f + 0.06f * i);
        }
        if (t == kind.falls) sound(getEyePosition(), ModSounds.LITTER_DEATH.get(), 5, getVoicePitch());
        if (t == kind.falls + 26) sound(local(0, 0.3, 0.5), ModSounds.LITTER_LAND.get(), 3.4f, 0.7f);
    }

    @Override
    public void die(DamageSource source) {
        if (state() == State.RAGE && !(source.getEntity() instanceof Player) && lastHurtByPlayer != null) source = damageSources().playerAttack(lastHurtByPlayer); // its own have done most of it, but not alone
        boolean first = !dead;
        if (level() instanceof ServerLevel && !isRemoved()) for (Dog d : pack()) if (random.nextInt(3) != 0) d.kill();
        super.die(source);
        if (first) Showing.finish(Showing.Kind.LITTER_ENDS, this, source, getDeathSound());
        Halcyon.LOGGER.info("CHECK litter dead");
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientSilent = manned() ? 0 : clientSilent + 1;
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.LITTER_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.LITTER_DEATH.get(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(4); }
}
