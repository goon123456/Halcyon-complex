package com.halcyon.entity;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One mouthful in the air. */
public class Gob extends Entity {
    static final double FALL = 0.05;
    private static final byte EVENT_LAND = 60;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Gob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(Gob.class, EntityDataSerializers.FLOAT);

    @Nullable private Mob by;
    /** Somebody who has a piece of the Paunch in them. Theirs is for creatures, and goes past people. */
    @Nullable private ServerPlayer from;
    private int landed;

    public Gob(EntityType<? extends Gob> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** The way something has to be thrown for it to come down there after this many ticks. */
    static Vec3 way(Vec3 from, Vec3 to, double ticks) {
        return to.subtract(from).scale(1 / ticks).add(0, FALL * (ticks + 1) / 2, 0);
    }

    /** Throws one. size: about half as wide as it is, in blocks, times two; from 0.3 to 1. */
    static Gob toss(ServerLevel level, Mob by, Vec3 from, Vec3 to, double ticks, Spit kind, float size) {
        Gob g = new Gob(ModEntities.GOB.get(), level);
        g.by = by;
        g.entityData.set(KIND, kind.ordinal());
        g.entityData.set(SIZE, size);
        g.setPos(from);
        g.setDeltaMovement(way(from, to, ticks));
        level.addFreshEntity(g);
        return g;
    }

    /** The same thing out of a person. */
    public static void spit(ServerLevel level, ServerPlayer by, Vec3 at, Vec3 v, float size) {
        Gob g = new Gob(ModEntities.GOB.get(), level);
        g.from = by;
        g.entityData.set(KIND, Spit.ACID.ordinal());
        g.entityData.set(SIZE, size);
        g.setPos(at);
        g.setDeltaMovement(v);
        level.addFreshEntity(g);
    }

    private java.util.List<net.minecraft.world.entity.LivingEntity> creatures(ServerLevel level, net.minecraft.world.phys.AABB in) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, in, e -> e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player));
    }

    public Spit kind() {
        return Spit.values()[Mth.clamp(entityData.get(KIND), 0, Spit.values().length - 1)];
    }

    public float size() {
        return entityData.get(SIZE);
    }

    public boolean landed() {
        return landed > 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (landed > 0) {
            if (++landed > 3 && !level().isClientSide) discard();
            return;
        }
        Vec3 v = getDeltaMovement(), from = position(), to = from.add(v);
        BlockHitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
        if (level() instanceof ServerLevel server) {
            boolean met = false;
            if (from != null) for (var e : creatures(server, new net.minecraft.world.phys.AABB(position(), to).inflate(1))) met |= e.getBoundingBox().inflate(0.1 + size() * 0.25).clip(position(), to).isPresent();
            else for (ServerPlayer p : server.players()) met |= Spit.prey(p) && p.getBoundingBox().inflate(0.15 + size() * 0.3).clip(from, to).isPresent();
            if (met || wall.getType() != HitResult.Type.MISS) {
                setPos(to);
                land(server, wall.getType() == HitResult.Type.MISS ? Direction.UP : wall.getDirection(), v);
                return;
            }
            if (tickCount > 160 || by == null && from == null) discard();
        } else com.halcyon.client.Spatter.trail(this);
        setPos(to);
        setDeltaMovement(v.add(0, -FALL, 0));
    }

    private void land(ServerLevel level, Direction on, Vec3 v) {
        landed = 1;
        level.broadcastEntityEvent(this, EVENT_LAND);
        playSound(ModSounds.SPIT_LAND.get(), 0.9f + size(), 1.25f - 0.35f * size() + random.nextFloat() * 0.12f);
        if (kind() == Spit.ACID) playSound(ModSounds.SPIT_HISS.get(), 0.9f, 0.9f + random.nextFloat() * 0.2f);
        if (from != null) {
            for (var e : creatures(level, getBoundingBox().inflate(1 + size() * 1.6))) {
                double d = Math.sqrt(e.getBoundingBox().distanceToSqr(position()));
                if (d > 0.6 + size() * 1.5) continue;
                e.invulnerableTime = 0;
                e.hurt(new DamageSource(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(com.halcyon.deco.Puddle.DISSOLVING), this, from), (float) (22 * (1 - 0.5 * d / (0.6 + size() * 1.5))));
            }
            kind().settle(level, null, position(), on, size());
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (by == null) return;
        double reach = 0.6 + size() * 1.5;
        Set<UUID> had = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            double d = p.getBoundingBox().getCenter().distanceTo(position()) - 0.7;
            if (d < reach && had.add(p.getUUID())) kind().hit(by, p, (float) ((0.8 + size() * 0.5) * (d < 0.5 ? 1 : 1 - 0.6 * (d - 0.5) / reach)), v);
        }
        kind().settle(level, by, position(), on, size());
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id != EVENT_LAND) {
            super.handleEntityEvent(id);
            return;
        }
        landed = 1;
        com.halcyon.client.Spatter.land(position(), getDeltaMovement(), kind(), size());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(SIZE, 0.5f);
    }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) { entityData.set(KIND, tag.getInt("Kind")); if (tag.contains("Size")) entityData.set(SIZE, tag.getFloat("Size")); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
