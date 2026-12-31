package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.deco.Crawl;
import com.halcyon.deco.Duct;
import com.halcyon.deco.Storage;
import com.halcyon.deco.VentCover;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Viper;
import com.halcyon.hunt.Noise;
import com.halcyon.infection.Infection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Two minds over the creatures of a place. The first knows where everybody is at every moment, how loud they have been,
 * who is bleeding, who walks alone, and where they like to be. The second is all that the creatures get of it: now and
 * then a wide area to go and look in, never the spot. Finding somebody in there is still up to their own eyes and ears.
 */
public final class Director {
    /** How long after a hunt nothing is passed on, and after how long without one it is passed on more often. */
    private static final int REST = 1200, DULL = 3600;
    /** A cell of what it remembers is this many blocks wide, and has to be this well worn to count. */
    private static final int CELL = 8, WORN = 45;

    private static final Map<UUID, Float> LOUD = new HashMap<>();
    private static final Map<String, Mind> MINDS = new HashMap<>();

    /** What it keeps about one floor or site. */
    private static final class Mind {
        long next, hunted;
        boolean rests;
        Mind(long now) { next = now + 400; hunted = now; }
    }

    private Director() {}

    // ------------------------------------------------------------------ the first: what it knows

    /** Somebody made a sound that could be heard that far. */
    public static void noise(@Nullable Entity source, double radius) {
        if (!(source instanceof ServerPlayer player) || Infection.immune(player)) return;
        float more = (float) (radius * radius / (64 * 64) * 0.25);
        LOUD.merge(player.getUUID(), more, (a, b) -> Math.min(1, a + b));
    }

    /** How loud they have been lately, 0 to 1. Running for a while or a few shots fill it; a silenced shot hardly shows. */
    public static float loud(Player player) {
        return LOUD.getOrDefault(player.getUUID(), 0f);
    }

    /** Blood and the sickness carry. Somebody badly hurt or far gone is as easy to find as somebody loud. */
    public static float scent(Player player) {
        float hurt = Mth.clamp((0.6f - player.getHealth() / player.getMaxHealth()) / 0.6f, 0, 1);
        float sick = Mth.clamp((Infection.get(player) - 0.5f) / 0.5f, 0, 1);
        return Math.min(1, hurt * 0.7f + sick * 0.7f + (com.halcyon.donor.Donations.drips(player) ? 0.4f : 0));
    }

    /** Both together: how much of a trail they leave. */
    public static float trail(Player player) {
        return Math.min(1, loud(player) + scent(player));
    }

    static void fade() {
        LOUD.replaceAll((id, loud) -> loud - 0.03f);
        LOUD.values().removeIf(loud -> loud <= 0);
    }

    static void forget() {
        LOUD.clear();
        MINDS.clear();
    }

    // ------------------------------------------------------------------ the second: what it lets on

    /** Called every two seconds for each place with people in it. */
    static void tick(Annex.Zone zone, List<ServerPlayer> players, List<Mob> here) {
        ServerLevel level = zone.level();
        long now = level.getGameTime();
        String key = zone.key() + "/" + zone.slot();
        Mind mind = MINDS.get(key);
        if (mind == null) {
            MINDS.put(key, mind = new Mind(now));
            Habits.get(level.getServer()).fresh(zone); // somebody is here for the first time since it started: what belongs to an older layout goes
        }
        List<ServerPlayer> open = new ArrayList<>();
        for (ServerPlayer p : players) if (!Infection.immune(p) && !Indoors.out(p) && (!p.isPassenger() || com.halcyon.entity.Hideout.hides(p)) && !zone.safe(p.blockPosition())) open.add(p);
        Habits habits = Habits.get(level.getServer());
        for (ServerPlayer p : open) habits.tread(zone, key, p);
        double pressure = Config.HUNT_PRESSURE.get();
        if (here.stream().anyMatch(m -> m.getTarget() instanceof ServerPlayer)) { // they have found somebody by themselves
            mind.hunted = now;
            mind.rests = true;
            return;
        }
        if (pressure <= 0 || open.isEmpty() || now < mind.next || mind.rests && now - mind.hunted < REST) return;
        mind.rests = false;
        ServerPlayer who = pick(open, level.random);
        float trail = trail(who);
        double every = 600 * Mth.lerp(trail, 1.4, 0.4) * (now - mind.hunted > DULL ? 0.6 : 1) / pressure;
        mind.next = now + Math.max(160, (long) every);
        hint(zone, key, who, here, trail, now - mind.hunted > DULL && level.random.nextInt(4) == 0);
    }

