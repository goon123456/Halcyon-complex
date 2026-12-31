package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.alive.Flesh;
import com.halcyon.alive.Living;
import com.halcyon.alive.Scar;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Meltdown;
import com.halcyon.network.FleshPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The building is alive, the more so the deeper one goes. This is the part that knows the floors: which rooms it leaves alone, and where a hallway
 * heals shut behind somebody. What the skin looks like is alive/Flesh.java and client/FleshRenderer.java, and what closes a hallway is alive/Scar.java,
 * which always opens again.
 */
public final class Alive {
    /** The rooms that stay as they were built, so that there is somewhere to breathe. */
    public static final Set<String> SPARED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static { SPARED.addAll(List.of("safe_room", "shelter", "arrival", "elevator")); }
    /** From how much flesh on the hallways of a floor heal. */
    private static final float HEALS = 0.3f;
    private static final int EVERY = 10, TRAIL = 14, MOST = 3;

    private static final Map<Annex.Place, Integer> WAIT = new HashMap<>();
    private static final Map<UUID, Deque<BlockPos>> TRAILS = new HashMap<>();

    private Alive() {}

    static void forget() {
        WAIT.clear();
        TRAILS.clear();
        Living.forget();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 3) return;
        Map<Annex.Place, List<ServerPlayer>> floors = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Annex.Place place = Living.on() && Lift.below(player.level()) ? Annex.place(player.level(), player.blockPosition()) : null;
            Living.tell(player, place == null ? new FleshPayload(-1, List.of()) : new FleshPayload(place.floor(), calm(place)));
            if (place == null || player.isSpectator() || !player.isAlive()) {
                TRAILS.remove(player.getUUID());
                continue;
            }
            Deque<BlockPos> trail = TRAILS.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
            if (!trail.isEmpty() && !trail.getLast().closerThan(player.blockPosition(), 16)) trail.clear(); // they did not walk here
            trail.add(player.blockPosition());
            if (trail.size() > TRAIL) trail.removeFirst();
            floors.computeIfAbsent(place, k -> new ArrayList<>()).add(player);
        }
        double minutes = Config.HEAL_MINUTES.get();
        if (minutes <= 0) return;
        WAIT.keySet().removeIf(place -> server.getLevel(place.level().dimension()) != place.level());
        floors.forEach((place, players) -> {
            float amount = Flesh.kind(place.floor()).amount();
            if (amount < HEALS || Theme.of(place.floor()).maze() || Theme.of(place.floor()).trials()) return; // it is hard enough to get about there
            Meltdown melt = Ruin.melt(place);
            com.halcyon.lift.Purge purge = com.halcyon.lift.Lifts.get(server).purge(place.id());
            if (melt != null && melt.running() || purge != null && purge.running()) { // it has other things to die of, and nobody is to be kept from the lift
                scars(place).forEach(Scar::open);
                return;
            }
            RandomSource random = place.level().random;
            int wait = WAIT.computeIfAbsent(place, k -> pause(minutes, amount, random)) - EVERY;
            if (wait <= 0) wait = close(place, players, random) ? pause(minutes, amount, random) : 60;
            WAIT.put(place, wait);
        });
    }

    private static int pause(double minutes, float amount, RandomSource random) {
        return (int) (minutes * 1200 * (1.35f - 0.7f * amount) * (0.5f + random.nextFloat()));
    }

    /** Where it was shot, it wants to close the sooner. */
    public static void anger(ServerLevel level, BlockPos at) {
        Annex.Place place = Annex.place(level, at);
        if (place != null) WAIT.computeIfPresent(place, (k, wait) -> Math.max(20, wait - 60));
    }

    private static List<BoundingBox> calm(Annex.Place place) {
        List<BoundingBox> all = new ArrayList<>();
        for (Floor.Piece p : place.plan().floors.get(place.floor()).pieces()) {
            if (!SPARED.contains(p.name())) continue;
            BlockPos a = place.real(p.at(BlockPos.ZERO)), b = place.real(p.at(new BlockPos(p.canvas().w - 1, 0, p.canvas().d - 1)));
            all.add(new BoundingBox(Math.min(a.getX(), b.getX()), 0, Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), 0, Math.max(a.getZ(), b.getZ())));
        }
        return all;
    }

    private static List<? extends Scar> scars(Annex.Place place) {
        return place.level().getEntities(com.halcyon.registry.ModEntities.SCAR.get(), s -> place.equals(Annex.place(place.level(), s.blockPosition())));
    }

    // ---- healing
    /** Somewhere that somebody has just come through, and has left behind. */
    private static boolean close(Annex.Place place, List<ServerPlayer> players, RandomSource random) {
        if (Lockdown.dark(place) || scars(place).size() >= MOST) return false;
        ServerPlayer player = players.get(random.nextInt(players.size()));
        Deque<BlockPos> trail = TRAILS.get(player.getUUID());
        if (trail == null) return false;
        Floor floor = place.plan().floors.get(place.floor());
        for (Floor.Stretch s : floor.stretches()) {
            BlockPos at = place.real(s.middle());
            double away = Math.sqrt(player.blockPosition().distSqr(at));
            if (away < 6 || away > 18 || Math.abs(player.getY() - at.getY()) > 3 || trail.stream().noneMatch(t -> t.closerThan(at, 2.6))) continue;
            if (heal(place, floor, s, players, 1000 + random.nextInt(1200))) return true;
        }
        return false;
    }

    private static boolean heal(Annex.Place place, Floor floor, Floor.Stretch s, List<ServerPlayer> players, int lasts) {
        ServerLevel level = place.level();
        BlockPos at = place.real(s.middle());
        Vec3 middle = Vec3.atBottomCenterOf(at);
        if (!level.isPositionEntityTicking(at) || place.safe(at) || floor.buried(s.middle()) || Scar.near(level, middle, 20)) return false;
        for (ServerPlayer p : players) if (p.position().distanceTo(middle) < 4) return false;
        Direction across = s.alongX() ? Direction.SOUTH : Direction.EAST;
        int free = 0;
        for (int i = -2; i <= 2; i++) for (int y = 0; y < Halls.HIGH; y++) {
            BlockPos p = at.relative(across, i).above(y);
            if (!level.getFluidState(p).isEmpty()) return false; // not under water
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()) free++;
        }
        if (free < 12 || !level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle.add(0, 2, 0), 6, 4, 6), LivingEntity::isAlive).isEmpty()) return false;
        Scar.grow(level, middle, s.alongX(), lasts);
        return true;
    }

    /** For commands: the hallway nearest to someone closes, some way ahead of them, and stays so for so many seconds. */
    public static int force(ServerPlayer player, int seconds) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        if (place == null) { // anywhere else, five blocks ahead
            Direction d = player.getDirection();
            Scar.grow(player.serverLevel(), Vec3.atBottomCenterOf(player.blockPosition().relative(d, 5)), d.getAxis() == Direction.Axis.X, seconds * 20);
            return 1;
        }
        Floor floor = place.plan().floors.get(place.floor());
        Vec3 look = player.getLookAngle();
        return floor.stretches().stream().filter(s -> {
            Vec3 to = Vec3.atBottomCenterOf(place.real(s.middle())).subtract(player.position());
            return to.length() < 24 && to.length() > 4 && to.normalize().dot(look) > 0.9;
        }).sorted(java.util.Comparator.comparingDouble(s -> place.real(s.middle()).distSqr(player.blockPosition()))).anyMatch(s -> heal(place, floor, s, List.of(player), seconds * 20)) ? 1 : 0;
    }
}
