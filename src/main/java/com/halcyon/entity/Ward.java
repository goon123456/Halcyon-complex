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
public class Ward extends Walker implements Showing.Staged {
    public enum State { BEDS, RISE, HUNT, SWEEP, SLAM, SNATCH, SEW, HURL, GATHER, KNEEL, CHARGE, ROUSE }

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
    public static final int RISING = 90, SWEEPS = 32, SWUNG = 16, SLAMS = 40, LANDS = 20, SNATCHES = 26, GRABBED = 14, GATHERS = 60, RUNS = 20;
    private static final int KNEELS = 70, CRASHED = 34, ROUSES = 56, ALL = (1 << SLOTS.length) - 1;
    /** What one of them is worth to it, and what it takes to get one off. */
    private static final float EACH = 40, HOLDS = 70;
    /** At these parts of its health it stops, and gets worse. It cannot be shot past one of them. */
    private static final float[] TURNS = {0.67f, 0.34f, 0};
    public static final ResourceKey<DamageType> SEWN = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("sewn"));
    private static final EntityDataAccessor<Integer> ON = SynchedEntityData.defineId(Ward.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> FACES = SynchedEntityData.defineId(Ward.class, EntityDataSerializers.COMPOUND_TAG);

    private final float[] pulled = new float[SLOTS.length];
    private int aimed = -1, attackIn = 40, hurlIn = 90, snatchIn = 90, chargeIn = 60, low, stage, crowd = 1, combo, volley, down = KNEELS, waited, alone, until;
    private boolean knelt;
    @Nullable private UUID chosen;
    private Vec3 way = Vec3.ZERO;
    private final java.util.Set<UUID> run = new java.util.HashSet<>();
    /** Only used on the client: the beds, while there still are any. */
    public List<BlockPos> clientBeds = new ArrayList<>();
    public final List<net.minecraft.core.Direction> clientFacing = new ArrayList<>();
    public int clientLooked = -1000;

    public Ward(EntityType<? extends Ward> type, Level level) {
        super(type, level, 6);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 4200).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.ATTACK_DAMAGE, 18)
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
        while (stage < 2 && getHealth() <= getMaxHealth() * TURNS[stage]) stage++;
        if (tag.getBoolean("Up")) enter(State.HUNT);
    }

    @Override public String about() { return "stage " + stage + " crowd " + crowd + " on " + on() + " faces " + faces().size(); }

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
        if (state() != State.BEDS || Showing.busy(this)) return;
        setTarget(by);
        if (!shown && Showing.intro(Showing.Kind.WARD_WAKES, this, position(), yBodyRot)) {
            shown = true;
            return;
        }
        shown = true;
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
        if (chargeIn > 0) chargeIn--;
        State state = state();
        if (Showing.busy(this) && state != State.RISE) { // whoever is here cannot do anything either
            halt();
            return;
        }
        if (state == State.BEDS) {
            halt();
            if (tickCount % 10 == 0) for (ServerPlayer p : about(shown ? 8 : 14, true)) if (!p.isCrouching() || p.distanceTo(this) < 4) {
                wake(p);
                break;
            }
            if (tickCount % 90 == 0) sound(local(random.nextInt(19) - 9, 1, random.nextInt(9) - 4), ModSounds.WARD_BREATHE.get(), 0.9f, 1);
            return;
        }
        if (tickCount % 90 == 0 && state != State.RISE) sound(getEyePosition(), ModSounds.WARD_BREATHE.get(), 2, 0.9f);
        if (tickCount % 20 == 0) company();
        ServerPlayer target = state == State.CHARGE ? null : choose();
        switch (state) {
            case RISE -> rise(level, t);
            case HUNT -> hunt(target);
            case SWEEP -> {
                halt();
                if (target != null && t < SWUNG - 4) face(target.position(), 9);
                if (t > 5 && t < SWUNG) reach(target, 0.17);
                if (t == SWUNG - 6) sound(local(1, 2, 1), ModSounds.WARD_SWING.get(), 2.4f, 1);
                if (t == SWUNG || t == SWUNG + 2) beat(local(t == SWUNG ? 0.9 : -0.7, 1.2, 2.1), 1.8, 18, 1.1, 0.35);
                if (t >= SWEEPS) again(target, 16);
            }
            case SLAM -> {
                halt();
                if (target != null && t < LANDS - 6) face(target.position(), 7);
                if (t > 6 && t < LANDS - 2) reach(target, 0.15);
                if (t == LANDS - 8) sound(local(0, 3, 1), ModSounds.WARD_SWING.get(), 2.4f, 0.75f);
                if (t == LANDS) {
                    Vec3 at = local(0, 0.2, 2.1);
                    sound(at, ModSounds.WARD_SLAM.get(), 4, 1);
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y, at.z, 70, 1.5, 0.1, 1.5, 0.15);
                    beat(at, 2.3, 26, 0.8, 0.5);
                    for (ServerPlayer p : about(7.5, false)) if (p.onGround() && p.position().distanceTo(at) > 2.2 && p.position().distanceTo(at) < 6) { // the floor jumps under everybody else
                        wound(p, 8);
                        fling(p, p.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.45).add(0, 0.42, 0));
                    }
                }
                if (t >= SLAMS) again(target, 18);
            }
            case SNATCH -> {
                halt();
                if (target != null && t < GRABBED - 3) face(target.position(), 11);
                if (t > 4 && t < GRABBED) reach(target, 0.2);
                if (t == 3) sound(local(0, 2, 1), ModSounds.WARD_SWING.get(), 2, 1.25f);
                if (t == GRABBED || t == GRABBED + 1) {
                    ServerPlayer p = catching(local(0, 1.2, 2.0), 1.25);
                    if (p != null) {
                        if (wound(p, 7) && p.isAlive()) {
                            enter(State.SEW);
                            seize(p, "ward");
                            return;
                        }
                    }
                }
                if (t >= SNATCHES) rest(14);
            }
            case SEW -> {
                halt();
                ServerPlayer p = held;
                if (p != null) {
                    carry(local(0, 1.75, 1.75));
                    if (t % 15 == 8) {
                        sound(p.getEyePosition(), ModSounds.WARD_STITCH.get(), 1.5f, 1);
                        p.invulnerableTime = 0;
                        p.hurt(damageSources().mobAttack(this), 3);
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
                int how = struggle(60);
                if (how == 0) return;
                snatchIn = 130 + random.nextInt(80);
                enter(State.HUNT);
                attackIn = 26;
                if (p == null) return;
                if (how > 0) {
                    fling(p, Vec3.directionFromRotation(0, getYRot()).scale(0.75).add(0, 0.2, 0));
                    p.hurt(damageSources().mobAttack(this), 6);
                } else if (finish(p, SEWN, Ending.Kind.SEWN)) {
                    keepFace(p.getUUID());
                    attackIn = Ending.Kind.SEWN.length;
                }
            }
            case HURL -> {
                halt();
                if (target != null) face(target.position(), 14);
                if (t == 4) sound(local(1, 1, 1), ModSounds.WARD_SWING.get(), 2, 0.9f);
                if (t == SWUNG && target != null) {
                    Vec3 to = com.halcyon.hunt.Pursuit.ahead(target, 10).add(0, 0.6, 0), from = local(1.0, 2.7, 1.6);
                    Hurled.at(level, this, from, to, Mth.clamp((int) (from.distanceTo(to) * 1.25), 9, 26));
                }
                if (t < SWUNG + 8) return;
                if (volley > 0) { // and another one, for somebody else
                    volley--;
                    List<ServerPlayer> all = about(44, true);
                    if (!all.isEmpty()) follow(all.get(random.nextInt(all.size())));
                    enter(State.GATHER);
                    enter(State.HURL);
                } else if (t >= SWEEPS) rest(12);
            }
            case CHARGE -> charge(level, t);
            case ROUSE -> {
                halt();
                if (t == 2) sound(getEyePosition(), ModSounds.WARD_CALL.get(), 6, 0.72f);
                if (t == 12) rouse(level);
                if (t >= ROUSES) {
                    chargeIn = 0;
                    rest(0);
                }
            }
            case GATHER -> {
                halt();
                if (t == 8) sound(getEyePosition(), ModSounds.WARD_CALL.get(), 5, 1);
                if (t >= GATHERS) rest(10);
            }
            case KNEEL -> {
                halt();
                if (t % 40 == 20) sound(getEyePosition(), ModSounds.WARD_HURT.get(), 2, 0.8f);
                if (t < down) return;
                if (down == KNEELS) enter(State.GATHER);
                else rest(8);
            }
            default -> {}
        }
    }

    private void rest(int ticks) {
        enter(State.HUNT);
        attackIn = Math.max(0, ticks - 5 * stage);
        waited = 0;
    }

    /** One blow is not always all of it. */
    private void again(@Nullable ServerPlayer target, int ticks) {
        if (combo < stage && target != null && target.distanceTo(this) < 5.2 && random.nextInt(10) < 7) {
            combo++;
            State now = state();
            enter(State.HUNT);
            enter(now == State.SWEEP && random.nextBoolean() ? State.SLAM : snatchIn == 0 && loose(target) ? State.SNATCH : State.SWEEP);
            return;
        }
        combo = 0;
        rest(ticks);
    }

    /** It leans into a blow by a step or two. */
    private void reach(@Nullable ServerPlayer target, double step) {
        if (target == null || target.position().subtract(position()).horizontalDistance() < 2.5) return;
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(step);
        setDeltaMovement(ahead.x, getDeltaMovement().y, ahead.z);
    }

    // ------------------------------------------------------------------ how many there are, and which of them

    public int stage() {
        return stage;
    }

    /** Counts who has come. When nobody can be seen for long enough, it mends as far as it can. */
    private void company() {
        crowd = Mth.clamp(about(48, false).size(), 1, 4);
        alone = about(48, true).isEmpty() ? alone + 1 : 0;
        if (alone > 10 && getHealth() < top()) setHealth(Math.min(top(), getHealth() + 60));
    }

    private float top() {
        return stage == 0 ? getMaxHealth() : getMaxHealth() * TURNS[stage - 1];
    }

    private void follow(ServerPlayer p) {
        chosen = p.getUUID();
        until = tickCount + 90 + random.nextInt(80);
        setTarget(p);
    }

    /** Not always the nearest, or the others could stand at the far end and shoot in peace. */
    @Nullable
    private ServerPlayer choose() {
        if (tickCount < until && chosen != null && level().getPlayerByUUID(chosen) instanceof ServerPlayer p && prey(p) && p.distanceTo(this) < 44) return p;
        List<ServerPlayer> all = about(44, true);
        if (all.size() > 1) {
            follow(all.get(random.nextInt(all.size())));
            return all.stream().filter(p -> p.getUUID().equals(chosen)).findFirst().orElse(null);
        }
        return quarry(44);
    }

    // ------------------------------------------------------------------ the length of the hall

    private void charge(ServerLevel level, int t) {
        ServerPlayer target = choose();
        if (t < RUNS) {
            halt();
            if (t == 2) sound(getEyePosition(), ModSounds.WARD_CALL.get(), 4, 1.15f);
            if (target != null) face(target.position(), 13);
            way = Vec3.directionFromRotation(0, getYRot());
            run.clear();
            return;
        }
        double speed = 0.62 + 0.06 * stage;
        setDeltaMovement(way.x * speed, getDeltaMovement().y, way.z * speed);
        if (t % 4 == 0) sound(position(), ModSounds.WARD_STEP.get(), 3, 1.15f);
        for (ServerPlayer p : about(6, false)) if (!run.contains(p.getUUID()) && p != held && box(0, 1.4, 0.9, 3.6, 3).intersects(p.getBoundingBox())) {
            run.add(p.getUUID());
            if (!wound(p, 22)) continue;
            Vec3 side = new Vec3(-way.z, 0, way.x);
            fling(p, way.scale(1.1).add(side.scale(p.position().subtract(position()).dot(side) < 0 ? -0.6 : 0.6)).add(0, 0.5, 0));
            sound(p.position(), ModSounds.GORE_CRUNCH.get(), 1.5f, 0.8f);
        }
        if (t > RUNS + 3 && horizontalCollision) { // that is a wall
            setDeltaMovement(Vec3.ZERO);
            sound(position().add(0, 2, 0), ModSounds.WARD_SLAM.get(), 4, 0.8f);
            down = CRASHED;
            enter(State.KNEEL);
        } else if (t > RUNS + 44 || target != null && target.position().subtract(position()).dot(way) < -4) rest(10);
    }

    // ------------------------------------------------------------------ every third of it

    private void turn() {
        stage++;
        combo = volley = 0;
        if (held != null) release();
        enter(State.ROUSE);
        Halcyon.LOGGER.info("CHECK ward turns, stage {}, crowd {}, health {}", stage, crowd, getHealth());
    }

    /** Whoever hangs on it is thrown off it, and more of them fall out of it, and these are not going back. */
    private void rouse(ServerLevel level) {
        sound(position().add(0, 2, 0), ModSounds.WARD_RIP.get(), 4, 0.8f);
        for (ServerPlayer p : about(5.5, false)) if (wound(p, 8)) fling(p, p.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.2).add(0, 0.45, 0));
        int n = 1 + stage + crowd;
        for (int i = 0; i < n; i++) {
            Vec3 out = new Vec3(0, 0, 1).yRot((i + random.nextFloat() * 0.5f) * Mth.TWO_PI / n), at = position().add(out.scale(1.3)).add(0, 2.2, 0);
            Patient.off(level, this, at, out).hungry();
            Blood.burst(level, at, out.scale(0.5).add(0, 0.3, 0), 16, Blood.Kind.RED);
        }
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
        if (attackIn > 200) { // it is busy with somebody
            halt();
            return;
        }
        long loose = level().getEntitiesOfClass(Patient.class, getBoundingBox().inflate(24), p -> p.isAlive() && getUUID().equals(p.owner)).size();
        if (attackIn == 0 && loose >= 5 && tickCount - low > 500) {
            low = tickCount;
            enter(State.GATHER);
            return;
        }
        if (target == null) {
            if (place != null && position().distanceTo(Vec3.atBottomCenterOf(place)) > 2) go(Vec3.atBottomCenterOf(place), 3.2, 5);
            else halt();
            return;
        }
        double d = target.position().subtract(position()).horizontalDistance();
        float off = Mth.degreesDifferenceAbs(getYRot(), yaw(target.position().subtract(position())));
        boolean level_ = Math.abs(target.getY() - getY()) < 2.4, seen = tickCount % 5 == 0 && sees(target);
        waited++;
        if (attackIn == 0 && off < 40) {
            if (level_ && d < 4.4 && snatchIn == 0 && loose(target)) {
                enter(State.SNATCH);
                return;
            }
            if (level_ && d < 4.8) {
                enter(random.nextInt(5) < 3 ? State.SWEEP : State.SLAM);
                return;
            }
            if (chargeIn == 0 && level_ && d > 6 && seen) {
                chargeIn = 190 - 45 * stage + random.nextInt(50);
                enter(State.CHARGE);
                return;
            }
            if ((hurlIn == 0 && d > 6 || waited > 90) && seen) { // also for whoever stands where it does not fit
                hurlIn = 110 - 25 * stage;
                volley = stage;
                enter(State.HURL);
                return;
            }
        }
        if (d > 2.6) go(target.position(), (d > 9 ? 6 : 4.7) + 0.6 * stage, 8 + stage);
        else {
            halt();
            face(target.position(), 9);
        }
        if (tickCount % (d > 9 || stage > 0 ? 8 : 11) == 0) sound(position(), ModSounds.WARD_STEP.get(), 2.2f, stage > 0 ? 1.08f : 1);
    }

    // ------------------------------------------------------------------ who is on it

    public boolean calls() {
        return state() == State.GATHER || state() == State.KNEEL && down == KNEELS && stateTicks > KNEELS - 30;
    }

    /** Somebody has crawled all the way back. */
    boolean takes(Patient p) {
        if (state() == State.BEDS || p.position().subtract(position()).horizontalDistance() > 1.9) return false;
        for (int k = 0, i = random.nextInt(SLOTS.length); k < SLOTS.length; k++, i = (i + 1) % SLOTS.length) if (!on(i)) {
            pulled[i] = 0;
            entityData.set(ON, entityData.get(ON) | 1 << i);
            setHealth(Math.max(getHealth(), Math.min(top(), getHealth() + EACH)));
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
        float left = Math.max(bottom(), getHealth() - EACH);
        setHealth(left);
        Halcyon.LOGGER.info("CHECK ward loses {}, {} on, health {}", slot, on(), left);
        if (on() > 5) knelt = false;
        else if (!knelt && state() != State.SEW && state() != State.RISE && state() != State.ROUSE && !done()) {
            knelt = true;
            down = KNEELS;
            enter(State.KNEEL);
            sound(getEyePosition(), ModSounds.WARD_HURT.get(), 4, 0.7f);
        }
    }

    /** It cannot have less than this yet. */
    private float bottom() {
        return Math.max(1, getMaxHealth() * TURNS[stage]);
    }

    /** That was the last of this third. */
    private boolean done() {
        return stage < 2 && getHealth() <= bottom() + 0.5f;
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
        if (state() == State.ROUSE) return 0.15f;
        if (state() == State.KNEEL) return 1.2f;
        return aimed >= 0 ? 0.6f : on() == 0 ? 1 : 0.35f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        int slot = aimed;
        aimed = -1;
        if (state() == State.BEDS && !level().isClientSide && source.getEntity() instanceof LivingEntity by) wake(by);
        boolean all = source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!level().isClientSide && !all) {
            amount /= 1 + 0.5f * (crowd - 1); // it is as much work for each of four as for one
            if (stage < 2) amount = Math.min(amount, Math.max(0.01f, getHealth() - bottom()));
        }
        if (!super.hurt(source, amount)) return false;
        if (level().isClientSide || !isAlive() || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        Vec3 way = source.getEntity() == null ? Vec3.ZERO : position().subtract(source.getEntity().position()).normalize();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            for (int i = 0, n = 0; i < SLOTS.length && n < Math.min(4, amount / 14); i++) if (on(i)) {
                tear(i, way);
                n++;
            }
        } else if (slot >= 0 && on(slot) && (pulled[slot] += amount) > HOLDS) tear(slot, way);
        if (done() && state() != State.RISE && state() != State.BEDS) turn();
        return true;
    }

    @Override
    protected void provoked(Player by) {
        super.provoked(by);
        wake(by);
    }

    /** It comes apart, and whoever is left on it lets go. */
    @Override
    public void staged(Showing.Kind kind, int t, @Nullable ServerPlayer lead) {
        ServerLevel level = (ServerLevel) level();
        if (kind == Showing.Kind.WARD_WAKES) {
            if (t == 8) sound(position().add(0, 1, 0), ModSounds.WARD_BREATHE.get(), 2, 1);
            if (t == Showing.SIT) sound(position().add(0, 1, 0), ModSounds.WARD_WAKE.get(), 4, 1);
            if (t >= Showing.RISES && state() == State.BEDS) enter(State.RISE);
            return;
        }
        for (Patient p : level.getEntitiesOfClass(Patient.class, getBoundingBox().inflate(40))) if (p.isAlive() && (p.tickCount > 14 || lead == null) && getUUID().equals(p.owner)) p.kill(); // nothing is left that wants anything
        Vec3 front = local(0, 1.8, 0.8), out = Vec3.directionFromRotation(0, yBodyRot);
        if (t == 2) sound(getEyePosition(), ModSounds.WARD_HURT.get(), 3, 0.7f);
        if (t == Showing.DARK) for (int i = 0; i < 3; i++) entityData.set(ON, entityData.get(ON) & ~(1 << i)); // these would be in the way
        if (t == Showing.THREAD) sound(front, ModSounds.GORE_GRAB.get(), 1.8f, 1);
        for (int i = 0; i < 3; i++) if (t == Showing.HEAVES[i] - 3) {
            sound(front, ModSounds.WARD_STITCH.get(), 2.6f, 1 - 0.12f * i);
            sound(front, i == 2 ? ModSounds.GORE_TEAR.get() : ModSounds.WARD_RIP.get(), 2.6f, 0.95f - 0.1f * i);
            sound(getEyePosition(), ModSounds.WARD_HURT.get(), 3, 0.9f + 0.1f * i);
            Blood.burst(level, front, out.scale(0.35 + 0.1 * i), 20 + 14 * i, Blood.Kind.RED);
            splash(lead, 0.10f + 0.08f * i);
            for (int n = 0, k = 3; k < SLOTS.length; k++) if (on(k) && (i == 2 || n < 3)) {
                n++;
                entityData.set(ON, entityData.get(ON) & ~(1 << k));
                Vec3 at = slotAt(k), away = at.subtract(position()).multiply(1, 0, 1).normalize();
                Patient.off(level, this, at.add(away.scale(0.5)), away);
                Blood.burst(level, at, away.scale(0.5).add(0, 0.2, 0), 14, Blood.Kind.RED);
            }
        }
        if (t == kind.falls) sound(getEyePosition(), ModSounds.WARD_DEATH.get(), 5, getVoicePitch());
        if (t == kind.falls + 46) {
            sound(local(0, 0.3, 1), ModSounds.WARD_CRASH.get(), 3.4f, 0.7f);
            Blood.burst(level, local(0, 0.3, 1), new Vec3(0, 0.2, 0), 40, Blood.Kind.RED);
        }
    }

    @Override
    public void die(DamageSource source) {
        boolean first = !dead;
        if (level() instanceof ServerLevel level && !isRemoved() && state() != State.BEDS)
            for (Patient p : level.getEntitiesOfClass(Patient.class, getBoundingBox().inflate(40))) if (getUUID().equals(p.owner)) p.kill();
        super.die(source);
        if (first && state() != State.BEDS && state() != State.RISE) Showing.finish(Showing.Kind.WARD_ENDS, this, source, getDeathSound());
        Halcyon.LOGGER.info("CHECK ward dead");
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.WARD_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.WARD_DEATH.get(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(state() == State.BEDS || state() == State.RISE ? 34 : 4); }
}
