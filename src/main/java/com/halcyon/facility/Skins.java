package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.entity.Hollow;
import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Where a Hollow lies: on the third floor down and below that, out of sight, where people will walk. */
public final class Skins {
    private static final int FIRST = 2;
    /** When the next one may come, for each floor that somebody is on. */
    private static final Map<String, Long> NEXT = new HashMap<>();

    private Skins() {}

    public static void onStop(ServerStoppedEvent event) {
        NEXT.clear();
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 100 != 30 || !Config.HOLLOWS.get() || !event.getServer().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        Map<Annex.Place, List<ServerPlayer>> all = new HashMap<>();
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            if (!p.isAlive() || p.isSpectator() || p.level().getDifficulty() == Difficulty.PEACEFUL) continue;
            if (Annex.zone(p.level(), p.blockPosition()) instanceof Annex.Place place && place.floor() >= FIRST && !Residents.alone(place) && !Theme.of(place.floor()).name.equals("Waterworks")) all.computeIfAbsent(place, k -> new ArrayList<>()).add(p);
        }
        all.forEach(Skins::settle);
    }

    private static void settle(Annex.Place place, List<ServerPlayer> players) {
        ServerLevel level = place.level();
        long now = level.getGameTime();
        String key = place.key() + "/" + place.floor();
        Long next = NEXT.putIfAbsent(key, now + 900 + level.random.nextInt(1200));
        if (next == null || now < next) return;
        List<? extends Hollow> here = level.getEntities(EntityTypeTest.forClass(Hollow.class), h -> h.isAlive() && place.equals(Annex.zone(level, h.blockPosition())));
        for (Hollow h : here) if (h.idle() && players.stream().allMatch(p -> p.distanceToSqr(h) > 80 * 80)) h.discard(); // nobody goes there any more
        if (here.stream().filter(h -> !h.isRemoved()).count() >= 1 + players.size() / 3) return;
        BlockPos at = lay(place, players);
        if (at == null) return;
        NEXT.put(key, now + 3600 + level.random.nextInt(3600));
        Halcyon.LOGGER.info("A Hollow lies at {} on floor {}, one of {}", at, place.floor(), here.size() + 1);
    }

    private static BlockPos lay(Annex.Place place, List<ServerPlayer> players) {
        ServerLevel level = place.level();
        List<Residents.Spot> spots = place.spots();
        for (int i = 0; i < 40 && !spots.isEmpty(); i++) {
            BlockPos at = spots.get(level.random.nextInt(spots.size())).at();
            Vec3 middle = Vec3.atBottomCenterOf(at);
            double near = Double.MAX_VALUE;
            boolean seen = false;
            for (ServerPlayer p : players) {
                near = Math.min(near, p.position().distanceTo(middle));
                seen |= level.clip(new ClipContext(p.getEyePosition(), middle.add(0, 0.3, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
            }
            if (seen || near < 14 || near > 64 || !level.isPositionEntityTicking(at) || place.safe(at)) continue;
            float yaw = 90 * level.random.nextInt(4);
            for (int turn = 0; turn < 4; turn++, yaw += 90) if (flat(level, middle, yaw)) {
                Hollow h = ModEntities.HOLLOW.get().create(level);
                if (h == null) return null;
                h.moveTo(middle.x, middle.y, middle.z, yaw + level.random.nextFloat() * 16 - 8, 0);
                level.addFreshEntity(h);
                return at;
            }
        }
        return null;
    }

    /** Whether there is floor under all of it, and nothing on that. */
    private static boolean flat(ServerLevel level, Vec3 at, float yaw) {
        Vec3 along = Vec3.directionFromRotation(0, yaw);
        for (int i = -1; i <= 1; i++) {
            Vec3 p = at.add(along.scale(i * 0.9));
            if (!level.noCollision(new AABB(p, p).inflate(0.35, 0, 0.35).expandTowards(0, 1.8, 0).move(0, 0.05, 0))) return false;
            BlockPos under = BlockPos.containing(p.x, p.y - 0.1, p.z);
            if (!level.getBlockState(under).isFaceSturdy(level, under, net.minecraft.core.Direction.UP) || !level.getFluidState(BlockPos.containing(p)).isEmpty()) return false;
        }
        return true;
    }
}
