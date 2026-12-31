package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.entity.Inkhound;
import com.halcyon.facility.Ruin;
import com.halcyon.hunt.Down;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.RushPayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The last few metres before the reactor goes, seen from beside the doors: whoever has made it to the room of the lift runs into the car together
 * with those who are with them. The clock stands still meanwhile, and nothing can touch them. If they are the last, the hallway comes down behind them and
 * something is after them. The way is worked out here, the same on the server and in their games; client/RushView.java has the picture.
 * Places are those of {@link Parting}.
 */
public final class Rush {
    /** Blocks a tick, and how far one is behind the other. */
    private static final double PACE = 0.27, GAP = 1.5;
    /** Where in front of the doors they are seen, how near they have to be to each other, and how much time has to be left. */
    private static final double SEEN = 10.2, WITH = 14;
    private static final int LEAST = 60;
    private static final double[][] SPOTS = {{0, 0.3}, {0.95, -0.2}, {-0.95, -0.2}, {0, -0.95}, {0.95, -1.1}, {-0.95, -1.1}};
    /** From inside, facing the doors, before they can move again. */
    private static final int INSIDE = 22;
    private static final Set<UUID> BUSY = new HashSet<>();

    private final Lift car;
    private final List<UUID> who = new ArrayList<>();
    private final List<Vec3> from = new ArrayList<>();
    private final int cut;
    private final double open;
    private final boolean last;
    @Nullable private Inkhound after;
    /** So that they can be seen at all: the light of the car, further than it really reaches. */
    private final List<BlockPos> lit = new ArrayList<>();
    private int time;

    private Rush(Lift car, List<ServerPlayer> runners, double open, boolean last) {
        this.car = car; this.open = open; this.last = last;
        double gap = Math.min(GAP, (open - 6) / runners.size()), first = Math.min(12.5, Math.max(5.5, open - 4.6 - gap * (runners.size() - 1))); // with room for what is after them
        for (int i = 0; i < runners.size(); i++) {
            who.add(runners.get(i).getUUID());
            from.add(new Vec3(runners.size() == 1 ? 0.1 : i % 2 == 0 ? 0.5 : -0.45, 0, first + gap * i));
        }
        cut = cut(from);
    }

    // ---- the same in their games
    private static Vec3 door(Vec3 from) { return new Vec3(from.x * 0.8, 0, 3.1); }

    /** Where the feet of the i-th of them are. */
    public static Vec3 feet(float t, Vec3 from, int i) {
        double[] s = SPOTS[i % SPOTS.length];
        Vec3 door = door(from), spot = new Vec3(s[0], 0, s[1]);
        double far = PACE * Math.max(0, t), a = from.distanceTo(door), b = door.distanceTo(spot);
        return far < a ? from.lerp(door, far / a) : door.lerp(spot, Math.min(1, (far - a) / b));
    }

    /** When the last of them is through the doors. */
    public static int cut(List<Vec3> from) {
        return from.stream().mapToInt(f -> (int) Math.ceil(f.distanceTo(door(f)) / PACE)).max().orElse(0) + 3;
    }

    public static int ends(List<Vec3> from) { return cut(from) + INSIDE; }

    // ---- who, and when
    static boolean has(ServerPlayer p) { return BUSY.contains(p.getUUID()); }

    private static boolean free(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !Down.is(p) && !Parting.has(p) && !p.isSleeping();
    }

    /** @param ran those who have done it already */
    @Nullable
    static Rush begin(Lift car, List<ServerPlayer> below, Set<UUID> ran, int left) {
        if (left < LEAST || !car.loaded() || car.door() == null || !car.door().opening() || car.door().moving()) return null;
        List<ServerPlayer> out = below.stream().filter(p -> p.level() == car.level() && free(p) && !ran.contains(p.getUUID()) && !car.inside().intersects(p.getBoundingBox())).toList();
        ServerPlayer first = null;
        for (ServerPlayer p : out) {
            Vec3 at = Parting.local(car.middle(), car.facing(), p.position());
            if (at.z > 3.4 && at.z < SEEN && Math.abs(at.x) < 9 && Math.abs(at.y) < 1.2 && sees(car, p, Parting.world(car.middle(), car.facing(), new Vec3(0, 1.5, 5)))) first = p;
        }
        if (first == null) return null;
        double open = open(car);
        if (open < 7) return null;
        ServerPlayer one = first;
        Vec3 door = Parting.world(car.middle(), car.facing(), new Vec3(0, 0, 3)), room = Parting.world(car.middle(), car.facing(), new Vec3(0, 1.5, 8));
        List<ServerPlayer> all = out.stream().filter(p -> p == one || p.position().closerThan(one.position(), WITH) && Math.abs(p.getY() - one.getY()) < 2 && (sees(car, p, one.getEyePosition()) || sees(car, p, room)))
                .sorted(Comparator.comparingDouble(p -> p.distanceToSqr(door))).toList();
        boolean last = below.stream().allMatch(p -> all.contains(p) || p.level() == car.level() && (car.inside().intersects(p.getBoundingBox()) || Down.is(p) && p.isPassenger() && all.stream().anyMatch(o -> Down.held(o) != null)));
        Rush made = new Rush(car, all, open, last);
        made.start(all);
        all.forEach(p -> ran.add(p.getUUID()));
        return made;
    }

