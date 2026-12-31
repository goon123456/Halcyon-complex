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
import net.minecraft.server.MinecraftServer;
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
 * Who lives on which floor. A handful of them are about at once, and they come one at a time: out of sight, some way off,
 * and never near the lift or in a room with a door that is safe. The next one is never long in coming.
 */
final class Residents {
    /** Some have a favourite room. */
    private static final Map<String, Supplier<? extends EntityType<? extends Mob>>> ROOMS = Map.ofEntries(
            Map.entry("dorms", ModEntities.ROSEMAW), Map.entry("kitchen", ModEntities.INKHOUND), Map.entry("atrium", ModEntities.GUISE), Map.entry("cafeteria", ModEntities.GUISE),
            Map.entry("specimens", ModEntities.MOTH), Map.entry("library", ModEntities.VIPER), Map.entry("theatre", ModEntities.NOCTURNAL), Map.entry("medbay", ModEntities.NOCTURNAL), Map.entry("containment", ModEntities.GLUTTON),
            Map.entry("greenhouse", ModEntities.ROSEMAW), Map.entry("orchard", ModEntities.ROSEMAW), Map.entry("cellar", ModEntities.MOTH), Map.entry("fishery", ModEntities.ANACONDA), Map.entry("compost", ModEntities.VIPER),
            Map.entry("cellblock", ModEntities.INKHOUND), Map.entry("exercise", ModEntities.REEF), Map.entry("chapel", ModEntities.NOCTURNAL), Map.entry("morgue", ModEntities.GLUTTON), Map.entry("showers", ModEntities.SEEPER),
            Map.entry("pumps", ModEntities.SEEPER), Map.entry("valves", ModEntities.SEEPER), Map.entry("tunnel", ModEntities.REEF), Map.entry("turbines", ModEntities.ECHO), Map.entry("reactor", ModEntities.ECHO), Map.entry("maze", ModEntities.ANACONDA),
            Map.entry("cavern", ModEntities.GULLET), Map.entry("pool", ModEntities.GULLET));
    private static final Map<String, Long> NEXT = new HashMap<>();

    record Spot(BlockPos at, @Nullable String room) {}

