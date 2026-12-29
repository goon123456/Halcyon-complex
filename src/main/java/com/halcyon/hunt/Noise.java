package com.halcyon.hunt;

import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Seeper;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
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
    }

    public static void onGameEvent(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Holder<GameEvent> what = event.getVanillaEvent();
        if (what.is(GameEvent.EXPLODE)) {
            emit(level, event.getEventPosition(), 64, event.getCause());
            return;
        }
        if (!(event.getCause() instanceof Player player) || player.isSpectator()) return;
        double radius = 0;
        if (what.is(GameEvent.STEP)) radius = player.isCrouching() ? 0 : player.isSprinting() ? 14 : 6;
        else if (what.is(GameEvent.HIT_GROUND)) radius = 10;
        else if (what.is(GameEvent.BLOCK_DESTROY) || what.is(GameEvent.BLOCK_PLACE)) radius = 16;
        else if (what.is(GameEvent.BLOCK_OPEN) || what.is(GameEvent.CONTAINER_OPEN)) radius = 10;
        else if (what.is(GameEvent.PROJECTILE_SHOOT) || what.is(GameEvent.EAT)) radius = 9;
        if (radius > 0) emit(level, event.getEventPosition(), radius, player);
    }

    /** Voices are what it likes best. */
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!player.isSpectator()) emit(player.serverLevel(), player.position(), 40, player);
    }
}
