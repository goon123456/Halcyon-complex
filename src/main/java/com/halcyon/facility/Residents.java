package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.entity.Frost;
import com.halcyon.entity.VentRat;
import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Who lives on which floor. Two or three of them are about at once, never more, and they come one at a time: out of sight, some way off,
 * and never near the lift or in a room with a door that is safe. After each one it stays quiet for a while.
 */
final class Residents {
    private static final int[] AT_ONCE = {2, 3, 3, 3};
    private static final List<List<Supplier<? extends EntityType<? extends Mob>>>> FLOORS = List.of(
            List.of(ModEntities.INKHOUND, ModEntities.GUISE, ModEntities.ROSEMAW),
            List.of(ModEntities.MOTH, ModEntities.VIPER, ModEntities.NOCTURNAL, ModEntities.GLUTTON),
            List.of(ModEntities.SEEPER, ModEntities.REEF, ModEntities.ECHO, ModEntities.ANACONDA),
            List.of(ModEntities.GULLET, ModEntities.INKHOUND, ModEntities.NOCTURNAL, ModEntities.REEF, ModEntities.ECHO, ModEntities.GLUTTON));
    /** Some have a favourite room. */
    private static final Map<String, Supplier<? extends EntityType<? extends Mob>>> ROOMS = Map.ofEntries(
            Map.entry("dorms", ModEntities.ROSEMAW), Map.entry("kitchen", ModEntities.INKHOUND), Map.entry("atrium", ModEntities.GUISE), Map.entry("cafeteria", ModEntities.GUISE),
            Map.entry("specimens", ModEntities.MOTH), Map.entry("library", ModEntities.VIPER), Map.entry("theatre", ModEntities.NOCTURNAL), Map.entry("medbay", ModEntities.NOCTURNAL), Map.entry("containment", ModEntities.GLUTTON),
            Map.entry("pumps", ModEntities.SEEPER), Map.entry("valves", ModEntities.SEEPER), Map.entry("tunnel", ModEntities.REEF), Map.entry("turbines", ModEntities.ECHO), Map.entry("reactor", ModEntities.ECHO), Map.entry("maze", ModEntities.ANACONDA),
            Map.entry("cavern", ModEntities.GULLET), Map.entry("pool", ModEntities.GULLET));
    private static final Map<String, Long> NEXT = new HashMap<>();

    private record Spot(BlockPos at, @Nullable String room) {}

    static void forget() {
        NEXT.clear();
    }

    static void tick(ServerLevel level) {
        if (level.getGameTime() % 40 != 0 || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)) return;
        Map<Annex.Place, List<ServerPlayer>> floors = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            Annex.Place place = player.isSpectator() || !player.isAlive() ? null : Annex.place(level, player.blockPosition());
            if (place != null) floors.computeIfAbsent(place, k -> new ArrayList<>()).add(player);
        }
        floors.forEach((place, players) -> {
            String key = place.key() + "/" + place.floor();
            long now = level.getGameTime();
            Long next = NEXT.putIfAbsent(key, now + 900 + level.random.nextInt(900)); // a while to look round first
            if (next == null || now < next || count(place) >= AT_ONCE[place.floor()]) return;
            if (send(place, players) != null) NEXT.put(key, now + 1200 + level.random.nextInt(1600));
        });
    }

    private static int count(Annex.Place place) {
        int n = 0;
        for (Mob mob : place.level().getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && !(m instanceof Frost) && !(m instanceof VentRat)
                && EntityType.getKey(m.getType()).getNamespace().equals(Halcyon.MODID))) if (place.equals(Annex.place(place.level(), mob.blockPosition()))) n++;
        return n;
    }

    /** Tries to bring one more on to the floor. */
    @Nullable
    static Mob send(Annex.Place place, List<ServerPlayer> players) {
        ServerLevel level = place.level();
        Floor floor = place.plan().floors.get(place.floor());
        List<Spot> spots = new ArrayList<>();
        for (BlockPos at : floor.crossings()) spots.add(new Spot(place.real(at), null));
        for (Floor.Room room : floor.rooms) if (room.kind == Floor.Kind.OPEN && ROOMS.containsKey(room.name) && !room.used.isEmpty()) {
            Canvas.Way way = room.used.getFirst();
            int[] p = room.canvas.on(way.side(), way.along(), 2);
            BlockPos in = new BlockPos(p[0] - room.w / 2, 0, p[1] - room.d / 2).rotate(room.turn);
            spots.add(new Spot(place.real(new BlockPos(floor.baseX + room.x + in.getX(), floor.y, floor.baseZ + room.z + in.getZ())), room.name));
        }
        for (int i = 0; i < 40; i++) {
            Spot spot = spots.get(level.random.nextInt(spots.size()));
            Vec3 at = Vec3.atBottomCenterOf(spot.at);
            double near = Double.MAX_VALUE;
            boolean seen = false;
            for (ServerPlayer player : players) {
                double d = player.position().distanceTo(at);
                near = Math.min(near, d);
                seen |= d < 80 && level.clip(new ClipContext(player.getEyePosition(), at.add(0, 1.2, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
            }
            if (seen || near < 26 || near > 76 || !level.isPositionEntityTicking(spot.at)) continue;
            if (place.floor() == 0 && place.real(new BlockPos(0, spot.at.getY(), 0)).closerThan(spot.at, 26)) continue; // not by the lift
            List<Supplier<? extends EntityType<? extends Mob>>> all = FLOORS.get(place.floor());
            EntityType<? extends Mob> type = (spot.room != null && level.random.nextInt(3) > 0 ? ROOMS.get(spot.room) : all.get(level.random.nextInt(all.size()))).get();
            if (!level.noCollision(new AABB(at, at).inflate(type.getWidth() / 2, 0, type.getWidth() / 2).expandTowards(0, type.getHeight(), 0).move(0, 0.05, 0))) continue;
            Mob mob = type.create(level);
            if (mob == null) return null;
            mob.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot.at), MobSpawnType.SPAWNER, null);
            level.addFreshEntityWithPassengers(mob);
            Halcyon.LOGGER.debug("{} comes to floor {} at {}, {} blocks away", EntityType.getKey(type), place.floor(), spot.at, Math.round(near));
            return mob;
        }
        return null;
    }

    private Residents() {}
}