    static void forget() {
        NEXT.clear();
        Director.forget();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        boolean more = server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING);
        Director.fade();
        Map<Annex.Zone, List<ServerPlayer>> zones = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Annex.Zone zone = player.isSpectator() || !player.isAlive() || player.level().getDifficulty() == Difficulty.PEACEFUL ? null : Annex.zone(player.level(), player.blockPosition());
            if (zone != null) zones.computeIfAbsent(zone, k -> new ArrayList<>()).add(player);
        }
        zones.forEach((zone, players) -> {
            com.halcyon.lift.Meltdown melt = Ruin.melt(zone);
            int times = melt == null ? 0 : melt.times();
            if (melt != null && zone instanceof Site && melt.choked(server)) return; // nothing is left there for now
            ServerLevel level = zone.level();
            String key = zone.key() + "/" + zone.slot();
            long now = level.getGameTime();
            List<Mob> here = here(zone);
            if (!alone(zone)) Director.tick(zone, players, here); // that one needs nobody to tell it
            if (!more) return; // those that are there go on looking, but nobody new comes
            if (empty(zone)) return;
            if (zone instanceof Annex.Place place && Lockdown.dark(place)) return; // that brings its own
            Long next = NEXT.putIfAbsent(key, now + 500 + level.random.nextInt(500)); // a while to look round first
            if (next == null || now < next || here.size() >= (alone(zone) ? Maze.PAIR : zone.atOnce() + players.size() / 3 + Ruin.more(times))) return;
            Mob mob = send(zone, players);
            if (mob != null) NEXT.put(key, now + (long) ((500 + level.random.nextInt(700)) * Ruin.sooner(times)));
        });
    }

    /** The lights went out: whoever is about comes closer, and if nobody is, somebody turns up. */
    static void stir(Annex.Zone zone, List<ServerPlayer> players) {
        List<Mob> here = here(zone);
        if (here.isEmpty()) send(zone, players);
        else Director.push(zone, players, here);
    }

    /** Somebody bleeds: it draws whoever is about, and if nobody is, somebody comes. */
    static void smell(Annex.Zone zone, ServerPlayer player) {
        ServerLevel level = zone.level();
        if (level.getDifficulty() == Difficulty.PEACEFUL || com.halcyon.infection.Infection.immune(player) || alone(zone) || empty(zone)) return;
        List<Mob> here = here(zone);
        if (!here.isEmpty()) Director.push(zone, List.of(player), here);
        else if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)) send(zone, List.of(player));
    }

    /** Whether one of them is already after somebody there. */
    static boolean hunting(Annex.Zone zone) {
        return here(zone).stream().anyMatch(mob -> mob.getTarget() instanceof ServerPlayer);
    }

    /** Those at the site over some lift. */
    static List<Mob> above(MinecraftServer server, int id) {
        List<Mob> all = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) com.halcyon.lift.Lifts.get(server).sites(level, (which, lift) -> {
            if (which == id) here(new Site(level, id, lift.subtract(Surface.LIFT))).forEach(all::add);
        });
        return all;
    }

    private static List<Mob> here(Annex.Zone zone) {
        List<Mob> all = new ArrayList<>();
        for (Mob mob : zone.level().getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && !(m instanceof Frost) && !(m instanceof com.halcyon.entity.Cast) && !(m instanceof com.halcyon.entity.Proctor) && !(m instanceof com.halcyon.entity.Paunch) && !(m instanceof com.halcyon.entity.Titan) && !(m instanceof com.halcyon.entity.Stray) && !(m instanceof com.halcyon.entity.Husk) && !(m instanceof com.halcyon.entity.Cud) && !(m instanceof com.halcyon.entity.BroodMother) && !(m instanceof com.halcyon.entity.Crawler) && !(m instanceof com.halcyon.entity.Host) && !(m instanceof VentRat) && !(m instanceof com.halcyon.entity.Lodger) && !(m instanceof com.halcyon.entity.Hollow)
                && EntityType.getKey(m.getType()).getNamespace().equals(Halcyon.MODID))) if (zone.equals(Annex.zone(zone.level(), mob.blockPosition()))) all.add(mob);
        return all;
    }

    /** Where nobody lives but the two of the maze. */
    static boolean alone(Annex.Zone zone) {
        return zone instanceof Annex.Place place && Theme.of(place.floor()).maze();
    }

    /** Where nobody lives but the one who keeps it. */
    private static boolean empty(Annex.Zone zone) {
        return zone instanceof Annex.Place place && Theme.of(place.floor()).trials();
    }

    static List<Mob> present(Annex.Zone zone) {
        return here(zone);
    }

    static List<Spot> spots(Annex.Place place) {
        Floor floor = place.plan().floors.get(place.floor());
        List<Spot> spots = new ArrayList<>();
        for (BlockPos at : floor.crossings()) spots.add(new Spot(place.real(at), null));
        for (Floor.Room room : floor.rooms) if (room.kind == Floor.Kind.OPEN && ROOMS.containsKey(room.name) && !room.used.isEmpty() && !Grown.shut(place, room)) {
            Canvas.Way way = room.used.getFirst();
            int[] p = room.canvas.on(way.side(), way.along(), 2);
            BlockPos in = new BlockPos(p[0] - room.w / 2, 0, p[1] - room.d / 2).rotate(room.turn);
            spots.add(new Spot(place.real(new BlockPos(floor.baseX + room.x + in.getX(), floor.y, floor.baseZ + room.z + in.getZ())), room.name));
        }
        return spots;
    }

    static EntityType<? extends Mob> kind(int floor, @Nullable String room, net.minecraft.util.RandomSource random) {
        List<Supplier<? extends EntityType<? extends Mob>>> all = Guests.residents(floor);
        Supplier<? extends EntityType<? extends Mob>> liked = room == null ? null : ROOMS.get(room);
        if (liked != null && all.contains(liked) && random.nextInt(3) == 0) return liked.get(); // some have a favourite room
        return (random.nextInt(5) < 2 ? all.getFirst() : all.get(random.nextInt(all.size()))).get(); // the floor is known for the first of them
    }

    /** Tries to bring one more in. */
    @Nullable
    static Mob send(Annex.Zone zone, List<ServerPlayer> players) {
        if (empty(zone)) return null;
        ServerLevel level = zone.level();
        List<Spot> spots = zone.spots();
        for (int i = 0; i < 60 && !spots.isEmpty(); i++) {
            Spot spot = spots.get(level.random.nextInt(spots.size()));
            Vec3 at = Vec3.atBottomCenterOf(spot.at);
            double near = Double.MAX_VALUE;
            boolean seen = false;
            for (ServerPlayer player : players) {
                double d = player.position().distanceTo(at);
                near = Math.min(near, d);
                seen |= d < 90 && level.clip(new ClipContext(player.getEyePosition(), at.add(0, 1.2, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
            }
            if (seen || near < 24 || near > (i < 40 ? 56 : 76) || !level.isPositionEntityTicking(spot.at) || zone.safe(spot.at)) continue; // rather close by
            EntityType<? extends Mob> type = zone.kind(spot);
            if (!level.noCollision(new AABB(at, at).inflate(type.getWidth() / 2, 0, type.getWidth() / 2).expandTowards(0, type.getHeight(), 0).move(0, 0.05, 0))) continue;
            Mob mob = type.create(level);
            if (mob == null) return null;
            mob.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot.at), MobSpawnType.SPAWNER, null);
            if (zone instanceof Site) Ruin.toughen(zone, mob); // for those below see Meltdown.onJoin
            level.addFreshEntityWithPassengers(mob);
            if (Halcyon.CHECKING) Halcyon.LOGGER.info("{} comes to {} at {}, {} blocks away", EntityType.getKey(type), zone.key(), spot.at, Math.round(near));
            return mob;
        }
        return null;
    }

    private Residents() {}
}
