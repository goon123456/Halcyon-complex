package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.deco.WardBed;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Ward: forty beds with somebody in every one of them, until there is a noise. Then it is one, and it stands up. Shooting it takes patients
 * off it, and they crawl back and are sewn on again unless somebody finishes them. Without them there is not much to it.
 */
public class Ward extends Walker {
    public enum State { BEDS, RISE, HUNT, SWEEP, SLAM, SNATCH, SEW, HURL, GATHER, KNEEL }

    /** Where one of them goes: the bone, the place, which way their head points and which way they look. By art/creatures/slots.py. */
    public record Slot(String bone, float x, float y, float z, float ux, float uy, float uz, float nx, float ny, float nz) {}

    public static final Slot[] SLOTS = {
            new Slot("chest", 0.33f, 3.14f, 0.67f, 0.26f, 0.95f, -0.15f, 0.20f, 0.10f, 0.97f),
            new Slot("chest", -0.34f, 2.79f, 0.59f, -0.35f, 0.93f, 0.11f, -0.47f, -0.28f, 0.83f),
            new Slot("spine", 0.13f, 2.36f, 0.56f, 0.95f, 0.22f, -0.23f, 0.26f, -0.08f, 0.96f),
            new Slot("chest", 1.10f, 3.81f, 0.51f, 0.21f, 0.85f, -0.48f, 0.51f, 0.32f, 0.80f),
            new Slot("chest", -1.13f, 3.73f, 0.47f, -0.23f, 0.89f, -0.39f, -0.55f, 0.21f, 0.81f),
            new Slot("chest", 0.44f, 3.41f, -0.73f, 0.29f, 0.95f, -0.12f, 0.59f, -0.28f, -0.76f),
            new Slot("chest", -0.41f, 3.03f, -0.70f, 0.21f, -0.87f, 0.45f, -0.52f, -0.49f, -0.70f),
            new Slot("spine", 0.10f, 2.40f, -0.62f, 0.95f, 0.32f, 0.03f, 0.03f, -0.00f, -1.00f),
            new Slot("arm_l", 1.75f, 2.72f, 0.26f, 0.09f, -1.00f, 0.04f, 0.93f, 0.10f, 0.37f),
            new Slot("arm_r", -1.74f, 2.72f, 0.23f, 0.12f, 0.99f, -0.03f, -0.96f, 0.12f, 0.24f),
            new Slot("thigh_l", 0.77f, 1.75f, 0.36f, 0.08f, 1.00f, 0.05f, 0.85f, -0.09f, 0.52f),
            new Slot("thigh_r", -0.85f, 1.77f, 0.42f, -0.14f, -0.99f, 0.09f, -0.82f, 0.17f, 0.55f)};
    // the same as in art/creatures/ward.py
    public static final int RISING = 90, SWEEPS = 32, SWUNG = 16, SLAMS = 40, LANDS = 20, SNATCHES = 26, GRABBED = 14, GATHERS = 60;
    private static final int KNEELS = 130, ALL = (1 << SLOTS.length) - 1;
    /** What one of them is worth to it, and what it takes to get one off. */
    private static final float EACH = 90, HOLDS = 62;
    public static final ResourceKey<DamageType> SEWN = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("sewn"));
    private static final EntityDataAccessor<Integer> ON = SynchedEntityData.defineId(Ward.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> FACES = SynchedEntityData.defineId(Ward.class, EntityDataSerializers.COMPOUND_TAG);

    private final float[] pulled = new float[SLOTS.length];
    private int aimed = -1, attackIn = 40, hurlIn = 120, snatchIn = 100, sew, low;
    private boolean knelt;
    /** Only used on the client: the beds, while there still are any. */
    public List<BlockPos> clientBeds = new ArrayList<>();
    public final List<net.minecraft.core.Direction> clientFacing = new ArrayList<>();
    public int clientLooked = -1000;

    public Ward(EntityType<? extends Ward> type, Level level) {
        super(type, level, 6);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 2600).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.ATTACK_DAMAGE, 11)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Nullable
    public static Ward keep(ServerLevel level, BlockPos pos, float yaw) {
        return keep(level, pos, yaw, l -> new Ward(ModEntities.WARD.get(), l));
    }

    @Override protected String book() { return "halcyon_wards"; }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ON, ALL);
        builder.define(FACES, new CompoundTag());
    }

    @Override public State state() { return State.values()[stateIndex()]; }
    @Override protected Enum<?>[] states() { return State.values(); }

    public boolean on(int slot) {
        return (entityData.get(ON) & 1 << slot) != 0;
    }

    public int on() {
        return Integer.bitCount(entityData.get(ON));
    }

    /** Whoever has died of it, by id. Their faces are on it. */
    public List<UUID> faces() {
        List<UUID> all = new ArrayList<>();
        for (Tag t : entityData.get(FACES).getList("Faces", Tag.TAG_INT_ARRAY)) all.add(net.minecraft.nbt.NbtUtils.loadUUID(t));
        return all;
    }

    private void keepFace(UUID who) {
        if (faces().contains(who)) return;
        CompoundTag tag = entityData.get(FACES).copy();
        ListTag list = tag.getList("Faces", Tag.TAG_INT_ARRAY);
        list.add(net.minecraft.nbt.NbtUtils.createUUID(who));
        tag.put("Faces", list);
        entityData.set(FACES, tag);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("On", entityData.get(ON));
        tag.put("Kept", entityData.get(FACES));
        if (state() != State.BEDS) tag.putBoolean("Up", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("On")) entityData.set(ON, tag.getInt("On"));
        entityData.set(FACES, tag.getCompound("Kept").copy());
        if (tag.getBoolean("Up")) enter(State.HUNT);
    }

    @Override public String about() { return "on " + on() + " faces " + faces().size(); }

    /** How much lower it is than when it stands. */
    private float sunk() {
        return state() == State.KNEEL ? 0.8f : 0;
    }

    @Override
    protected void arrange() {
        TitanPart[] p = getParts();
        boolean up = state() != State.BEDS && !(state() == State.RISE && (level().isClientSide ? clientStateAge : stateTicks) < 40);
        float d = sunk();
        p[0].put(up ? box(0, 3.1 - d, 0.05, 1.9, 1.7) : null);
        p[1].put(up ? box(0, 1.9 - d, 0, 1.5, 1.0) : null);
        p[2].put(up ? box(0, 3.95 - d, 0.7, 0.9, 0.9) : null);
        p[3].put(up ? box(1.45, 2.3 - d, 0.2, 0.9, 2.6) : null);
        p[4].put(up ? box(-1.45, 2.3 - d, 0.2, 0.9, 2.6) : null);
        p[5].put(up ? box(0, 0.75, 0, 1.7, 1.5) : null);
    }

    /** Where one of them is, near enough. */
    private Vec3 slotAt(int i) {
        Slot s = SLOTS[i];
        return local(s.x + s.nx * 0.15, s.y - sunk(), s.z + s.nz * 0.15);
    }

    @Override
    public Vec3 aimed(Vec3 from) {
        Vec3 best = local(0, 2.9 - sunk(), 0.3);
        double least = 1e9;
        for (int i = 0; i < SLOTS.length; i++) if (on(i) && slotAt(i).distanceTo(from) < least) least = (best = slotAt(i)).distanceTo(from);
        return best;
    }

    // ------------------------------------------------------------------ what it does

    @Override
    public void hear(Vec3 pos, double radius, @Nullable Entity source) {
        if (state() == State.BEDS && isAlive() && prey(source) && pos.distanceTo(position()) < Math.min(26, radius + 6)) wake((LivingEntity) source);
    }

    private void wake(LivingEntity by) {
        if (state() != State.BEDS) return;
        setTarget(by);
        enter(State.RISE);
        sound(position().add(0, 1, 0), ModSounds.WARD_WAKE.get(), 4, 1);
        Halcyon.LOGGER.info("CHECK ward wakes for {}", by.getName().getString());
    }

    /** All the beds in this hall. */
    public static List<BlockPos> beds(Level level, BlockPos at) {
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-30, -2, -30), at.offset(30, 2, 30)))
            if (level.getBlockState(p).getBlock() instanceof WardBed && WardBed.head(level.getBlockState(p))) all.add(p.immutable());
        return all;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        int t = stateTicks;
        if (attackIn > 0) attackIn--;
        if (hurlIn > 0) hurlIn--;
        if (snatchIn > 0) snatchIn--;
        State state = state();
        if (state == State.BEDS) {
            halt();
            if (tickCount % 10 == 0) for (ServerPlayer p : about(8, true)) if (!p.isCrouching() || p.distanceTo(this) < 4) {
                wake(p);
                break;
            }
            if (tickCount % 90 == 0) sound(local(random.nextInt(19) - 9, 1, random.nextInt(9) - 4), ModSounds.WARD_BREATHE.get(), 0.9f, 1);
            return;
        }
        if (tickCount % 90 == 0 && state != State.RISE) sound(getEyePosition(), ModSounds.WARD_BREATHE.get(), 2, 0.9f);
        ServerPlayer target = quarry(44);
        switch (state) {
            case RISE -> rise(level, t);
            case HUNT -> hunt(target);
            case SWEEP -> {
                halt();
                if (target != null && t < SWUNG - 4) face(target.position(), 7);
                if (t == SWUNG - 6) sound(local(1, 2, 1), ModSounds.WARD_SWING.get(), 2.4f, 1);
                if (t == SWUNG || t == SWUNG + 2) beat(local(t == SWUNG ? 0.9 : -0.7, 1.2, 2.1), 1.7, 11, 1.1, 0.35);
                if (t >= SWEEPS) rest(24);
            }
            case SLAM -> {
                halt();
                if (target != null && t < LANDS - 6) face(target.position(), 5);
                if (t == LANDS - 8) sound(local(0, 3, 1), ModSounds.WARD_SWING.get(), 2.4f, 0.75f);
                if (t == LANDS) {
                    Vec3 at = local(0, 0.2, 2.1);
                    sound(at, ModSounds.WARD_SLAM.get(), 4, 1);
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y, at.z, 70, 1.5, 0.1, 1.5, 0.15);
                    beat(at, 2.2, 15, 0.8, 0.5);
                    for (ServerPlayer p : about(7.5, false)) if (p.onGround() && p.position().distanceTo(at) > 2.2 && p.position().distanceTo(at) < 5.5) { // the floor jumps under everybody else
                        p.hurt(damageSources().mobAttack(this), 4);
                        fling(p, p.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.45).add(0, 0.42, 0));
                    }
                }
                if (t >= SLAMS) rest(30);
            }
            case SNATCH -> {
                halt();
                if (target != null && t < GRABBED - 3) face(target.position(), 9);
                if (t == 3) sound(local(0, 2, 1), ModSounds.WARD_SWING.get(), 2, 1.25f);
                if (t == GRABBED || t == GRABBED + 1) {
                    ServerPlayer p = catching(local(0, 1.2, 2.0), 1.25);
                    if (p != null) {
                        p.invulnerableTime = 0;
                        if (p.hurt(damageSources().mobAttack(this), 4) && p.isAlive()) {
                            enter(State.SEW);
                            seize(p, "ward");
                            return;
                        }
                    }
                }
                if (t >= SNATCHES) rest(26);
            }
            case SEW -> {
                halt();
                ServerPlayer p = held;
                if (p != null) {
                    carry(local(0, 1.75, 1.15));
                    if (t % 15 == 8) {
                        sound(p.getEyePosition(), ModSounds.WARD_STITCH.get(), 1.5f, 1);
                        p.invulnerableTime = 0;
                        p.hurt(damageSources().mobAttack(this), 1);
                        if (!p.isAlive()) {
                            Ending.begin(Ending.Kind.SEWN, this, p);
                            keepFace(p.getUUID());
                            release();
                            enter(State.HUNT);
                            attackIn = Ending.Kind.SEWN.length;
                            return;
                        }
                    }
                }
                int how = struggle(66);
                if (how == 0) return;
                snatchIn = 200 + random.nextInt(120);
                enter(State.HUNT);
                attackIn = 34;
                if (p == null) return;
                if (how > 0) {
                    fling(p, Vec3.directionFromRotation(0, getYRot()).scale(0.75).add(0, 0.2, 0));
                    p.hurt(damageSources().mobAttack(this), 3);
                } else if (finish(p, SEWN, Ending.Kind.SEWN)) {
                    keepFace(p.getUUID());
                    attackIn = Ending.Kind.SEWN.length;
                }
            }
            case HURL -> {
                halt();
                if (target != null) face(target.position(), 8);
                if (t == 4) sound(local(1, 1, 1), ModSounds.WARD_SWING.get(), 2, 0.9f);
                if (t == SWUNG && target != null) {
                    Vec3 to = com.halcyon.hunt.Pursuit.ahead(target, 10).add(0, 0.6, 0), from = local(1.0, 2.7, 1.6);
                    Hurled.at(level, this, from, to, Mth.clamp((int) (from.distanceTo(to) * 1.25), 9, 26));
                }
                if (t >= SWEEPS) rest(20);
            }
            case GATHER -> {
                halt();
                if (t == 8) sound(getEyePosition(), ModSounds.WARD_CALL.get(), 5, 1);
                if (t >= GATHERS) rest(10);
            }
            case KNEEL -> {
                halt();
                if (t % 40 == 20) sound(getEyePosition(), ModSounds.WARD_HURT.get(), 2, 0.8f);
                if (t < KNEELS) return;
                enter(State.GATHER);
            }
            default -> {}
        }
    }

    private void rest(int ticks) {
        enter(State.HUNT);
        attackIn = ticks - (getHealth() < getMaxHealth() * 0.5f ? 10 : 0);
    }

    private void rise(ServerLevel level, int t) {
        halt();
        if (t % 6 == 0 && t < 66) { // the nearest go first
            BlockPos home = place == null ? blockPosition() : place;
            for (BlockPos bed : beds(level, home)) if (Math.sqrt(bed.distSqr(home)) < t * 0.45 + 2) WardBed.away(level, bed);
        }
        if (t == 34 || t == 52) sound(position().add(0, 1.5, 0), ModSounds.WARD_CRASH.get(), 2.6f, 0.8f);
        if (t == 74) sound(getEyePosition(), ModSounds.WARD_CALL.get(), 5, 1);
        if (t < RISING) return;
        for (BlockPos bed : beds(level, place == null ? blockPosition() : place)) WardBed.away(level, bed);
        enter(State.HUNT);
        attackIn = 20;
    }

    private void hunt(@Nullable ServerPlayer target) {
        boolean angry = getHealth() < getMaxHealth() * 0.5f;
        if (attackIn > 200) { // it is busy with somebody
            halt();
            return;
        }
        long loose = level().getEntitiesOfClass(Patient.class, getBoundingBox().inflate(24), p -> p.isAlive() && getUUID().equals(p.owner)).size();
        if (attackIn == 0 && loose >= 4 && tickCount - low > 340) {
            low = tickCount;
            enter(State.GATHER);
            return;
        }
        if (target == null) {
            if (place != null && position().distanceTo(Vec3.atBottomCenterOf(place)) > 2) go(Vec3.atBottomCenterOf(place), 2.2, 4);
            else halt();
            return;
        }
        double d = target.position().subtract(position()).horizontalDistance();
        float off = Mth.degreesDifferenceAbs(getYRot(), yaw(target.position().subtract(position())));
        boolean level_ = Math.abs(target.getY() - getY()) < 2.4;
        if (attackIn == 0 && off < 34) {
            if (level_ && d < 3.5 && snatchIn == 0 && loose(target)) {
                enter(State.SNATCH);
                return;
            }
            if (level_ && d < 3.9) {
                enter(random.nextInt(5) < 3 ? State.SWEEP : State.SLAM);
                return;
            }
            if (hurlIn == 0 && d > 7 && sees(target)) {
                hurlIn = angry ? 90 : 150;
                enter(State.HURL);
                return;
            }
        }
        if (d > 2.6) go(target.position(), angry ? 5.0 : d > 11 ? 4.2 : 3.1, angry ? 7 : 5);
        else {
            halt();
            face(target.position(), 6);
        }
        if (tickCount % (angry ? 10 : 15) == 0) sound(position(), ModSounds.WARD_STEP.get(), 2.2f, angry ? 1.08f : 1);
    }

    // ------------------------------------------------------------------ who is on it

    public boolean calls() {
        return state() == State.GATHER || state() == State.KNEEL && stateTicks > KNEELS - 30;
    }

    /** Somebody has crawled all the way back. */
    boolean takes(Patient p) {
        if (state() == State.BEDS || p.position().subtract(position()).horizontalDistance() > 1.9) return false;
        for (int k = 0, i = random.nextInt(SLOTS.length); k < SLOTS.length; k++, i = (i + 1) % SLOTS.length) if (!on(i)) {
            pulled[i] = 0;
            entityData.set(ON, entityData.get(ON) | 1 << i);
            heal(EACH);
            sound(slotAt(i), ModSounds.WARD_STITCH.get(), 2.2f, 0.9f);
            Halcyon.LOGGER.info("CHECK ward has {} back, {} on", i, on());
            p.discard();
            return true;
        }
        return false;
    }

    /** One of them comes off. */
    public void tear(int slot, Vec3 way) {
        if (!on(slot) || !(level() instanceof ServerLevel level)) return;
        entityData.set(ON, entityData.get(ON) & ~(1 << slot));
        pulled[slot] = 0;
        Vec3 at = slotAt(slot), out = at.subtract(position()).multiply(1, 0, 1).normalize();
        Patient.off(level, this, at.add(out.scale(0.5)), out.add(way.scale(-0.3)).normalize());
        Blood.burst(level, at, out.scale(0.6).add(0, 0.2, 0), 22, Blood.Kind.RED);
        sound(at, ModSounds.WARD_RIP.get(), 3, 1);
        float left = Math.max(1, getHealth() - EACH);
        setHealth(left);
        Halcyon.LOGGER.info("CHECK ward loses {}, {} on, health {}", slot, on(), left);
        if (on() > 5) knelt = false;
        else if (!knelt && state() != State.SEW && state() != State.RISE) {
            knelt = true;
            enter(State.KNEEL);
            sound(getEyePosition(), ModSounds.WARD_HURT.get(), 4, 0.7f);
        }
    }

    /** For the command: whoever is left on it first. */
    public boolean tear() {
        for (int i = 0; i < SLOTS.length; i++) if (on(i)) {
            if (state() == State.BEDS) return false;
            tear(i, Vec3.ZERO);
            return true;
        }
        return false;
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        List<Vec3> at = new ArrayList<>();
        for (int i = 0; i < SLOTS.length; i++) at.add(on(i) ? slotAt(i) : null);
        aimed = first(from, dir, at, 0.62);
        Vec3 where = aimed >= 0 ? at.get(aimed) : from.add(dir.scale(Math.max(0, local(0, 2.6 - sunk(), 0).subtract(from).dot(dir) - 0.5)));
        Blood.aim(this, where, from, dir, aimed >= 0 ? 1.2f : 0.7f);
        if (aimed >= 0) return 0.6f;
        return state() == State.KNEEL ? 1.7f : on() == 0 ? 1.3f : 0.5f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        int slot = aimed;
        aimed = -1;
        if (state() == State.BEDS && !level().isClientSide && source.getEntity() instanceof LivingEntity by) wake(by);
        if (!super.hurt(source, amount)) return false;
        if (level().isClientSide || !isAlive() || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        Vec3 way = source.getEntity() == null ? Vec3.ZERO : position().subtract(source.getEntity().position()).normalize();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            for (int i = 0, n = 0; i < SLOTS.length && n < amount / 14; i++) if (on(i)) {
                tear(i, way);
                n++;
            }
        } else if (slot >= 0 && on(slot) && (pulled[slot] += amount) > HOLDS) tear(slot, way);
        return true;
    }

    @Override
    protected void provoked(Player by) {
        super.provoked(by);
        wake(by);
    }

    /** It comes apart, and whoever is left on it lets go. */
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level && !isRemoved() && state() != State.BEDS)
            for (Patient p : level.getEntitiesOfClass(Patient.class, getBoundingBox().inflate(40))) if (getUUID().equals(p.owner)) p.kill();
        super.die(source);
        Halcyon.LOGGER.info("CHECK ward dead");
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.WARD_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.WARD_DEATH.get(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(state() == State.BEDS || state() == State.RISE ? 34 : 4); }
}
