package com.halcyon.entity;

import com.halcyon.deco.Mains;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The Long Man, in a length of the main somewhere else on his floor. Now and then he goes past, for a good while. Everybody sees the same: it goes by the time of the world. */
public class Passing extends Entity {
    private static final float STEP = 0.13f;
    @Nullable private Mains.Run run;
    private boolean looked;

    public Passing(EntityType<? extends Passing> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    public static void keep(ServerLevel level, BlockPos pos) {
        if (LongMan.over(level, pos) || !level.getEntitiesOfClass(Passing.class, new AABB(pos).inflate(1)).isEmpty()) return;
        Passing p = new Passing(ModEntities.PASSING.get(), level);
        p.setPos(Vec3.atCenterOf(pos));
        level.addFreshEntity(p);
    }

    @Nullable
    public Mains.Run run() {
        return run;
    }

    /** How far along it his head is. Mostly that is past the end of it. */
    public double headAt(float partial) {
        long every = 2300 + Math.floorMod(blockPosition().asLong() * 31, 900L);
        return (Math.floorMod(level().getGameTime() + blockPosition().asLong() * 17, every) + partial) * STEP - 3;
    }

    @Override
    public void tick() {
        if (run == null && (!looked || tickCount % 20 == 0)) {
            looked = true;
            run = Mains.trace(level(), blockPosition());
        }
        if (!(level() instanceof ServerLevel server) || run == null) return;
        if (tickCount % 100 == 0 && LongMan.over(server, blockPosition())) discard();
        double head = headAt(0);
        if (head < 0 || head > run.length() + LongMan.WHOLE) return;
        if (tickCount % 50 == 0) server.playSound(null, blockPosition(), (random.nextInt(4) == 0 ? ModSounds.LONGMAN_KNOCK : ModSounds.LONGMAN_SLIDE).get(), SoundSource.HOSTILE, 0.8f, 0.9f + random.nextFloat() * 0.1f);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 64 * 64; }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(32);
    }
}
