package com.halcyon.hunt;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.VentRat;
import com.halcyon.entity.Viper;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;

/** Lacquer ignores light, heat and music. It does not ignore sound made by people. */
public final class Noise {
    private Noise() {}

    /** Every creature within reach of the sound turns towards it. */
    public static void emit(ServerLevel level, Vec3 pos, double radius, Entity source) {
        com.halcyon.facility.Director.noise(source, radius);
        if (com.halcyon.entity.Hideout.hides(source)) { // it comes from a locker, and that is all that they can tell
            com.halcyon.entity.Hideout.of(source).noise(radius);
            source = null;
        }
        for (Inkhound hound : level.getEntitiesOfClass(Inkhound.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = hound.position().distanceTo(pos);
            if (d <= radius) hound.hear(pos, (float) (1 - d / radius), source);
        }
        for (Seeper seeper : level.getEntitiesOfClass(Seeper.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = seeper.position().distanceTo(pos);
            if (d <= radius) seeper.hear(pos, (float) (1 - d / radius), source);
        }
        for (Moth moth : level.getEntitiesOfClass(Moth.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = moth.position().distanceTo(pos);
            if (d <= radius) moth.hear(pos, (float) (1 - d / radius), source);
        }
        for (Viper viper : level.getEntitiesOfClass(Viper.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = viper.position().distanceTo(pos);
            if (d <= radius) viper.hear(pos, (float) (1 - d / radius), source);
        }
        for (Rosemaw rose : level.getEntitiesOfClass(Rosemaw.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = rose.position().distanceTo(pos);
            if (d <= radius) rose.hear(pos, (float) (1 - d / radius), source);
        }
        for (Butcher butcher : level.getEntitiesOfClass(Butcher.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = butcher.position().distanceTo(pos);
            if (d <= radius) butcher.hear(pos, (float) (1 - d / radius), source);
        }
        for (Swallower s : level.getEntitiesOfClass(Swallower.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2))) {
            double d = s.position().distanceTo(pos);
            if (d <= radius) s.hear(pos, (float) (1 - d / radius), source);
        }
        for (com.halcyon.entity.Paunch p : level.getEntitiesOfClass(com.halcyon.entity.Paunch.class, AABB.ofSize(pos, 40, 40, 40))) p.hear(pos, radius, source);
        for (com.halcyon.entity.Titan t : level.getEntitiesOfClass(com.halcyon.entity.Titan.class, AABB.ofSize(pos, 72, 40, 72))) t.hear(pos, radius, source);
        if (radius >= 64) for (VentRat rat : level.getEntitiesOfClass(VentRat.class, AABB.ofSize(pos, 52, 52, 52))) rat.hear(pos, radius);
        echoes(level, pos, radius, source);
    }

    /** Lets one creature hear something, however far away it is. */
    public static void tell(net.minecraft.world.entity.Mob mob, Vec3 pos, float loudness, Player who) {
        switch (mob) {
            case Inkhound m -> m.hear(pos, loudness, who);
            case Seeper m -> m.hear(pos, loudness, who);
            case Moth m -> m.hear(pos, loudness, who);
            case Viper m -> m.hear(pos, loudness, who);
            case Rosemaw m -> m.hear(pos, loudness, who);
            case Butcher m -> m.hear(pos, loudness, who);
            case Swallower m -> m.hear(pos, loudness, who);
            case Echo m -> m.hear(pos, loudness, who);
            default -> {}
        }
    }

    /** An Echo hears half as far again as anything else, and something very loud right beside it is too much. */
    private static void echoes(ServerLevel level, Vec3 pos, double radius, Entity source) {
        double far = radius * 1.5;
        for (Echo echo : level.getEntitiesOfClass(Echo.class, AABB.ofSize(pos, far * 2, far * 2, far * 2))) {
            double d = echo.position().distanceTo(pos);
            if (radius >= 64 && d < Echo.TOO_LOUD) echo.deafen();
            if (d <= far) echo.hear(pos, (float) (1 - d / far), source);
        }
    }

    /** A flare hisses. Only an Echo cares, and it goes for the hiss. With a holder it finds them, without one it finds only the flare. */
    public static void hiss(ServerLevel level, Vec3 pos, double radius, Entity holder) {
        echoes(level, pos, radius, holder);
    }

    public static void onGameEvent(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Holder<GameEvent> what = event.getVanillaEvent();
        if (what.is(GameEvent.EXPLODE)) {
            emit(level, event.getEventPosition(), 64, event.getCause());
            return;
        }
        if (what.is(GameEvent.PROJECTILE_LAND) && event.getCause() instanceof Projectile thrown && thrown.getOwner() instanceof Player) {
            echoes(level, event.getEventPosition(), 14, null); // a thrown stone sends it the wrong way
            return;
        }
        if (!(event.getCause() instanceof Player player) || player.isSpectator()) return;
        double radius = 0;
        if (what.is(GameEvent.STEP)) radius = player.isCrouching() ? 0 : player.isSprinting() ? 14 : 8;
        else if (what.is(GameEvent.HIT_GROUND)) radius = 10;
        else if (what.is(GameEvent.BLOCK_DESTROY) || what.is(GameEvent.BLOCK_PLACE)) radius = 16;
        else if (what.is(GameEvent.BLOCK_OPEN) || what.is(GameEvent.CONTAINER_OPEN)) radius = 10;
        else if (what.is(GameEvent.PROJECTILE_SHOOT) || what.is(GameEvent.EAT)) radius = player.isCrouching() && what.is(GameEvent.PROJECTILE_SHOOT) ? 0 : 9;
        if (what.is(GameEvent.STEP) || what.is(GameEvent.HIT_GROUND)) radius = com.halcyon.graft.Grafts.step(player, radius);
        if (radius > 0) emit(level, event.getEventPosition(), radius, player);
    }

    /** Voices are what it likes best. */
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!player.isSpectator()) emit(player.serverLevel(), player.position(), 40, player);
    }
}
