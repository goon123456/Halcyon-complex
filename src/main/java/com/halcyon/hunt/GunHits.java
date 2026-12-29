package com.halcyon.hunt;

import com.halcyon.entity.HoundPart;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.SeeperPart;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.LogicalSide;

/** What bullets from Timeless and Classics do: wake everything in earshot, and take the hound apart. */
public final class GunHits {
    private GunHits() {}

    public static void onFire(GunFireEvent event) {
        if (event.getLogicalSide() == LogicalSide.SERVER && event.getShooter().level() instanceof ServerLevel level)
            Noise.emit(level, event.getShooter().position(), 64, event.getShooter());
    }

    public static void onHit(EntityHurtByGunEvent.Pre event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) return;
        Entity hurt = event.getHurtEntity();
        Inkhound hound = hurt instanceof Inkhound h ? h : hurt instanceof HoundPart p ? p.getParent() : null;
        Seeper seeper = hurt instanceof Seeper s ? s : hurt instanceof SeeperPart p ? p.getParent() : null;
        if (hound == null && seeper == null) return;
        Entity bullet = event.getBullet();
        Vec3 dir = bullet.getDeltaMovement();
        if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
        if (seeper != null) { // most of it is not there to be hit
            event.setBaseAmount(event.getBaseAmount() * seeper.shot(bullet.position(), dir.normalize(), event.getAttacker()));
            event.setHeadshot(false);
            return;
        }
        BodyZone zone = BodyZone.along(hound, bullet.position(), dir.normalize());
        event.setHeadshot(zone == BodyZone.HEAD);
        event.setBaseAmount(event.getBaseAmount() * zone.damage);
        hound.shot(zone, event.getBaseAmount(), dir.normalize());
    }
}
