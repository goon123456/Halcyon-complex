package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Whatever they come out of: a prisoner who has grown into the floor and is not dead, or a body that one of them has got into.
 * Shot before it opens, nothing comes out. It never moves.
 */
public class Host extends Mob {
    /** WAITING: a prisoner who has not been called, or flesh that nothing has got into yet. */
    public enum Stage { WAITING, SWELLING, OPENING, OPEN }

    /** Ticks: how long a body takes to be ready, how long it takes to open once it is, how long flesh lies about, and how long what is left of a sac does. */
    public static final int SWELLS = 240, OPENS = 46, ROTS = 1200, SINKS = 160;
    private static final String USED = "halcyon:brood";
    private static final EntityDataAccessor<Boolean> PRISONER = SynchedEntityData.defineId(Host.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(Host.class, EntityDataSerializers.INT);
    /** Whether it was shot open, before they were ready. */
    private static final EntityDataAccessor<Boolean> SPOILT = SynchedEntityData.defineId(Host.class, EntityDataSerializers.BOOLEAN);

    private int stageTicks;
    /** Whoever this grows on, for as long as they lie there. */
    @Nullable private UUID body;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientStageAge, clientFlinchAge = 1000;

    public Host(EntityType<? extends Host> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 34).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    private static Host put(ServerLevel level, Vec3 at, float yaw, boolean prisoner, Stage stage) {
        Host h = new Host(ModEntities.BROOD_HOST.get(), level);
        h.entityData.set(PRISONER, prisoner);
        h.entityData.set(STAGE, stage.ordinal());
        h.refreshDimensions();
        h.moveTo(at.x, at.y, at.z, yaw, 0);
        h.setYBodyRot(yaw);
        h.setYHeadRot(yaw);
        if (!prisoner) h.setHealth(22);
        level.addFreshEntity(h);
        return h;
    }

    static Host prisoner(ServerLevel level, Vec3 at, float yaw) {
        return put(level, at, yaw, true, Stage.WAITING);
    }

    // ------------------------------------------------------------------ bodies

    /** Everything near here that one of them could get into: whoever has died, and what is left of whatever has. */
    static List<Entity> bodies(Level level, Vec3 at, double range) {
        List<Entity> all = new ArrayList<>();
        for (Entity e : level.getEntities((Entity) null, AABB.ofSize(at, range * 2, 6, range * 2), Host::open)) all.add(e);
        return all;
    }

    /** Whether nothing has been in there yet. */
    static boolean open(Entity e) {
        if (e.isRemoved() || e.getPersistentData().getBoolean(USED)) return false;
        if (e instanceof Host h) return !h.prisoner() && h.stage() == Stage.WAITING && h.isAlive();
        if (e instanceof Ending end) return end.done();
        if (e instanceof Remains r) return r.upper();
        return !e.isInvisible() && EntityType.getKey(e.getType()).toString().equals("corpse:corpse");
    }

    static void use(Entity e) {
        e.getPersistentData().putBoolean(USED, true);
    }

    /** One of them is in. */
    static void enter(ServerLevel level, Entity body) {
        use(body);
        if (body instanceof Host h) {
            h.set(Stage.SWELLING);
            return;
        }
        Vec3 at = body instanceof Ending e ? e.out(0, 0, e.middle()) : body.position();
        put(level, at, body.getYRot(), false, Stage.SWELLING).body = body.getUUID();
    }

    /** Whatever dies near them is not left alone. */
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || dead instanceof Host || dead instanceof Crawler || dead instanceof BroodMother || dead.getBbWidth() < 0.35f || level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (dead.getType().is(net.minecraft.tags.EntityTypeTags.SKELETONS) || dead instanceof net.minecraft.world.entity.decoration.ArmorStand) return; // there has to be something on them
        AABB near = dead.getBoundingBox().inflate(28, 10, 28);
        if (level.getEntitiesOfClass(BroodMother.class, near, m -> m.isAlive()).isEmpty() && level.getEntitiesOfClass(Crawler.class, near, Crawler::isAlive).isEmpty()) return;
        Vec3 from = dead.position();
        float yaw = dead.getYRot();
        boolean person = dead instanceof ServerPlayer;
        level.getServer().tell(new TickTask(level.getServer().getTickCount() + (person ? 4 : 22), () -> { // by then it is known whether a body lies there already
            if (person && !level.getEntities((Entity) null, AABB.ofSize(from, 8, 6, 8), e -> e.tickCount < 12 && (e instanceof Ending || e instanceof Remains || EntityType.getKey(e.getType()).getNamespace().equals("corpse"))).isEmpty()) return;
            if (person && dead.getVehicle() instanceof Butcher) return;
            var floor = level.clip(new net.minecraft.world.level.ClipContext(from.add(0, 0.4, 0), from.add(0, -6, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, dead));
            if (floor.getType() != net.minecraft.world.phys.HitResult.Type.MISS) put(level, floor.getLocation(), yaw, false, Stage.WAITING);
        }));
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PRISONER, true);
        builder.define(STAGE, 0);
        builder.define(SPOILT, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STAGE.equals(key)) clientStageAge = 0;
        if (PRISONER.equals(key) || STAGE.equals(key)) refreshDimensions();
    }

    public boolean prisoner() {
        return entityData.get(PRISONER);
    }

    public Stage stage() {
        return Stage.values()[entityData.get(STAGE)];
    }

    public boolean spoilt() {
        return entityData.get(SPOILT);
    }

    /** A prisoner who has not been called yet. */
    boolean waiting() {
        return prisoner() && stage() == Stage.WAITING;
    }

