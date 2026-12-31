package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Molt. It begins as big as whoever comes for it, and every time it is all but dead it splits open and something bigger climbs out. What it
 * leaves stays standing, and it goes back into one of them when it has had enough: they all look the same, but only one of them breathes.
 */
public class Molt extends Walker implements Showing.Staged {
    public enum State { HIDDEN, BURST, HUNT, CLAW, SLAM, SNATCH, PEEL, SPLIT, CLIMB, FLEE, STUN }

    /** How big it is, how much it can still take when it splits, how fast it goes and how hard it hits, for each of the four. */
    public static final float[] SIZES = {1, 1.55f, 2.25f, 3.1f};
    private static final float[] LEFT = {0.85f, 0.665f, 0.39f, 0}, SPEED = {5.5f, 5.3f, 4.8f, 4.5f}, HIT = {6, 8, 11, 14};
    // the same as in art/creatures/molt.py
    public static final int CLAWS = 22, CLAWED = 10, SLAMS = 40, LANDS = 20, SNATCHES = 22, GRABBED = 11, SPLITS = 24, CLIMBS = 56, BURSTS = 16;
    public static final ResourceKey<DamageType> WORN = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("worn"));
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(Molt.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> WEARS = SynchedEntityData.defineId(Molt.class, EntityDataSerializers.OPTIONAL_UUID);

    private int attackIn = 20, snatchIn = 60, fleeIn = 300, busy;
    private boolean face, dressed;
    @Nullable private UUID inside;

    public Molt(EntityType<? extends Molt> type, Level level) {
        super(type, level, 4);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 2700).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Nullable
    public static Molt keep(ServerLevel level, BlockPos pos, float yaw) {
        return keep(level, pos, yaw, l -> new Molt(ModEntities.MOLT.get(), l));
    }

    @Override protected String book() { return "halcyon_molts"; }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STAGE, 0);
        builder.define(WEARS, Optional.empty());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STAGE.equals(key)) refreshDimensions();
    }

    @Override public State state() { return State.values()[stateIndex()]; }
    @Override protected Enum<?>[] states() { return State.values(); }
    public int stage() { return entityData.get(STAGE); }
    public float size() { return SIZES[stage()]; }
    /** Whose skin it has on. */
    public Optional<UUID> wears() { return entityData.get(WEARS); }
    /** How far off it stands when it has somebody. */
    public double reach() { return 0.35 + 0.45 * size(); }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float s = SIZES[Mth.clamp(entityData == null ? 0 : entityData.get(STAGE), 0, 3)];
        return EntityDimensions.fixed(0.72f * s, 1.8f * s).withEyeHeight(1.62f * s);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Stage", stage());
        tag.putBoolean("Hidden", state() == State.HIDDEN);
        tag.putBoolean("Dressed", dressed);
        if (inside != null) tag.putUUID("Inside", inside);
        wears().ifPresent(u -> tag.putUUID("Wears", u));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(STAGE, Mth.clamp(tag.getInt("Stage"), 0, 3));
        dressed = tag.getBoolean("Dressed");
        if (tag.hasUUID("Inside")) inside = tag.getUUID("Inside");
        if (tag.hasUUID("Wears")) entityData.set(WEARS, Optional.of(tag.getUUID("Wears")));
        if (!tag.contains("Pose")) enter(tag.contains("Hidden") && !tag.getBoolean("Hidden") || tag.getBoolean("Out") ? State.HUNT : State.HIDDEN);
        refreshDimensions();
    }

    @Override public String about() { return "stage " + stage() + " husks " + (level() instanceof ServerLevel ? husks().size() : -1); }

    @Override
    protected void arrange() {
        TitanPart[] p = getParts();
        State s = state();
        if (s == State.HIDDEN) {
            for (TitanPart part : p) part.put(null);
            return;
        }
        float k = size(), low = s == State.STUN ? 0.42f : s == State.CLIMB ? 0.3f : 0;
        p[0].put(box(0, (1.2 - low) * k, 0.02 * k, 0.55 * k, 0.65 * k));
        p[1].put(box(0, (1.62 - low) * k, 0.14 * k, 0.34 * k, 0.36 * k));
        p[2].put(box(0, 0.5 * k, 0, 0.5 * k, 0.9 * k));
        p[3].put(box(0, (1.1 - low) * k, 0.05 * k, 0.95 * k, 0.6 * k));
    }

    @Override
    public Vec3 aimed(Vec3 from) {
        if (state() == State.HIDDEN) for (Husk h : level().getEntitiesOfClass(Husk.class, getBoundingBox().inflate(40), Husk::full)) return h.getBoundingBox().getCenter();
        return local(0, (state() == State.STUN ? 0.85 : 1.25) * size(), 0.05 * size());
    }

    // ------------------------------------------------------------------ the skins

    private List<Husk> husks() {
        return level().getEntitiesOfClass(Husk.class, (place == null ? getBoundingBox() : new AABB(place)).inflate(34, 8, 34), h -> h.isAlive() && h.of(this));
    }

    /** What was there before anybody came. */
    private void dress(ServerLevel level) {
        dressed = true;
        Vec3 home = place == null ? position() : Vec3.atBottomCenterOf(place);
        int made = 0;
        for (int i = 0; i < 60 && made < 7; i++) {
            double a = random.nextDouble() * Mth.TWO_PI, d = 3.5 + random.nextDouble() * 10;
            BlockPos at = BlockPos.containing(home.x + Math.sin(a) * d * 1.3, home.y + 0.1, home.z + Math.cos(a) * d * 0.8);
            Vec3 to = Vec3.atBottomCenterOf(at);
            if (!level.noCollision(new AABB(to.x - .4, to.y, to.z - .4, to.x + .4, to.y + 1.9, to.z + .4)) || level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() || !clear(home.add(0, 1, 0), to.add(0, 1, 0))
                    || !level.getEntitiesOfClass(Husk.class, new AABB(at).inflate(1.6)).isEmpty()) continue;
            Husk.leave(level, this, to.x, to.y, to.z, random.nextFloat() * 360, 0.92f + 0.16f * random.nextFloat());
            made++;
        }
        List<Husk> all = husks();
        if (state() == State.HIDDEN && !all.isEmpty()) into(all.get(random.nextInt(all.size())));
        else if (state() == State.HIDDEN) enter(State.HUNT);
    }

    private void into(Husk h) {
        for (Husk other : husks()) other.full(false);
        h.full(true);
        inside = h.getUUID();
        setPos(h.position());
        setYRot(h.getYRot());
        yBodyRot = yHeadRot = getYRot();
        setDeltaMovement(Vec3.ZERO);
        enter(State.HIDDEN);
        Halcyon.LOGGER.info("CHECK molt hides, {} skins", husks().size());
    }

    @Nullable
    private Husk mine() {
        return inside != null && level() instanceof ServerLevel level && level.getEntity(inside) instanceof Husk h && h.isAlive() ? h : null;
    }

    private void out(State to) {
        Husk h = mine();
        if (h != null) {
            h.full(false);
            h.kill();
        }
        inside = null;
        enter(to);
        fleeIn = 420 + random.nextInt(160);
    }

    /** Somebody has shot the right one. */
    void found(Husk h, DamageSource source, float amount) {
        if (state() != State.HIDDEN) return;
        setPos(h.position());
        out(State.STUN);
        sound(getEyePosition(), ModSounds.MOLT_HURT.get(), 3, 1.1f);
        Halcyon.LOGGER.info("CHECK molt found");
        hurt(source, amount * 2 + 30);
    }

    // ------------------------------------------------------------------ what it does

    @Override
    public void hear(Vec3 pos, double radius, @Nullable Entity source) {}

    @Override
    public void travel(Vec3 input) {
        if (state() == State.HIDDEN) setDeltaMovement(Vec3.ZERO);
        else super.travel(input);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        if (!dressed) dress(level);
        if (attackIn > 0) attackIn--;
        if (snatchIn > 0) snatchIn--;
        if (fleeIn > 0) fleeIn--;
        if (busy > 0) {
            busy--;
            halt();
            return;
        }
        int t = stateTicks, stage = stage();
        float k = size();
        State state = state();
        if (state == State.HIDDEN) {
            if (!Showing.busy(this)) hidden(level, t);
            return;
        }
        ServerPlayer target = quarry(44);
        if (tickCount % 70 == 0 && state != State.SPLIT) sound(getEyePosition(), ModSounds.MOLT_BREATHE.get(), 1 + 0.3f * k, 1.35f - 0.2f * k);
        switch (state) {
            case BURST -> { // out of it and at them, all in one
                if (target != null && t < 6) face(target.position(), 30);
                if (t == 3 && target != null) {
                    Vec3 d = Pursuit.ahead(target, 5).subtract(position());
                    setDeltaMovement(d.multiply(1, 0, 1).normalize().scale(Mth.clamp(d.horizontalDistance() * 0.45, 0.6, 1.9)).add(0, 0.1, 0));
                }
                if (t == 8) beat(local(0, 1.1 * k, 0.9 * k), 0.8 * k + 0.4, HIT[stage], 0.7, 0.25);
                if (t >= BURSTS) rest(10);
            }
            case HUNT -> hunt(target, stage, k);
            case CLAW -> {
                if (target != null && t < CLAWED - 2) face(target.position(), 14);
                if (t < CLAWED) near(target, 0.10 * k);
                else halt();
                if (t == CLAWED - 4) sound(getEyePosition(), ModSounds.MOLT_CLAW.get(), 1.5f, 1.3f - 0.18f * k);
                if (t == CLAWED) beat(local(0, 1.1 * Math.min(k, 1.6), 0.95 * k), 0.75 * k + 0.35, HIT[stage], 0.35 + 0.25 * k, 0.2 + 0.05 * k);
                if (t >= CLAWS) rest(12);
            }
            case SLAM -> {
                halt();
                if (target != null && t < LANDS - 6) face(target.position(), 6);
                if (t == LANDS) {
                    Vec3 at = local(0, 0.2, 0.85 * k);
                    sound(at, ModSounds.MOLT_SLAM.get(), 4, 1.2f - 0.1f * k);
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y, at.z, 60, 0.4 * k, 0.1, 0.4 * k, 0.15);
                    beat(at, 0.75 * k, HIT[stage] + 4, 0.8, 0.5);
                }
                if (t >= SLAMS) rest(24);
            }
            case SNATCH -> {
                if (target != null && t < GRABBED - 2) face(target.position(), 12);
                if (t < GRABBED) near(target, 0.08 * k);
                else halt();
                if (t == GRABBED || t == GRABBED + 1) {
                    ServerPlayer p = catching(local(0, 1.0, 0.8 * k), 0.45 * k + 0.5);
                    if (p != null) {
                        if (wound(p, 4) && p.isAlive()) {
                            enter(State.PEEL);
                            seize(p, "molt");
                            return;
                        }
                    }
                }
                if (t >= SNATCHES) rest(18);
            }
            case PEEL -> {
                halt();
                ServerPlayer p = held;
                if (p != null) {
                    face(p.position(), 20);
                    if (t % 14 == 6) {
                        sound(p.getEyePosition(), ModSounds.MOLT_PEEL.get(), 1.4f, 1);
                        p.invulnerableTime = 0;
                        p.hurt(damageSources().mobAttack(this), Math.min(1, p.getHealth() - 0.5f));
                    }
                }
                int how = struggle(62);
                if (how == 0) return;
                snatchIn = 180 + random.nextInt(120);
                rest(30);
                if (p == null) return;
                if (how > 0) fling(p, p.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.7).add(0, 0.2, 0));
                else if (finish(p, WORN, Ending.Kind.WORN)) {
                    entityData.set(WEARS, Optional.of(p.getUUID()));
                    busy = Ending.Kind.WORN.length;
                }
            }
            case SPLIT -> {
                halt();
                if (t % 5 == 1) Blood.burst(level, local(0, 1.3 * k, -0.15 * k), Vec3.directionFromRotation(-20, getYRot() + 180).scale(0.4), 10, Blood.Kind.RED);
                if (t < SPLITS) return;
                Husk.leave(level, this, getX(), getY(), getZ(), getYRot(), k * 1.02f);
                entityData.set(STAGE, stage + 1);
                refreshDimensions();
                enter(State.CLIMB);
                Blood.burst(level, local(0, 1.2 * k, -0.2 * k), Vec3.directionFromRotation(-30, getYRot() + 180).scale(0.7), 50, Blood.Kind.RED);
                sound(local(0, k, 0), ModSounds.MOLT_CLIMB.get(), 4, 1.25f - 0.12f * k);
                Halcyon.LOGGER.info("CHECK molt splits, stage {}, health {}", stage(), getHealth());
            }
            case CLIMB -> { // backwards, out of what it was
                if (t > 14 && t < 46) step(-0.028 * k);
                else halt();
                if (t == 47) sound(getEyePosition(), ModSounds.MOLT_ROAR.get(), 5, 1.25f - 0.17f * k);
                if (t >= CLIMBS) rest(8);
            }
            case FLEE -> {
                Husk h = mine();
                if (h == null || t > 160) {
                    inside = null;
                    enter(State.HUNT);
                    return;
                }
                go(h.position(), 7.6, 16);
                if (t % 7 == 0) sound(position(), ModSounds.MOLT_STEP.get(), 1.3f, 1.3f);
                if (h.position().distanceTo(position()) < 0.7 + 0.55 * k) into(h);
            }
            case STUN -> {
                halt();
                if (t > 70) rest(6);
            }
            default -> {}
        }
    }

    private void step(double much) {
        Vec3 d = Vec3.directionFromRotation(0, getYRot()).scale(much);
        setDeltaMovement(d.x, getDeltaMovement().y, d.z);
    }

    /** Up to them, not through them. */
    private void near(@Nullable ServerPlayer target, double much) {
        double d = target == null ? 9 : target.position().subtract(position()).horizontalDistance(), want = 0.45 + 0.45 * size();
        if (d > want) step(Math.min(much, d - want));
        else if (d < want * 0.6) step(-0.12);
        else halt();
    }

    private void rest(int ticks) {
        enter(State.HUNT);
        attackIn = ticks;
    }

    private void hidden(ServerLevel level, int t) {
        Husk h = mine();
        if (h == null) {
            enter(State.HUNT);
            return;
        }
        setPos(h.position());
        float roof = getMaxHealth() * (stage() == 0 ? 1 : LEFT[stage() - 1]);
        if (t > 40 && getHealth() < roof) setHealth(Math.min(roof, getHealth() + 0.35f));
        ServerPlayer near = null;
        for (ServerPlayer p : about(30, false)) if (near == null || p.distanceToSqr(this) < near.distanceToSqr(this)) near = p;
        if (near == null) return;
        if (!shown && t > 20 && (near.distanceTo(this) < 14 && sees(near) || place != null && near.position().distanceTo(Vec3.atBottomCenterOf(place)) < 14 && clear(Vec3.atCenterOf(place.above()), near.getEyePosition())) && show()) return;
        if (t % 80 == 60) sound(position().add(0, 1.4, 0), ModSounds.MOLT_BREATHE.get(), 0.55f, 1.3f); // that is how to find it
        boolean seen = false;
        for (ServerPlayer p : about(30, false)) seen |= looks(p, h);
        double d = near.distanceTo(this);
        boolean first = !hostile.isEmpty();
        if (sees(near) && (d < 3.4 && (!seen || t > 30) || first && t > 300 && d < 16)) {
            setTarget(near);
            out(State.BURST);
            sound(position().add(0, 1.4, 0), ModSounds.MOLT_ROAR.get(), 4, 1.3f - 0.12f * size());
            Blood.burst(level, position().add(0, 1.2, 0), near.position().subtract(position()).normalize().scale(0.5), 24, Blood.Kind.RED);
            hostile.add(near.getUUID());
            return;
        }
        if (t % 70 == 69 && !seen && d > 5) { // nobody is watching it, so it is somebody else's turn
            List<Husk> all = husks();
            for (Husk other : all) if (other != h && random.nextInt(3) == 0) {
                boolean watched = false;
                for (ServerPlayer p : about(30, false)) watched |= looks(p, other);
                if (watched || other.distanceTo(near) > d) continue;
                into(other);
                stateTicks = t + 1;
                return;
            }
        }
    }

    /** Everybody who is there gets to see how many of them there are. */
    public boolean show() {
        if (state() != State.HIDDEN || husks().size() < 2) return false;
        Vec3 home = place == null ? position() : Vec3.atBottomCenterOf(place);
        ServerPlayer near = null;
        for (ServerPlayer p : about(40, false)) if (near == null || p.distanceToSqr(home) < near.distanceToSqr(home)) near = p;
        return near != null && Showing.intro(Showing.Kind.MOLT_WAKES, this, home, yaw(near.position().subtract(home))) && (shown = true);
    }

    @Override
    public void staged(Showing.Kind kind, int t, @Nullable ServerPlayer lead) {
        ServerLevel level = (ServerLevel) level();
        float k = size();
        if (kind == Showing.Kind.MOLT_WAKES) {
            Husk h = mine();
            if (t == 12 && h != null) sound(h.position().add(0, 1.4, 0), ModSounds.MOLT_BREATHE.get(), 1.6f, 1.2f);
            if (t >= Showing.TURNS - 2 && t < Showing.TURNS + 22 && (t - Showing.TURNS) % 4 == 0) { // dry skin, one after the other
                List<Husk> all = husks();
                if (!all.isEmpty()) sound(all.get(t / 4 % all.size()).position().add(0, 1.5, 0), ModSounds.MOLT_HUSK.get(), 1.1f, 1.25f);
            }
            if (t == Showing.TURNS + 6 && h != null) sound(h.position().add(0, 1.4, 0), ModSounds.MOLT_BREATHE.get(), 2.2f, 0.8f);
            if (t == Showing.GONE - 4 && h != null) sound(h.position().add(0, 1.4, 0), ModSounds.MOLT_ROAR.get(), 4, 1.25f);
            if (t == Showing.GONE + 2 || t == kind.length && stateTicks > Showing.GONE) { // which one it was is no help to anybody
                List<Husk> others = husks();
                others.remove(h);
                if (state() == State.HIDDEN && !others.isEmpty()) into(others.get(random.nextInt(others.size())));
            }
            return;
        }
        Vec3 belly = local(0, 0.62 * k, 0.30 * k), out = Vec3.directionFromRotation(0, yBodyRot), low = local(0, 0.25, 2.45);
        if (t == 2) sound(getEyePosition(), ModSounds.MOLT_HURT.get(), 3, 0.75f);
        if (t == Showing.IN) {
            sound(belly, ModSounds.GORE_GRAB.get(), 2, 0.75f);
            sound(belly, ModSounds.GORE_CRUNCH.get(), 1.4f, 0.9f);
            Blood.burst(level, belly, out.scale(0.35), 26, Blood.Kind.RED);
        }
        if (t == Showing.IN + 4) sound(getEyePosition(), ModSounds.MOLT_ROAR.get(), 4, 0.8f);
        if (t > Showing.IN + 2 && t < Showing.OPEN && t % 7 == 0) {
            sound(belly, ModSounds.GORE_STRETCH.get(), 1.6f, 0.8f);
            Blood.burst(level, belly, out.scale(0.25).add(0, -0.05, 0), 14, Blood.Kind.RED);
        }
        if (t == Showing.OPEN) {
            sound(belly, ModSounds.GORE_TEAR.get(), 2.4f, 0.75f);
            sound(belly, ModSounds.MOLT_SPLIT.get(), 3, 0.9f);
            Blood.burst(level, belly, out.scale(0.55), 50, Blood.Kind.RED);
            if (lead != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(lead, new com.halcyon.network.GorePayload(0.35f));
        }
        if (t == Showing.GRIP) sound(belly, ModSounds.GORE_GRAB.get(), 1.8f, 1.1f);
        if (t == Showing.GRIP + 4) sound(belly, ModSounds.MOLT_ROAR.get(), 2.6f, 1.7f); // that one is small
        if (t > Showing.GRIP && t < Showing.OUT && t % 5 == 0) Blood.burst(level, belly, out.scale(0.3), 16, Blood.Kind.RED);
        if (t == Showing.GRIP + 9) sound(belly, ModSounds.MOLT_CLIMB.get(), 2, 1.2f);
        if (t == Showing.OUT) {
            sound(low, ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.9f);
            sound(low, ModSounds.ENDING_THUD.get(), 1.4f, 1.1f);
        }
        for (int i = 0; i < Showing.HITS.length; i++) if (t == Showing.HITS[i]) {
            sound(low, ModSounds.ENDING_THUD.get(), 2, 1 - 0.12f * i);
            sound(low, i < 2 ? ModSounds.ENDING_BONES.get() : ModSounds.GORE_CRUNCH.get(), 1.8f, 1 - 0.1f * i);
            Blood.burst(level, low, new Vec3(0, 0.22 + 0.08 * i, 0), 14 + 14 * i, Blood.Kind.RED);
            if (lead != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(lead, new com.halcyon.network.GorePayload(0.12f + 0.1f * i));
        }
        if (t == Showing.HITS[2] || lead == null && t == kind.falls) sound(getEyePosition(), ModSounds.MOLT_DEATH.get(), 5, getVoicePitch());
        if (t == kind.falls + 34) {
            Vec3 at = local(0, 0.2, 0.9 * k);
            sound(at, ModSounds.MOLT_SLAM.get(), 4, 0.8f);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y, at.z, 80, 0.5 * k, 0.1, 0.5 * k, 0.15);
            Blood.burst(level, at, new Vec3(0, 0.2, 0), 40, Blood.Kind.RED);
        }
    }

    private static boolean looks(ServerPlayer p, Husk at) {
        Vec3 d = at.getBoundingBox().getCenter().subtract(p.getEyePosition());
        return d.normalize().dot(p.getViewVector(1)) > 0.55 && p.hasLineOfSight(at);
    }

    private void hunt(@Nullable ServerPlayer target, int stage, float k) {
        if (target == null) {
            if (stateTicks > 160) hide(null);
            else halt();
            return;
        }
        double d = target.position().subtract(position()).horizontalDistance(), near = 0.75 + 0.75 * k;
        float off = Mth.degreesDifferenceAbs(getYRot(), yaw(target.position().subtract(position()))), top = stage == 0 ? 1 : LEFT[stage - 1];
        if (fleeIn == 0 && getHealth() / getMaxHealth() < top - (top - LEFT[stage]) * 0.35f && hide(target)) return;
        if (attackIn == 0 && off < 40 && d < near + 0.5 && Math.abs(target.getY() - getY()) < 1.2 + k * 0.4) {
            if (snatchIn == 0 && loose(target)) enter(State.SNATCH);
            else if (stage >= 2 && random.nextInt(3) == 0) {
                enter(State.SLAM);
                sound(getEyePosition(), ModSounds.MOLT_ROAR.get(), 2.5f, 1.4f - 0.15f * k);
            } else enter(State.CLAW);
            return;
        }
        if (d > near * 0.7) go(target.position(), d > 9 ? SPEED[stage] + 1 : SPEED[stage], 13 - 2 * stage);
        else {
            near(target, 0);
            face(target.position(), 12);
        }
        if (tickCount % (7 + 2 * stage) == 0 && getDeltaMovement().horizontalDistanceSqr() > 0.002) sound(position(), ModSounds.MOLT_STEP.get(), 0.7f + 0.5f * k, 1.35f - 0.2f * k);
    }

    /** Off to one of its skins, not the one next to them. */
    private boolean hide(@Nullable ServerPlayer from) {
        Husk best = null;
        double most = -1;
        for (Husk h : husks()) {
            double off = from == null ? 5 : h.distanceTo(from), much = off + random.nextDouble() * 6 - 0.4 * h.distanceTo(this);
            if (off > 4 && much > most && clear(position().add(0, 1, 0), h.position().add(0, 1, 0))) {
                most = much;
                best = h;
            }
        }
        fleeIn = 200;
        if (best == null) return false;
        inside = best.getUUID();
        enter(State.FLEE);
        sound(getEyePosition(), ModSounds.MOLT_HURT.get(), 2.4f, 1.3f);
        return true;
    }

    /** For the command. */
    public void split() {
        if (stage() >= 3 || state() == State.SPLIT || state() == State.CLIMB) return;
        if (state() == State.HIDDEN) out(State.HUNT);
        setHealth(getMaxHealth() * LEFT[stage()]);
        enter(State.SPLIT);
        sound(getEyePosition(), ModSounds.MOLT_SPLIT.get(), 4, 1.2f - 0.12f * size());
    }

    public boolean goHide() {
        return state() != State.HIDDEN && hide(null);
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        float k = size(), low = state() == State.STUN ? 0.42f : 0;
        List<Vec3> at = List.of(local(0, (1.62 - low) * k, 0.14 * k), local(0, (1.2 - low) * k, 0));
        face = first(from, dir, at, 0.19 * k + 0.06) == 0;
        Blood.aim(this, face ? at.get(0) : from.add(dir.scale(Math.max(0, at.get(1).subtract(from).dot(dir) - 0.15 * k))), from, dir, face ? 1.3f : 1);
        return (face ? 1.4f : 0.9f) * (state() == State.STUN ? 1.4f : 1);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            State s = state();
            if (s == State.HIDDEN || s == State.SPLIT || s == State.CLIMB || harmless(source)) return false;
            float floor = getMaxHealth() * LEFT[stage()];
            if (stage() < 3 && getHealth() - amount <= floor) { // that was only what it was in
                super.hurt(source, Math.max(0.1f, getHealth() - floor - 1));
                if (held != null) release();
                split();
                return true;
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel) for (Husk h : husks()) if (h.isAlive()) h.kill();
        if (stage() == 3) Showing.finish(Showing.Kind.MOLT_ENDS, this, source, getDeathSound());
        Halcyon.LOGGER.info("CHECK molt dead at stage {}", stage());
    }

    @Override protected void provoked(Player by) { setTarget(by); }
    @Override public boolean isInvisible() { return false; }
    @Override public float getVoicePitch() { return 1.35f - 0.2f * size(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.MOLT_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.MOLT_DEATH.get(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(3); }
}
