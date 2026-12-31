package com.halcyon.entity;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A bed that the Ward has thrown. It comes down hard, slides, and lies there for a while. */
public class Hurled extends Entity {
    private static final EntityDataAccessor<Boolean> DOWN = SynchedEntityData.defineId(Hurled.class, EntityDataSerializers.BOOLEAN);
    private static final int STAYS = 260;
    private LivingEntity by;
    /** Only used on the client. */
    public int landed;

    public Hurled(EntityType<? extends Hurled> type, Level level) {
        super(type, level);
    }

    /** It gets there in so many ticks. */
    static void at(ServerLevel level, LivingEntity by, Vec3 from, Vec3 to, int ticks) {
        Hurled h = new Hurled(ModEntities.HURLED.get(), level);
        h.by = by;
        Vec3 d = to.subtract(from);
        h.setPos(from);
        h.setYRot(Walker.yaw(d));
        h.setDeltaMovement(d.x / ticks, d.y / ticks + 0.045 * ticks / 2, d.z / ticks);
        level.addFreshEntity(h);
    }

    public boolean down() {
        return entityData.get(DOWN);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DOWN, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (down()) landed++;
            else if (!isNoGravity()) {
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().add(0, -0.045, 0));
            }
            return;
        }
        if (tickCount > STAYS) discard();
        if (down()) {
            Vec3 v = getDeltaMovement();
            if (v.horizontalDistanceSqr() > 1e-4 || !onGround()) move(MoverType.SELF, v);
            setDeltaMovement(v.x * 0.8, onGround() ? 0 : v.y - 0.05, v.z * 0.8);
            return;
        }
        Vec3 v = getDeltaMovement();
        move(MoverType.SELF, v);
        boolean hit = horizontalCollision || verticalCollision;
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.45))) if (Spit.prey(p)) {
            p.invulnerableTime = 0;
            p.hurt(by != null ? damageSources().mobAttack(by) : damageSources().generic(), 16);
            p.setDeltaMovement(v.multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.3, 0));
            p.hurtMarked = true;
            hit = true;
        }
        setDeltaMovement(v.add(0, -0.045, 0));
        if (!hit) return;
        setDeltaMovement(Mth.clamp(v.x * 0.35, -.3, .3), 0, Mth.clamp(v.z * 0.35, -.3, .3));
        entityData.set(DOWN, true);
        playSound(ModSounds.WARD_CRASH.get(), 2.2f, 0.92f + random.nextFloat() * 0.16f);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldBeSaved() { return false; }
}
