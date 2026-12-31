package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.halcyon.network.BarrelPayload;
import com.tacz.guns.api.event.server.AmmoHitBlockEvent;
import com.tacz.guns.entity.EntityKineticBullet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/** Where the gun of each player points, seen from their eyes: that is where its bullets go. The players' own games say so, see client/GunWeight.java. */
public final class Barrel {
    private static final Map<Player, Vector3f> pointing = new WeakHashMap<>();

    private Barrel() {}

    public static void onPayload(BarrelPayload to, IPayloadContext context) {
        Vector3f way = new Vector3f(to.right(), to.up(), to.back());
        if (!way.isFinite() || way.length() < 0.5f || way.x * way.x + way.y * way.y < 1e-6f && way.z < 0) pointing.remove(context.player());
        else pointing.put(context.player(), way.normalize());
    }

    /** For tools/checks/shots.sh: which way each bullet starts and where in a wall it ends, as the server has it. */
    public static void check() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide && e.getEntity() instanceof EntityKineticBullet b && b.getOwner() instanceof Player p)
                log("start", b, p, b.getDeltaMovement().normalize());
        });
        NeoForge.EVENT_BUS.addListener((AmmoHitBlockEvent e) -> {
            if (!e.getLevel().isClientSide && e.getAmmo().getOwner() instanceof Player p) log("end", e.getAmmo(), p, e.getHitResult().getLocation());
        });
    }

    private static void log(String what, EntityKineticBullet b, Player p, Vec3 at) {
        Halcyon.LOGGER.info("CHECK shot {} {} {} {} {} {} {} look {} {}", what, p.getScoreboardName(), System.currentTimeMillis(), b.getId(), at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    /** Pitch, or yaw, of a shot by somebody who looks there. */
    public static float turned(LivingEntity shooter, float pitch, float yaw, boolean askYaw) {
        Vector3f way = shooter instanceof Player player && !player.level().isClientSide ? pointing.get(player) : null;
        if (way == null) return askYaw ? yaw : pitch;
        Vec3 to = turned(way, pitch, yaw);
        return askYaw ? yaw + Mth.wrapDegrees((float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG) - yaw) : (float) (-Math.asin(Mth.clamp(to.y, -1, 1)) * Mth.RAD_TO_DEG);
    }

    /** The same way in the world. */
    public static Vec3 turned(Vector3f way, float pitch, float yaw) {
        Vec3 ahead = Vec3.directionFromRotation(pitch, yaw), above = Vec3.directionFromRotation(pitch - 90, yaw);
        return ahead.scale(-way.z).add(above.scale(way.y)).add(ahead.cross(above).scale(way.x)).normalize();
    }
}
