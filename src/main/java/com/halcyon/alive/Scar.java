package com.halcyon.alive;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.blood.BloodPayload;
import com.halcyon.hunt.Noise;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Where a hallway has healed shut behind somebody.
 * It can never keep anyone for good: it gives way to bullets, blades and fists, two hands can part it, whatever hunts someone on the other side
 * comes through it, and after a minute or two it lets go by itself. It is never saved, so it is gone as well once nobody is near or the game is closed.
 */
public class Scar extends Entity {
    /** The hallway it fills: half of its width, and its height. */
    public static final float HALF = 2.5f, HIGH = 4, THICK = 0.45f;
    /** From how far closed on nobody gets through. */
    public static final float SOLID = 0.72f;
    private static final float HEALTH = 60;
    /** How many times two hands have to pull at it. Holding use does that five times a second. */
    private static final int PULLS = 18;
    private static final EntityDataAccessor<Boolean> ALONG_X = SynchedEntityData.defineId(Scar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SHUT = SynchedEntityData.defineId(Scar.class, EntityDataSerializers.FLOAT);

    /** Those that are in the way right now, on the server. */
    private static final java.util.Set<Scar> CLOSED = new java.util.concurrent.CopyOnWriteArraySet<>();

    private float health = HEALTH, pulled;
    private int left = 1200, still;
    private boolean opening, was;
    /** For the client: how far shut it was and is. */
    private float shown, before;

    public Scar(EntityType<? extends Scar> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = true;
    }

    /** @param at the middle of the hallway's floor */
    public static Scar grow(ServerLevel level, Vec3 at, boolean alongX, int lasts) {
        Scar scar = new Scar(ModEntities.SCAR.get(), level);
        scar.entityData.set(ALONG_X, alongX);
        scar.left = lasts;
        scar.setPos(at);
        level.addFreshEntity(scar);
        scar.sound(ModSounds.ALIVE_CLOSE.get(), 1.6f, 0.75f);
        Halcyon.LOGGER.info("CHECK hallway heals shut at {}", scar.blockPosition());
        return scar;
    }

    /** Which way the hallway runs. */
    public boolean alongX() {
        return entityData.get(ALONG_X);
    }

    public float shut() {
        return entityData.get(SHUT);
    }

    public float shut(float partial) {
        return Mth.lerp(partial, before, shown);
    }

    public boolean opening() {
        return opening;
    }

    /** It lets go. */
    public void open() {
        opening = true;
    }

    // ---- what it is
    @Override
    protected AABB makeBoundingBox() {
        boolean x = entityData != null && alongX();
        return new AABB(getX() - (x ? THICK : HALF), getY(), getZ() - (x ? HALF : THICK), getX() + (x ? THICK : HALF), getY() + HIGH, getZ() + (x ? HALF : THICK));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ALONG_X.equals(key)) setBoundingBox(makeBoundingBox());
    }

    @Override
    public boolean canBeCollidedWith() {
        return shut() >= SOLID;
    }

