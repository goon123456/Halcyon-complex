package crowd;

import com.halcyon.facility.Underground;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;

/** What needs Halcyon. A place is "one", all on floor 3, "floorN", or "allN", spread over the first N floors. */
class Below {
    static final Map<Integer, List<BlockPos>> SPOTS = new HashMap<>();
    static int floor(Crowd.Bot b) {
        if (b.place.startsWith("all")) return b.home % Integer.parseInt(b.place.substring(3));
        return Integer.parseInt(b.place.substring(5));
    }
    static int epoch(ServerPlayer p) { return Math.max(0, Lifts.get(p.server).epoch(0)); }
    static List<BlockPos> spots(ServerPlayer p, int floor) {
        return SPOTS.computeIfAbsent(floor + epoch(p) * 100, k -> { try {
            Underground u = Underground.of(p.server.getWorldData().worldGenOptions().seed(), 0, epoch(p));
            Field f = Underground.class.getDeclaredField("floors"); f.setAccessible(true);
            Object fl = ((List<?>) f.get(u)).get(floor);
            Method m = fl.getClass().getDeclaredMethod("crossings"); m.setAccessible(true);
            List<BlockPos> all = new ArrayList<>();
            for (Object o : (List<?>) m.invoke(fl)) { BlockPos at = (BlockPos) o; all.add(new BlockPos(at.getX() + Underground.middleX(0), Underground.realY(at.getY(), floor), at.getZ() + Underground.middleZ(epoch(p)))); }
            return all;
        } catch (Exception e) { throw new RuntimeException(e); } });
    }
    static void settle(Crowd.Bot b) {
        ServerPlayer p = b.p(); int f = floor(b); ServerLevel l = p.server.getLevel(Lift.floor(f));
        List<BlockPos> s = spots(p, f); Vec3 at = Vec3.atBottomCenterOf(s.get(Crowd.R.nextInt(s.size())));
        p.teleportTo(l, at.x, at.y, at.z, 0, 0);
    }
    static boolean home(Crowd.Bot b) { return Lift.index(b.p().level()) >= 0 && Underground.epoch(b.p().getZ()) == epoch(b.p()); }
    static Vec3 next(Crowd.Bot b) {
        ServerPlayer p = b.p(); List<BlockPos> s = new ArrayList<>(spots(p, Lift.index(p.level())));
        s.removeIf(a -> a.distSqr(p.blockPosition()) > 1600 || a.distSqr(p.blockPosition()) < 9);
        if (s.isEmpty()) { settle(b); return p.position(); }
        return Vec3.atBottomCenterOf(s.get(Crowd.R.nextInt(s.size())));
    }
    static void arrived(ServerPlayer p) { if (p.tickCount % 10 == 0) Lifts.arrived(p); }

    static Lift car(net.minecraft.server.MinecraftServer s) {
        var d = Lifts.get(s).arrival(s, 0, -1);
        return new Lift(s.overworld(), d.over().relative(d.facing(), -4).below(4), d.facing());
    }
    static void ride(net.minecraft.server.MinecraftServer s) {
        Lift c = car(s); int i = 0;
        for (Crowd.Bot b : Crowd.BOTS) { Vec3 at = Vec3.atBottomCenterOf(c.middle()).add((i % 3 - 1) * .9, 0, (i / 3 % 3 - 1) * .9); i++; b.p().teleportTo(s.overworld(), at.x, at.y, at.z, 0, 0); }
    }
    static void push(net.minecraft.server.MinecraftServer s) {
        try {
            Lift c = car(s); Method m = Lift.class.getDeclaredMethod("panel", boolean.class); m.setAccessible(true);
            BlockPos at = (BlockPos) m.invoke(c, true); ServerPlayer p = Crowd.BOTS.get(0).p();
            var r = s.overworld().getBlockState(at).useWithoutItem(s.overworld(), p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
            Crowd.LOG.info("CROWD pushed the button: {} {}", s.overworld().getBlockState(at), r);
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
}