    private static boolean sees(Lift car, ServerPlayer p, Vec3 to) {
        return car.level().clip(new ClipContext(p.getEyePosition(), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** How far straight out of the doors somebody can run in. */
    private static double open(Lift car) {
        int z = 4;
        for (; z < 26; z++) {
            BlockPos at = car.at(0, 0, z);
            if (!clear(car, at) || !clear(car, at.above()) || clear(car, at.below())) break;
        }
        return z - 0.5;
    }

    private static boolean clear(Lift car, BlockPos at) {
        return car.level().getBlockState(at).getCollisionShape(car.level(), at).isEmpty();
    }

    // ---- how it goes
    private void start(List<ServerPlayer> all) {
        List<Integer> ids = new ArrayList<>();
        for (ServerPlayer p : all) {
            ids.add(p.getId());
            BUSY.add(p.getUUID());
            p.stopUsingItem();
            p.closeContainer();
        }
        light();
        RushPayload payload = new RushPayload(car.middle(), car.facing(), ids, from);
        for (ServerPlayer p : car.level().players()) if (p.blockPosition().closerThan(car.middle(), 64)) {
            PacketDistributor.sendToPlayer(p, payload);
            PacketDistributor.sendToPlayer(p, new AnnexEndPayload(AnnexEndPayload.Step.QUAKE, 80));
            p.playNotifySound(ModSounds.ANNEX_QUAKE.get(), SoundSource.AMBIENT, 1.1f, 0.9f);
        }
        if (last && open - from.getLast().z > 3.5 && car.level().getDifficulty() != Difficulty.PEACEFUL) {
            after = ModEntities.INKHOUND.get().create(car.level());
            if (after != null) {
                after.setNoAi(true);
                chase(0);
                car.level().addFreshEntity(after);
            }
        }
        Halcyon.LOGGER.info("RUSH {} at {}, open {}, last {}, hound {}, cut {}", all.stream().map(ServerPlayer::getScoreboardName).toList(), car.middle().toShortString(), open, last, after != null, cut);
    }

    private void light() {
        for (int z : new int[] {6, 10, 14}) {
            BlockPos at = car.at(0, 2, z);
            if (z > open || !car.level().getBlockState(at).isAir()) continue;
            car.level().setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), Block.UPDATE_CLIENTS);
            lit.add(at);
        }
    }

    private void dark() {
        for (BlockPos at : lit) if (car.level().getBlockState(at).is(Blocks.LIGHT)) car.level().setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        lit.clear();
    }

    /** It gains on them, but not enough. */
    private void chase(int t) {
        double z = Math.max(5.4, Math.min(open - 0.7, from.getLast().z + 5.2) - (PACE + 0.03) * t);
        Vec3 at = Parting.world(car.middle(), car.facing(), new Vec3(0.1, 0, z));
        float yaw = car.facing().getOpposite().toYRot();
        after.moveTo(at.x, at.y, at.z, yaw, 0);
        after.setYBodyRot(yaw);
        after.setYHeadRot(yaw);
    }

    @Nullable
    private ServerPlayer player(int i) {
        ServerPlayer p = car.level().getServer().getPlayerList().getPlayer(who.get(i));
        return p != null && p.isAlive() && p.level() == car.level() ? p : null;
    }

    /** @return false once they are all in there */
    boolean tick() {
        int t = ++time;
        float yaw = (t < cut ? car.facing().getOpposite() : car.facing()).toYRot();
        for (int i = 0; i < who.size(); i++) {
            ServerPlayer p = player(i);
            if (p == null || p.isPassenger()) continue;
            Vec3 at = Parting.world(car.middle(), car.facing(), feet(t, from.get(i), i));
            p.setPos(at.x, at.y, at.z);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            p.setYRot(yaw);
            p.setYHeadRot(yaw);
            p.setYBodyRot(yaw);
            p.setSprinting(t < cut && Down.held(p) == null);
        }
        if (after != null && after.isAlive()) {
            chase(t);
            if (t == 6) car.level().playSound(null, after.blockPosition(), ModSounds.SCREAM.get(), SoundSource.HOSTILE, 2, 1);
        }
        if (t == cut) dark();
        double end = from.getLast().z;
        if (last) { // right behind them, and further back all of it
            for (int i = 0; i < 2; i++) Ruin.fall(car.level(), car.at(car.level().random.nextInt(5) - 2, 1, (int) (Math.max(7, end + 3 - PACE * t) + car.level().random.nextInt(7))));
        }
        if (t < cut + INSIDE) return true;
        who.forEach(BUSY::remove);
        if (after != null && after.isAlive()) {
            after.setNoAi(false);
            for (int i = who.size() - 1; i >= 0; i--) if (player(i) != null) {
                after.setTarget(player(i));
                break;
            }
        }
        return false;
    }

    static void forget() { BUSY.clear(); }
}