    @Override
    public boolean isPickable() {
        return shut() > 0.5f;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return shut() > 0.5f;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ALONG_X, false);
        builder.define(SHUT, 0f);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64 * 64;
    }

    // ---- what it does
    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            before = shown;
            shown += Mth.clamp(shut() - shown, -0.12f, 0.12f);
            return;
        }
        float shut = shut();
        if (shut >= SOLID) CLOSED.add(this); else CLOSED.remove(this);
        if (--left <= 0) opening = true;
        if (opening) {
            if (!was) sound(ModSounds.ALIVE_CLOSE.get(), 1.2f, 0.9f);
            was = true;
            shut -= 0.05f;
            entityData.set(SHUT, Math.max(0, shut));
            if (shut <= 0) discard();
            return;
        }
        pulled = Math.max(0, pulled - (tickCount % 20 == 0 ? 1 : 0));
        float to = 1 - 0.24f * Math.min(1, pulled / PULLS); // it gapes a little where it is pulled at, but not wide enough yet
        if (shut < SOLID && !level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.25), e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
            to = Math.min(to, 0.55f); // not on anyone. It waits for them to go on
            if (++still > 200) opening = true;
        }
        float next = shut < to ? Math.min(to, shut + 0.014f) : Math.max(to, shut - 0.02f);
        if (shut < 1 && next >= 1 && pulled == 0) for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(this) < 144)) PacketDistributor.sendToPlayer(player, new AnnexEndPayload(AnnexEndPayload.Step.QUAKE, 10));
        if (next != shut) entityData.set(SHUT, next);
        if (tickCount % 10 == 0 && next >= SOLID) push(level);
    }

    /** What is after somebody, or on its way to what it heard, tears it open. */
    private void push(ServerLevel level) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(0.7), m -> m.isAlive() && (m.getTarget() != null || m.getNavigation().isInProgress()))) {
            Vec3 at = new Vec3(alongX() ? getX() : mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, alongX() ? mob.getZ() : getZ());
            bleed(level, at, at.subtract(mob.getEyePosition()).normalize(), 5);
            lose(level, 6, null);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(level() instanceof ServerLevel level) || opening || amount <= 0 || isInvulnerableTo(source)) return false;
        Entity by = source.getDirectEntity();
        Vec3 from = by instanceof LivingEntity l ? l.getEyePosition() : by != null ? by.position().subtract(by.getDeltaMovement()) : source.getSourcePosition();
        if (from == null) from = position().add(0, 2, 0);
        Vec3 dir = by instanceof LivingEntity l ? l.getLookAngle() : by != null && by.getDeltaMovement().lengthSqr() > 1e-6 ? by.getDeltaMovement().normalize() : getBoundingBox().getCenter().subtract(from).normalize();
        Vec3 at = getBoundingBox().clip(from.subtract(dir.scale(3)), from.add(dir.scale(12))).orElse(new Vec3(getX(), Mth.clamp(from.y, getY() + 0.3, getY() + 3), getZ()));
        bleed(level, at, dir, Math.min(16, 3 + amount));
        lose(level, amount, source.getEntity());
        return true;
    }

    private void bleed(ServerLevel level, Vec3 at, Vec3 dir, float amount) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 64, new BloodPayload(-1, at.subtract(dir.scale(0.1)), dir.scale(-1), amount, Blood.Kind.RED, Blood.Style.CUT));
        Living.wound(level, at, Math.min(1.6f, 0.7f + amount * 0.05f));
    }

    private void lose(ServerLevel level, float amount, Entity by) {
        health -= amount;
        level.playSound(null, getX(), getY() + 1.6, getZ(), ModSounds.ALIVE_WOUND.get(), SoundSource.BLOCKS, 1, 0.7f + level.random.nextFloat() * 0.2f);
        if (health <= 0) tear(level, by);
    }

    private void tear(ServerLevel level, Entity by) {
        if (opening) return;
        opening = was = true;
        Vec3 middle = position().add(0, 1.7, 0);
        for (int i = 0; i < 4; i++) Blood.burst(level, middle.add(level.random.nextGaussian() * 0.5, level.random.nextGaussian() * 0.5, level.random.nextGaussian() * 0.5), new Vec3(alongX() ? i % 2 * 2 - 1 : 0, 0.15, alongX() ? 0 : i % 2 * 2 - 1), 14, Blood.Kind.RED);
        sound(ModSounds.GORE_TEAR.get(), 2, 0.7f);
        sound(ModSounds.ALIVE_WOUND.get(), 2, 0.5f);
        for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(this) < 9)) PacketDistributor.sendToPlayer(player, new GorePayload(0.5f));
        entityData.set(SHUT, Math.min(shut(), 0.6f));
        Halcyon.LOGGER.info("CHECK hallway torn open at {}", blockPosition());
    }

    /** With two hands. Every pull is heard. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || shut() < 0.5f) return InteractionResult.PASS;
        if (level() instanceof ServerLevel level && !opening) {
            pulled++;
            if (pulled % 4 == 1) {
                sound(ModSounds.GORE_STRETCH.get(), 1, 0.7f + 0.3f * pulled / PULLS);
                Noise.emit(level, player.position(), 22, player);
                Vec3 at = player.getEyePosition().add(player.getLookAngle());
                Blood.burst(level, at, player.getLookAngle().scale(-0.4), 3, Blood.Kind.RED);
            }
            if (pulled >= PULLS) tear(level, player);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY() + 1.6, getZ(), sound, SoundSource.BLOCKS, volume, pitch * (0.94f + random.nextFloat() * 0.12f));
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        CLOSED.remove(this);
    }

    /** Whether one of them hides these two from each other. */
    public static boolean between(Entity a, Entity b) {
        for (Scar scar : CLOSED) if (scar.level() == a.level() && scar.getBoundingBox().clip(a.getEyePosition(), b.getEyePosition()).isPresent()) return true;
        return false;
    }

    /** Whether something of it is where the middle of a hallway is. */
    public static boolean near(ServerLevel level, Vec3 at, double reach) {
        return !level.getEntitiesOfClass(Scar.class, AABB.ofSize(at, reach * 2, 8, reach * 2)).isEmpty();
    }

    /** Which way it looks. */
    public Direction.Axis axis() {
        return alongX() ? Direction.Axis.X : Direction.Axis.Z;
    }
}
