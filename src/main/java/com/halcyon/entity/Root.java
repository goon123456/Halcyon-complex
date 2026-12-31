package com.halcyon.entity;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the Paunch has grown under the floor. The tips of it come through first, and wave about, and whoever is still standing there when the
 * rest comes up goes up with it. It stays for a while and lashes at whoever is next to it.
 */
public class Root extends Entity {
    /** Ticks: until all of it comes up, until it goes down again, and until it has gone. client/RootRenderer.java moves it by these. */
    public static final int RISE = 19, SINK = 78, GONE = 92;
    public static final double TALL = 3.0;
    @Nullable private Paunch by;

    public Root(EntityType<? extends Root> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** One comes up out of the floor under this place, if there is one. */
    static void under(Paunch by, ServerPlayer who, Vec3 at) {
        ServerLevel level = (ServerLevel) by.level();
        Vec3 from = new Vec3(at.x, who.getY() + 0.6, at.z);
        BlockHitResult floor = level.clip(new ClipContext(from, from.add(0, -7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
        if (floor.getType() == HitResult.Type.MISS || floor.isInside() || by.distanceToSqr(floor.getLocation()) < 9) return;
        Root r = new Root(ModEntities.ROOT.get(), level);
        r.by = by;
        r.moveTo(floor.getLocation().x, floor.getLocation().y, floor.getLocation().z, by.getRandom().nextFloat() * 360, 0);
        level.addFreshEntity(r);
        r.playSound(ModSounds.GORE_STRETCH.get(), 1.7f, 0.75f + by.getRandom().nextFloat() * 0.15f);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            com.halcyon.client.Spatter.root(this);
            return;
        }
        if (by == null || !by.isAlive() && tickCount < SINK || tickCount > GONE) {
            discard();
            return;
        }
        if (tickCount == RISE) playSound(ModSounds.PAUNCH_GRAB.get(), 2f, 0.85f + random.nextFloat() * 0.2f);
        boolean up = tickCount == RISE || tickCount == RISE + 1, lash = tickCount > RISE + 10 && tickCount < SINK && tickCount % 16 == 0;
        if (!up && !lash) return;
        for (ServerPlayer p : ((ServerLevel) level()).getEntitiesOfClass(ServerPlayer.class, new AABB(position(), position()).inflate(1.2, 0, 1.2).expandTowards(0, TALL, 0), Spit::prey)) {
            if (p.position().subtract(position()).horizontalDistance() > (up ? 1.25 : 1.1) || by.held() == p || p.invulnerableTime > 12 && !up) continue;
            if (p.getHealth() + p.getAbsorptionAmount() <= 2 && Spit.drown(by, p)) continue;
            if (!Spit.hurt(by, p, up ? 9 : 5, 0.35f)) continue;
            Vec3 out = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.setDeltaMovement(out.x * 0.28, up ? 0.78 : 0.2, out.z * 0.28);
            p.hurtMarked = true;
            if (up) discardOthers(p);
        }
    }

    /** Nobody is thrown up by two of them at once. */
    private void discardOthers(ServerPlayer p) {
        for (Root r : level().getEntitiesOfClass(Root.class, p.getBoundingBox().inflate(1.5, 3, 1.5), r -> r != this && r.tickCount < RISE)) r.discard();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.5, TALL, 1.5); }
}