    /** The lights went out, or the like: an area is passed on at once, whatever else is going on. */
    static void push(Annex.Zone zone, List<ServerPlayer> players, List<Mob> here) {
        List<ServerPlayer> open = players.stream().filter(p -> (!Infection.spared(p) || com.halcyon.entity.Hideout.hides(p)) && !Indoors.out(p) && !zone.safe(p.blockPosition())).toList();
        if (!open.isEmpty()) hint(zone, zone.key() + "/" + zone.slot(), pick(open, zone.level().random), here, 1, false);
    }

    /** Whoever leaves the most of a trail, and whoever has strayed from the rest, is the likelier one. */
    private static ServerPlayer pick(List<ServerPlayer> open, RandomSource random) {
        double[] weight = new double[open.size()];
        double all = 0;
        for (int i = 0; i < weight.length; i++) {
            ServerPlayer p = open.get(i);
            boolean alone = open.size() > 1 && open.stream().noneMatch(o -> o != p && o.distanceToSqr(p) < 16 * 16);
            all += weight[i] = 1 + 2 * trail(p) + (alone ? 1.5 : 0);
        }
        double at = random.nextDouble() * all;
        for (int i = 0; i < weight.length; i++) if ((at -= weight[i]) <= 0) return open.get(i);
        return open.getLast();
    }