    private void set(Stage stage) {
        entityData.set(STAGE, stage.ordinal());
        stageTicks = 0;
    }

    /** She has called, and they have heard it. */
    void call(BroodMother by) {
        if (waiting()) set(Stage.OPENING);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return prisoner() ? EntityDimensions.fixed(1.0f, 1.5f) : stage() == Stage.WAITING ? EntityDimensions.fixed(0.7f, 0.25f) : EntityDimensions.fixed(0.9f, 0.5f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Prisoner", prisoner());
        tag.putString("Stage", stage().name());
        tag.putInt("StageTicks", stageTicks);
        tag.putBoolean("Spoilt", spoilt());
        if (body != null) tag.putUUID("Body", body);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Prisoner")) entityData.set(PRISONER, tag.getBoolean("Prisoner"));
        for (Stage s : Stage.values()) if (s.name().equals(tag.getString("Stage"))) set(s);
        stageTicks = tag.getInt("StageTicks");
        entityData.set(SPOILT, tag.getBoolean("Spoilt"));
        if (tag.hasUUID("Body")) body = tag.getUUID("Body");
    }

    // ------------------------------------------------------------------ what happens to it

    @Override
    public void tick() {
        super.tick();
        yBodyRot = yHeadRot = getYRot();
        if (level().isClientSide) {
            clientStageAge++;
            clientFlinchAge++;
            return;
        }
        ServerLevel server = (ServerLevel) level();
        stageTicks++;
        if (body != null && stage() != Stage.OPEN && tickCount % 10 == 0 && server.getEntity(body) == null && tickCount > 40) body = null; // it holds together without them
        switch (stage()) {
            case WAITING -> {
                if (prisoner() || stageTicks < ROTS) break;
                discard();
            }
            case SWELLING -> {
                if (stageTicks % 34 == 6) playSound(ModSounds.HOST_SWELL.get(), 0.7f + stageTicks / 300f, 0.85f + stageTicks / 700f + random.nextFloat() * 0.1f);
                if (stageTicks >= SWELLS) set(Stage.OPENING);
            }
            case OPENING -> {
                if (stageTicks == 1) playSound(prisoner() ? ModSounds.HOST_SCREAM.get() : ModSounds.HOST_SWELL.get(), 2, 0.95f + random.nextFloat() * 0.1f);
                if (stageTicks % 9 == 0) Blood.burst(server, middle(), new Vec3(random.nextGaussian() * 0.3, 0.3, random.nextGaussian() * 0.3), 4, Blood.Kind.RED);
                if (stageTicks >= OPENS) hatch(server);
            }
            case OPEN -> {
                if (!prisoner() && stageTicks > SINKS) discard();
            }
        }
    }

    private Vec3 middle() {
        return prisoner() ? position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.25)).add(0, 0.65, 0) : position().add(0, 0.35, 0);
    }

    private void hatch(ServerLevel server) {
        set(Stage.OPEN);
        playSound(ModSounds.HOST_BURST.get(), 2.2f, 0.95f + random.nextFloat() * 0.1f);
        Vec3 at = middle(), ahead = Vec3.directionFromRotation(0, getYRot());
        for (int i = 0; i < 5; i++) Blood.burst(server, at, prisoner() ? ahead.add(random.nextGaussian() * 0.4, 0.3 + random.nextDouble() * 0.3, random.nextGaussian() * 0.4) : new Vec3(random.nextGaussian() * 0.6, 0.9, random.nextGaussian() * 0.6), 18, Blood.Kind.RED);
        int n = prisoner() ? 2 : 2 + random.nextInt(2);
        for (int i = 0; i < n && Crawler.room(server, at); i++) {
            Vec3 out = prisoner() ? ahead.yRot((i - (n - 1) / 2f) * 0.9f) : new Vec3(1, 0, 0).yRot(i * Mth.TWO_PI / n + getYRot());
            Crawler.hatch(server, at.add(out.scale(0.35)).subtract(0, 0.2, 0), (float) (Mth.atan2(out.z, out.x) * Mth.RAD_TO_DEG) - 90, out.scale(0.17).add(0, 0.16, 0));
        }
    }

    /** Before they were ready. */
    private void spoil(ServerLevel server) {
        entityData.set(SPOILT, true);
        set(Stage.OPEN);
        setHealth(getMaxHealth());
        playSound(ModSounds.HOST_BURST.get(), 1.6f, 1.2f);
        for (int i = 0; i < 4; i++) Blood.burst(server, middle(), new Vec3(random.nextGaussian() * 0.5, 0.5, random.nextGaussian() * 0.5), 16, Blood.Kind.RED);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (stage() == Stage.OPEN || source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.getEntity() instanceof Crawler || source.getEntity() instanceof BroodMother) return false;
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 6;
        if (level() instanceof ServerLevel server && amount >= getHealth()) {
            spoil(server);
            return true;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide) level().broadcastEntityEvent(this, VentRat.EVENT_FLINCH);
        return hit;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == VentRat.EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return prisoner() && stage() == Stage.WAITING ? ModSounds.HOST_MOAN.get() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 420;
    }

    @Override @Nullable protected SoundEvent getHurtSound(DamageSource source) { return prisoner() ? ModSounds.HOST_HURT.get() : ModSounds.ENDING_SQUELCH.get(); }
    @Override public boolean isPickable() { return super.isPickable() && stage() != Stage.OPEN; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return true; }
    @Override public boolean isEffectiveAi() { return false; }
    @Override public boolean skipAttackInteraction(Entity by) { return stage() == Stage.OPEN && by instanceof Player; }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(0.8);
    }
}
