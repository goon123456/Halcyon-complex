package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.graft.Grafts;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What comes out of the pouch. It lies where it lands and screams, and everything goes to look, until one of them has it or it bursts. */
public class Foundling extends Entity {
    public static final int LASTS = 180;
    private static final double HEARD = 26;

    public Foundling(EntityType<? extends Foundling> type, Level level) {
        super(type, level);
    }

    public static void bear(ServerLevel level, Vec3 at, Vec3 v, Player by) {
        Foundling f = new Foundling(ModEntities.FOUNDLING.get(), level);
        f.moveTo(at.x, at.y, at.z, by.getYRot(), 0);
        f.setDeltaMovement(v.add(by.getDeltaMovement().multiply(1, 0, 1)));
        level.addFreshEntity(f);
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(getDeltaMovement().add(0, -0.05, 0));
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().multiply(onGround() ? 0.55 : 0.98, 0.98, onGround() ? 0.55 : 0.98));
        if (!(level() instanceof ServerLevel level)) return;
        if (tickCount % 26 == 4) playSound((tickCount / 26 % 3 == 2 ? ModSounds.CRAWLER_HURT : ModSounds.CRAWLER_CHITTER).get(), 1.8f, 1.15f + random.nextFloat() * 0.15f);
        if (tickCount % 10 == 0 && tickCount > 5) {
            Noise.emit(level, position(), HEARD, this);
            for (Mob m : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(HEARD), Mob::isAlive)) {
                if (m.distanceTo(this) < HEARD) Grafts.lure(m, position());
                if (tickCount > 50 && m.distanceTo(this) < m.getBbWidth() / 2 + 0.9) {
                    burst(level);
                    return;
                }
            }
        }
        if (tickCount >= LASTS) burst(level);
    }

    private void burst(ServerLevel level) {
        Blood.burst(level, position().add(0, 0.15, 0), new Vec3(0, 0.35, 0), 18, Blood.Kind.RED);
        playSound(ModSounds.CRAWLER_DEATH.get(), 1.4f, 1.1f);
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level() instanceof ServerLevel level && !isRemoved() && tickCount > 3) burst(level);
        return true;
    }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