    private static void hint(Annex.Zone zone, String key, ServerPlayer who, List<Mob> here, float trail, boolean pass) {
        ServerLevel level = zone.level();
        RandomSource random = level.random;
        List<Mob> idle = new ArrayList<>();
        for (Mob mob : here) if (mob.getTarget() == null && !mob.isVehicle() && !mob.isNoAi()) idle.add(mob);
        if (idle.isEmpty()) return;
        if (pass) { // one of them is walked past, close by and out of sight, and told nothing more
            Mob mob = idle.stream().filter(m -> m.distanceToSqr(who) > 18 * 18).min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(who))).orElse(null);
            Vec3 by = mob == null ? null : unseen(zone, who, random);
            if (by != null) {
                tell(mob, by);
                if (Halcyon.CHECKING) Halcyon.LOGGER.info("DIRECTOR {} walks a {} past, {} blocks from them", key, mob.getType().toShortString(), Math.round(by.distanceTo(who.position())));
                return;
            }
        }
        double radius = Mth.lerp(trail, 14, 7), off = random.nextDouble() * radius * 0.8, turn = random.nextDouble() * Mth.TWO_PI;
        Vec3 middle = who.position().add(Math.cos(turn) * off, 0, Math.sin(turn) * off);
        Vec3 worn = Habits.get(level.getServer()).worn(zone, key, who);
        int told = 0, i = 0;
        double first = random.nextDouble() * Mth.TWO_PI;
        for (Mob mob : idle) {
            if (random.nextInt(3) == 0) continue;
            Vec3 to = null;
            if (worn != null && (told == 1 || idle.size() == 1 && random.nextInt(3) == 0)) { // one goes where they always are
                to = worn;
                worn = null;
            }
            for (int tries = 0; to == null && tries < 8; tries++) { // each from another side of it
                double angle = first + Mth.TWO_PI * i / idle.size() + (random.nextDouble() - 0.5), far = radius * Math.sqrt(0.25 + 0.75 * random.nextDouble());
                to = stand(zone, level, middle.add(Math.cos(angle) * far, 0, Math.sin(angle) * far));
            }
            i++;
            if (to == null) continue;
            tell(mob, to);
            told++;
        }
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("DIRECTOR {} area {} wide, its middle {} from them, told {} of {}, trail {}", key, Math.round(radius * 2), String.format("%.1f", off), told, idle.size(), String.format("%.2f", trail));
    }

    /** Lets one of them know of a place to look, and of nobody. */
    public static void tell(Mob mob, Vec3 to) {
        switch (mob) {
            case Viper viper -> viper.drift(to);
            case Swallower swallower -> swallower.drift(to);
            default -> Noise.tell(mob, to, 0.4f, null);
        }
    }

    /** It has had enough of that place, and goes to look somewhere else. */
    public static void away(Mob mob, Vec3 from) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        Annex.Zone zone = Annex.zone(level, mob.blockPosition());
        for (int tries = 0; tries < 16; tries++) {
            double angle = mob.getRandom().nextDouble() * Mth.TWO_PI, far = 10 + mob.getRandom().nextDouble() * 6;
            Vec3 to = stand(zone, level, from.add(Math.cos(angle) * far, 0, Math.sin(angle) * far));
            if (to == null) continue;
            tell(mob, to);
            return;
        }
    }

    // ------------------------------------------------------------------ places

    /** Somewhere to stand at or near that point, in the same place and not where it is safe. */
    @Nullable
    private static Vec3 stand(@Nullable Annex.Zone zone, ServerLevel level, Vec3 near) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            at.set(Mth.floor(near.x), Mth.floor(near.y) + dy, Mth.floor(near.z));
            if (!level.isLoaded(at) || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            Vec3 feet = Vec3.atBottomCenterOf(at);
            if (!level.noCollision(new AABB(feet.x - 0.3, feet.y + 0.05, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3))) continue;
            if (zone instanceof Site && Indoors.walls(level, feet) == null) continue;
            if (zone != null && (zone.safe(at) || !zone.equals(Annex.zone(level, at)))) continue;
            return feet;
        }
        return null;
    }

    /** Somewhere 8 to 12 blocks from them that they cannot see. */
    @Nullable
    private static Vec3 unseen(Annex.Zone zone, ServerPlayer who, RandomSource random) {
        ServerLevel level = zone.level();
        for (int tries = 0; tries < 16; tries++) {
            double angle = random.nextDouble() * Mth.TWO_PI, far = 8 + random.nextDouble() * 4;
            Vec3 to = stand(zone, level, who.position().add(Math.cos(angle) * far, 0, Math.sin(angle) * far));
            if (to != null && level.clip(new ClipContext(who.getEyePosition(), to.add(0, 1.4, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who)).getType() != HitResult.Type.MISS) return to;
        }
        return null;
    }

    /**
     * Where one that has lost somebody looks next: the first time where it last saw them, then further out each time,
     * and as often as not at a locker or the mouth of a duct, since that is where people go.
     */
    @Nullable
    public static Vec3 search(Mob mob, Vec3 seen, int round) {
        if (!(mob.level() instanceof ServerLevel level)) return null;
        Annex.Zone zone = Annex.zone(level, mob.blockPosition());
        if (round == 0) return seen;
        RandomSource random = mob.getRandom();
        if (random.nextBoolean()) {
            Vec3 hide = hide(level, seen, 4 + 4 * round, random);
            if (hide != null) return hide;
        }
        for (int tries = 0; tries < 10; tries++) {
            double angle = random.nextDouble() * Mth.TWO_PI, far = 5 * round + random.nextDouble() * 4;
            Vec3 to = stand(zone, level, seen.add(Math.cos(angle) * far, 0, Math.sin(angle) * far));
            if (to != null) return to;
        }
        return null;
    }

    /** Whether people hide in or behind that. */
    public static boolean hides(BlockState state) {
        return state.getBlock() instanceof Storage.Locker || state.getBlock() instanceof VentCover || state.getBlock() instanceof Duct;
    }

    /** A place to stand in front of a locker, a vent cover or an open duct near there. */
    @Nullable
    private static Vec3 hide(ServerLevel level, Vec3 round, int reach, RandomSource random) {
        BlockPos middle = BlockPos.containing(round);
        List<Vec3> found = new ArrayList<>();
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-reach, -1, -reach), middle.offset(reach, 2, reach))) {
            if (!level.isLoaded(at) || !hides(level.getBlockState(at))) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos front = at.relative(side);
                if (hides(level.getBlockState(front))) continue;
                Vec3 to = stand(null, level, Vec3.atBottomCenterOf(front));
                if (to != null && Math.abs(to.y - at.getY()) < 2.5) found.add(to);
            }
        }
        return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
    }

    /** Whether there is somewhere to hide within arm's reach of that. */
    public static boolean byHide(ServerLevel level, Vec3 at) {
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-2, -1, -2), middle.offset(2, 2, 2))) if (hides(level.getBlockState(p))) return true;
        return false;
    }

    /** Somebody in a duct who does not keep still is heard by whatever has stopped to listen. */
    @Nullable
    public static Player rustle(Mob mob) {
        for (Player p : mob.level().players())
            if (p.distanceToSqr(mob) < 7 * 7 && !Infection.spared(p) && p.isAlive() && Crawl.inside(p) && com.halcyon.hunt.Pulse.moving(p)) return p;
        return null;
    }

    // ------------------------------------------------------------------ for commands and checks

    /** A line in the log about what it makes of them. With "push", an area is passed on now; with "pass", one of them is walked past. */
    public static int report(ServerPlayer player, String what) {
        Annex.Zone zone = Annex.zone(player.level(), player.blockPosition());
        String key = zone == null ? "nowhere" : zone.key() + "/" + zone.slot();
        Mind mind = MINDS.get(key);
        long now = player.level().getGameTime();
        Vec3 worn = zone == null ? null : Habits.get(player.server).worn(zone, key, player);
        Halcyon.LOGGER.info("DIRECTOR report {} loud {} scent {} safe {} next in {} rests {} worn {} cells {}", key, String.format("%.3f", loud(player)), String.format("%.2f", scent(player)),
                zone != null && zone.safe(player.blockPosition()), mind == null ? "-" : mind.next - now, mind != null && mind.rests && now - mind.hunted < REST,
                worn == null ? "-" : BlockPos.containing(worn).toShortString(), Habits.get(player.server).cells(key));
        Habits habits = Habits.get(player.server);
        Habits again = Habits.load(habits.save(new CompoundTag(), player.registryAccess()), player.registryAccess());
        Halcyon.LOGGER.info("DIRECTOR remembers {} and, saved and read again, {}", new java.util.TreeMap<>(habits.sizes()), new java.util.TreeMap<>(again.sizes()));
        if (what.equals("push") && zone != null) push(zone, List.of(player), Residents.present(zone));
        if (what.equals("pass") && zone != null) hint(zone, key, player, Residents.present(zone), trail(player), true);
        return 1;
    }

    // ------------------------------------------------------------------ what it remembers

    /**
     * Where people have spent their time on each floor, in cells of eight blocks. It is kept with the world, so that a
     * week of habits is not lost with a restart, and thrown away with the layout it belongs to.
     */
    static final class Habits extends SavedData {
        private final Map<String, Map<Long, Integer>> floors = new HashMap<>();

        static Habits get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Habits::new, Habits::load), "halcyon_director");
        }

        private static long cell(BlockPos at) {
            return BlockPos.asLong(Math.floorDiv(at.getX(), CELL), Math.floorDiv(at.getY(), CELL), Math.floorDiv(at.getZ(), CELL));
        }

        /** What was learnt about the layout before this one is no use any more. */
        void fresh(Annex.Zone zone) {
            if (!(zone instanceof Annex.Place place)) return;
            String lift = place.id() + "/";
            if (floors.keySet().removeIf(k -> k.startsWith(lift) && !k.startsWith(place.key() + "/"))) setDirty();
        }

        /** They are there now. Hiding counts for more than passing through. */
        void tread(Annex.Zone zone, String key, ServerPlayer player) {
            Map<Long, Integer> cells = floors.get(key);
            if (cells == null) floors.put(key, cells = new HashMap<>());
            boolean hid = Crawl.inside(player) || com.halcyon.entity.Hideout.hides(player) || player.isCrouching() && tucked(player);
            cells.merge(cell(player.blockPosition()), hid ? 3 : 1, (a, b) -> Math.min(1_000_000, a + b));
            setDirty();
        }

        private static boolean tucked(ServerPlayer player) {
            return !com.halcyon.hunt.Pulse.moving(player) && byHide(player.serverLevel(), player.position());
        }

        /** The most worn place within reach of them, if any is worn enough to be a habit. */
        @Nullable
        Vec3 worn(Annex.Zone zone, String key, ServerPlayer near) {
            Map<Long, Integer> cells = floors.get(key);
            if (cells == null) return null;
            long best = 0, all = 0;
            int most = 0;
            for (Map.Entry<Long, Integer> e : cells.entrySet()) {
                all += e.getValue();
                BlockPos at = BlockPos.of(e.getKey());
                Vec3 middle = new Vec3(at.getX() * CELL + CELL / 2.0, near.getY(), at.getZ() * CELL + CELL / 2.0);
                if (e.getValue() > most && Math.floorDiv(near.getBlockY(), CELL) == at.getY() && middle.distanceToSqr(near.position()) < 48 * 48) {
                    most = e.getValue();
                    best = e.getKey();
                }
            }
            if (most < WORN || most * 12L < all) return null; // they are all over the place, which is no habit
            BlockPos at = BlockPos.of(best);
            RandomSource random = zone.level().random;
            for (int tries = 0; tries < 8; tries++) {
                Vec3 to = stand(zone, zone.level(), new Vec3(at.getX() * CELL + random.nextInt(CELL) + 0.5, at.getY() * CELL + CELL / 2.0, at.getZ() * CELL + random.nextInt(CELL) + 0.5));
                if (to != null) return to;
            }
            return null;
        }

        /** How many cells it has for each floor. */
        Map<String, Integer> sizes() {
            Map<String, Integer> all = new HashMap<>();
            floors.forEach((key, cells) -> all.put(key, cells.size()));
            return all;
        }

        int cells(String key) {
            Map<Long, Integer> cells = floors.get(key);
            return cells == null ? 0 : cells.size();
        }

        /** Forgets everything about one lift's underground, or with null about all of them. */
        void clear(@Nullable String lift) {
            floors.keySet().removeIf(k -> lift == null || k.startsWith(lift + "/"));
            setDirty();
        }

        private static Habits load(CompoundTag tag, HolderLookup.Provider registries) {
            Habits habits = new Habits();
            CompoundTag all = tag.getCompound("Floors");
            for (String key : all.getAllKeys()) {
                long[] where = all.getCompound(key).getLongArray("Where");
                int[] much = all.getCompound(key).getIntArray("Much");
                Map<Long, Integer> cells = new HashMap<>();
                for (int i = 0; i < where.length && i < much.length; i++) cells.put(where[i], much[i]);
                habits.floors.put(key, cells);
            }
            return habits;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            CompoundTag all = new CompoundTag();
            floors.forEach((key, cells) -> {
                CompoundTag one = new CompoundTag();
                one.putLongArray("Where", cells.keySet().stream().mapToLong(Long::longValue).toArray());
                one.putIntArray("Much", cells.keySet().stream().mapToInt(cells::get).toArray());
                all.put(key, one);
            });
            tag.put("Floors", all);
            return tag;
        }
    }

    /** For whatever renews a layout: what was learnt about that lift's underground goes with it. */
    public static void renew(MinecraftServer server, int lift) {
        Habits.get(server).clear(String.valueOf(lift));
        MINDS.keySet().removeIf(k -> k.startsWith(lift + "/"));
    }
}
