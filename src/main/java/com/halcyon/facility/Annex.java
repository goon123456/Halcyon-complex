package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.lift.Lift;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** What people have done to the undergrounds: which floors have power again, and how many fuses the others already got. */
public final class Annex extends SavedData {
    /** What a floor is called, or nothing if it is none. */
    public static String floorName(net.minecraft.world.level.Level level) {
        int floor = com.halcyon.lift.Lift.index(level);
        return floor < 0 || floor >= Underground.FLOORS ? "" : Theme.of(floor).name;
    }

    private static final TagKey<Block> PART = TagKey.create(Registries.BLOCK, Halcyon.id("annex_walls"));

    private final Map<String, int[]> fuses = new HashMap<>(); // by lift and layout, how many each floor has

    /** Drops what was kept about layouts that no lift leads to any more. */
    public static void prune(MinecraftServer server, java.util.function.IntUnaryOperator epochOf) {
        Annex annex = get(server);
        if (annex.fuses.keySet().removeIf(key -> {
            String[] parts = key.split("/");
            try {
                return parts.length == 2 && Integer.parseInt(parts[1]) < epochOf.applyAsInt(Integer.parseInt(parts[0]));
            } catch (NumberFormatException e) {
                return false;
            }
        })) annex.setDirty();
    }

    static Annex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Annex::new, Annex::load), "halcyon_annex");
    }

    /** Somewhere with its own power and its own creatures. */
    interface Zone {
        ServerLevel level();
        /** What it is kept under, and which of the numbers there is its own. */
        String key();
        int slot();
        int needed();
        /** The lamps that are dead until then, all or those of one chunk. */
        List<BlockPos> lamps();
        List<BlockPos> lamps(ChunkPos chunk);
        int atOnce();
        /** Where one of them may come from, nearer than the players can see. */
        List<Residents.Spot> spots();
        /** Where none may. */
        boolean safe(BlockPos at);
        net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> kind(Residents.Spot spot);

        default int have() {
            int[] all = get(level().getServer()).fuses.get(key());
            return all == null || all.length <= slot() ? 0 : all[slot()];
        }
        default void give(int many) {
            Annex annex = get(level().getServer());
            int[] all = annex.fuses.getOrDefault(key(), new int[0]);
            all = java.util.Arrays.copyOf(all, Math.max(all.length, slot() + 1));
            all[slot()] = many;
            annex.fuses.put(key(), all);
            annex.setDirty();
        }
        default boolean powered() { return have() >= needed(); }
    }

    /** One floor of one underground. */
    record Place(ServerLevel level, int id, int epoch, int floor) implements Zone {
        Underground plan() { return Underground.of(level.getSeed(), id, epoch); }
        @Override public String key() { return id + "/" + epoch; }
        @Override public int slot() { return floor; }
        @Override public int needed() { return Furnishing.FUSES[floor] + (Theme.of(floor).mode == Theme.Mode.POWER ? 1 : 0); } // the switch counts as one
        /** Which of this floor's tasks are done, one bit each. They are kept beside the fuses. */
        int done() {
            int[] all = get(level.getServer()).fuses.get("t" + key());
            return all == null || all.length <= floor ? 0 : all[floor];
        }
        void mark(int bits) {
            Annex annex = get(level.getServer());
            int[] all = java.util.Arrays.copyOf(annex.fuses.getOrDefault("t" + key(), new int[0]), Underground.HEIGHTS.length);
            all[floor] = bits;
            annex.fuses.put("t" + key(), all);
            annex.setDirty();
        }
        @Override public boolean powered() { return Zone.super.powered() && !Lockdown.dark(this) && !Ruin.dark(this); }
        boolean finished() { return Theme.of(floor).mode == Theme.Mode.NONE || done() == plan().things.goal(floor); }
        /** From the plan to the world, and back. A place in the plan may be on any floor, and is then in that floor's dimension. */
        BlockPos real(BlockPos at) { return at.offset(Underground.middleX(id), Underground.LEVEL - Underground.HEIGHTS[floor], Underground.middleZ(epoch)); }
        BlockPos plan(BlockPos real) { return real.offset(-Underground.middleX(id), Underground.HEIGHTS[floor] - Underground.LEVEL, -Underground.middleZ(epoch)); }
        /** 0 on the first floor, 1 on the lowest. */
        public float depth() { return floor / (float) (Underground.FLOORS - 1); }

        @Override public List<BlockPos> lamps() {
            List<BlockPos> all = new ArrayList<>();
            plan().things.lamps.get(floor).values().forEach(l -> l.forEach(at -> all.add(real(at))));
            return all;
        }
        @Override public List<BlockPos> lamps(ChunkPos chunk) {
            long key = Furnishing.chunk(chunk.getMiddleBlockPosition(0).offset(-Underground.middleX(id), 0, -Underground.middleZ(epoch)));
            return plan().things.lamps.get(floor).getOrDefault(key, List.of()).stream().map(this::real).toList();
        }

        /** Every lamp there is, or those of one chunk: also the ones that have a battery, and the alarms. */
        List<BlockPos> everyLamp(@Nullable ChunkPos chunk) {
            List<BlockPos> all = new ArrayList<>(chunk == null ? lamps() : lamps(chunk));
            all.addAll(these(plan().things.others.get(floor), chunk));
            return all;
        }

        /** The doors that slide, all or those of one chunk. The lift's are not among them. */
        List<BlockPos> doors(@Nullable ChunkPos chunk) {
            return these(plan().things.doors.get(floor), chunk);
        }

        private List<BlockPos> these(java.util.Map<Long, List<BlockPos>> all, @Nullable ChunkPos chunk) {
            if (chunk == null) return all.values().stream().flatMap(List::stream).map(this::real).toList();
            return all.getOrDefault(Furnishing.chunk(chunk.getMiddleBlockPosition(0).offset(-Underground.middleX(id), 0, -Underground.middleZ(epoch))), List.of()).stream().map(this::real).toList();
        }

        @Override public int atOnce() { return Theme.of(floor).atOnce; }
        @Override public List<Residents.Spot> spots() { return Residents.spots(this); }
        @Override public boolean safe(BlockPos at) { // round the lift, in the elevator down and in the safe rooms
            if (new BlockPos(Underground.middleX(id), at.getY(), Underground.middleZ(epoch)).closerThan(at, 26)) return true;
            String room = plan().room(plan(at));
            return Bunks.safe(room) || "elevator".equals(room);
        }
        @Override public net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> kind(Residents.Spot spot) { return Residents.kind(floor, spot.room(), level.random); }
    }

    /** Null outside of the undergrounds. */
    @Nullable
    static Place place(Level level, BlockPos pos) {
        int floor = Lift.index(level);
        if (floor < 0 || floor >= Underground.FLOORS || !(level instanceof ServerLevel server)) return null;
        int id = Underground.id(pos.getX()), epoch = Underground.epoch(pos.getZ());
        if (id < 0 || epoch < 0 || Math.abs(pos.getX() - Underground.middleX(id)) > 720 || Math.abs(pos.getZ() - Underground.middleZ(epoch)) > 720) return null;
        return new Place(server, id, epoch, floor);
    }

    /** Below, a floor. Above, a site with its yard. Null anywhere else. */
    @Nullable
    static Zone zone(Level level, BlockPos pos) {
        if (Lift.below(level)) return place(level, pos);
        if (!(level instanceof ServerLevel server)) return null;
        Zone[] found = new Zone[1];
        com.halcyon.lift.Lifts.get(server.getServer()).sites(level, (id, lift) -> {
            Site site = new Site(server, id, lift.subtract(Surface.LIFT));
            if (site.holds(pos)) found[0] = site;
        });
        return found[0];
    }

    /** Whether creatures break doors open there. They do above ground. Below, a shut door is what makes a room safe. */
    public static boolean forces(Level level, BlockPos pos) {
        return zone(level, pos) instanceof Site;
    }

    /** How far down somewhere is: 0 on the top floor, 1 on the bottom one, and 0 anywhere else. */
    public static float depth(Level level, BlockPos pos) {
        Place place = place(level, pos);
        return place == null ? 0 : place.floor() / (float) (Underground.HEIGHTS.length - 1);
    }

    public static boolean powered(Level level, BlockPos pos) {
        Zone zone = zone(level, pos);
        return zone == null || zone.powered();
    }

    // ---- locks
    /** What is missing to open a door, or null if nothing is. */
    @Nullable
    public static Component locked(Player player, SlidingDoorEntity door) {
        if (place(door.getLevel(), door.getBlockPos()) instanceof Place place && (Lockdown.dark(place) || Ruin.dark(place))) return Component.empty(); // it only beeps
        if (!powered(door.getLevel(), door.getBlockPos())) return Component.translatable(Lift.below(door.getLevel()) ? "halcyon.terminal.dead" : "halcyon.terminal.dead_site");
        for (String needs : door.needs().split("\\+")) {
            if (needs.equals("power")) continue;
            if (needs.startsWith("trial")) return Component.empty(); // nobody opens those: Trials does
            if (needs.equals("exit")) return com.halcyon.lift.Practice.passes(player) ? null : Component.empty();
            if (needs.equals("surgeon")) { // on the floor that is an operator's own, see lift/Practice
                if (!player.hasPermissions(2)) return Component.empty();
                continue;
            }
            if (needs.equals("task")) {
                Place place = place(door.getLevel(), door.getBlockPos());
                Component missing = place == null ? null : Tasks.missing(place);
                if (missing != null) return missing;
                continue;
            }
            Item card = BuiltInRegistries.ITEM.get(Halcyon.id(needs));
            if (!player.isCreative() && !player.getInventory().hasAnyMatching(s -> s.is(card))) return Component.translatable("halcyon.terminal.card", card.getDescription());
        }
        return null;
    }

    // ---- power
    /** Whether the doors here have all let go, and stay open: the power is gone for good and nobody is to be shut in. */
    public static boolean open(Level level, BlockPos pos) {
        return Lift.below(level) && place(level, pos) instanceof Place place && Ruin.dark(place);
    }

    /** Someone uses the console that a floor gets its power from. */
    public static boolean fuse(Player player, BlockPos pos) {
        Zone zone = zone(player.level(), pos);
        if (zone == null) return false;
        if (zone instanceof Place place && Ruin.dark(place)) return true; // no fuse helps any more
        if (zone instanceof Place place && Lockdown.reset(place, pos)) return true; // it only tripped
        if (zone instanceof Place place && Theme.of(place.floor).mode == Theme.Mode.ORDER && zone.powered() && !place.finished()) { // it knows what order the pumps want
            return true;
        }
        if (zone.powered()) {
            return true;
        }
        if (zone instanceof Place place && Theme.of(place.floor).mode == Theme.Mode.POWER && place.have() == Furnishing.FUSES[place.floor]) { // all of them are in: the switch
            if (!place.finished()) {
                place.level.playSound(null, pos, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.4f, 0.45f);
                return true;
            }
            place.give(place.needed());
            place.level.playSound(null, pos, ModSounds.SWITCH.get(), SoundSource.BLOCKS, 3, 0.55f);
            start(place, pos);
            Maze.thrown(place, player);
            return true;
        }
        int needed = zone.needed(), slot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize() && slot < 0; i++) if (player.getInventory().getItem(i).is(ModItems.FUSE)) slot = i;
        if (slot < 0) {
            return false;
        }
        if (!player.isCreative()) player.getInventory().getItem(slot).shrink(1);
        zone.give(zone.have() + 1);
        zone.level().playSound(null, pos, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.4f, 0.6f);
        if (!zone.powered()) {
            return true;
        }
        start(zone, pos);
        return true;
    }

    /** For commands: one more creature for the floor someone is on, now. */
    public static int send(ServerPlayer player) {
        Zone zone = zone(player.level(), player.blockPosition());
        net.minecraft.world.entity.Mob mob = zone == null ? null : Residents.send(zone, List.of(player));
        if (mob != null) Halcyon.LOGGER.info("CHECK sent {} to {}, {} blocks away", mob.getType().toShortString(), zone.key() + "/" + zone.slot(), Math.round(mob.distanceTo(player)));
        return mob == null ? 0 : 1;
    }

    /** For commands: gives the floor or the site someone is on its power back. */
    public static boolean restore(ServerPlayer player) {
        Zone zone = zone(player.level(), player.blockPosition());
        if (zone instanceof Place place && Lockdown.reset(place, player.blockPosition())) return true;
        if (zone instanceof Place place && place.powered() && !place.finished()) { // asked twice: what else the floor wants is done as well
            place.mark(place.plan().things.goal(place.floor));
            return true;
        }
        if (zone == null || zone.powered() || zone instanceof Place dead && Ruin.dark(dead)) return false;
        if (zone instanceof Place place && Theme.of(place.floor).mode == Theme.Mode.POWER) place.mark(place.plan().things.goal(place.floor));
        zone.give(zone.needed());
        start(zone, player.blockPosition());
        if (zone instanceof Place place) Maze.thrown(place, player);
        return true;
    }

    /** The lamps come back one after the other, going out from where the power is. */
    private record Wave(Zone zone, List<BlockPos> lamps, BlockPos from, int[] next, int[] time) {}

    private static final List<Wave> WAVES = new ArrayList<>();
    private static final ConcurrentLinkedQueue<Fresh> LOADED = new ConcurrentLinkedQueue<>();

    static void start(Zone zone, BlockPos from) {
        List<BlockPos> lamps = new ArrayList<>(zone.lamps());
        lamps.sort(Comparator.comparingDouble(at -> at.distSqr(from)));
        WAVES.add(new Wave(zone, lamps, from, new int[1], new int[1]));
        zone.level().playSound(null, from, ModSounds.LIFT_START.get(), SoundSource.BLOCKS, 3, 0.8f);
    }

    private record Fresh(ServerLevel level, ChunkPos chunk) {}

    /** Chunks that were out of reach when their lamps should have changed. They can come back without being loaded anew, and then no event tells. */
    private static final java.util.Set<Fresh> AWAY = new java.util.HashSet<>();

    static void away(ServerLevel level, BlockPos lamp) {
        AWAY.add(new Fresh(level, new ChunkPos(lamp)));
    }

    public static void onChunk(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) LOADED.add(new Fresh(level, event.getChunk().getPos()));
    }

    public static void onTick(ServerTickEvent.Post event) {
        WAVES.removeIf(wave -> {
            ServerLevel level = wave.zone.level();
            if (event.getServer().getLevel(level.dimension()) != level) return true; // another world
            double reach = Math.pow(++wave.time[0] * 1.6, 2);
            for (; wave.next[0] < wave.lamps.size() && wave.lamps.get(wave.next[0]).distSqr(wave.from) < reach; wave.next[0]++) {
                BlockPos at = wave.lamps.get(wave.next[0]);
                if (!level.isLoaded(at)) {
                    away(level, at);
                    continue;
                }
                if (wave.zone instanceof Place place && Ruin.dark(place)) return true;
                Lamp.revive(level, at);
                if (wave.next[0] % 5 == 0) level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 0.7f, 0.8f + level.random.nextFloat() * 0.3f);
            }
            return wave.next[0] >= wave.lamps.size();
        });
        Lockdown.tick(event.getServer());
        Refuge.tick(event.getServer());
        Alive.tick(event.getServer());
        if (event.getServer().getTickCount() % 5 == 0) AWAY.removeIf(away -> away.level.hasChunk(away.chunk.x, away.chunk.z) && LOADED.add(away));
        for (int i = LOADED.size(); i > 0; i--) { // those that were not there when the power came back
            Fresh fresh = LOADED.poll();
            if (fresh == null) break;
            if (event.getServer().getLevel(fresh.level.dimension()) != fresh.level) continue;
            if (!fresh.level.hasChunk(fresh.chunk.x, fresh.chunk.z)) {
                if (Lift.below(fresh.level)) AWAY.add(fresh);
                continue;
            }
            Zone any = zone(fresh.level, fresh.chunk.getMiddleBlockPosition(Lift.below(fresh.level) ? Underground.LEVEL : Site.ANY));
            if (any instanceof Site && any.powered()) any.lamps(fresh.chunk).forEach(at -> Lamp.revive(fresh.level, at));
            else if (any instanceof Place place && Ruin.dark(place)) {
                place.everyLamp(fresh.chunk).forEach(at -> Lamp.kill(fresh.level, at));
                place.doors(fresh.chunk).forEach(at -> Ruin.open(fresh.level, at));
            }
            else if (any instanceof Place place && place.powered()) place.lamps(fresh.chunk).forEach(at -> Lamp.revive(fresh.level, at));
            else if (any instanceof Place place && Lockdown.dark(place)) place.lamps(fresh.chunk).forEach(at -> Lamp.kill(fresh.level, at));
        }
        Residents.tick(event.getServer());
        Guests.tick(event.getServer());
        Ruin.tick();
        Klaxons.tick(event.getServer());
        Maze.tick(event.getServer());
        Trials.tick(event.getServer());
        Keys.tick(event.getServer());
        Ruin.votes(event.getServer());
    }

    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        WAVES.clear();
        LOADED.clear();
        AWAY.clear();
        Residents.forget();
        Lockdown.forget();
        Refuge.forget();
        Alive.forget();
        Ruin.forget();
        Klaxons.forget();
        Maze.forget();
        Trials.forget();
        Keys.forget();
    }

    // ---- nobody digs their way round a lock
    private static boolean below(Level level, BlockState state) {
        return Lift.below(level) && state.is(PART);
    }

    /** Whether this block belongs to the facility, above or below, and so stays where it is. What people put up themselves does not. */
    public static boolean holds(Level level, BlockPos pos, BlockState state) {
        if (below(level, state)) return true;
        if (state.isAir() || !(level instanceof ServerLevel server) || Lift.below(level)) return false;
        com.halcyon.lift.Lifts lifts = com.halcyon.lift.Lifts.get(server.getServer());
        return state.is(PART) && lifts.around(level, pos) || site(server, pos, state) instanceof Site site && (site.made(pos, state) || site.keeps(pos, state));
    }

    /** Whether it is one of the doors above ground, the lift's too, or part of the generator house: those do not go in any way, not even if some other mod just takes them away. */
    public static boolean keeps(Level level, BlockPos pos, BlockState state) {
        return state.is(PART) && level instanceof ServerLevel server && server.getServer().isSameThread() && !Lift.below(level)
                && (Site.door(state) && com.halcyon.lift.Lifts.get(server.getServer()).around(level, pos) || site(server, pos, state) instanceof Site site && site.keeps(pos, state));
    }

    /** For those who ask how hard a block is and nothing else, such as Create's drills and whatever moves buildings. */
    public static boolean unbreakable(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return level instanceof ServerLevel server && server.getServer().isSameThread() && holds(server, pos, state);
    }

    /** The site a block may belong to. Until its lift has been found, which takes somebody to come near it, the world itself knows where one stands. */
    @Nullable
    private static Site site(ServerLevel level, BlockPos pos, BlockState state) {
        if (zone(level, pos) instanceof Site site) return site;
        return state.is(PART) && level.getServer().isSameThread() ? Site.standing(level, pos) : null;
    }

    /** What the server last said would not come loose, for a player's own game. */
    private static BlockPos held;

    public static void held(BlockPos pos) {
        held = pos;
    }

    public static void onHit(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && event.getAction() == net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START
                && holds(player.level(), event.getPos(), player.level().getBlockState(event.getPos())))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new com.halcyon.network.HeldPayload(event.getPos()));
    }

    public static void onDig(PlayerEvent.BreakSpeed event) {
        Level level = event.getEntity().level();
        if (event.getEntity().isCreative()) return;
        BlockPos pos = event.getPosition().orElse(null);
        if (below(level, event.getState()) || pos != null && (level.isClientSide ? pos.equals(held) : holds(level, pos, event.getState()))) event.setCanceled(true);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getPlayer().isCreative() && holds(event.getPlayer().level(), event.getPos(), event.getState())) event.setCanceled(true);
    }

    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(at -> holds(event.getLevel(), at, event.getLevel().getBlockState(at)));
    }

    /** Zombies beat doors down, and a few others take blocks with them. */
    public static void onMob(net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent event) {
        if (holds(event.getEntity().level(), event.getPos(), event.getState())) event.setCanceled(true);
    }

    public static void onPiston(net.neoforged.neoforge.event.level.PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getStructureHelper() instanceof net.minecraft.world.level.block.piston.PistonStructureResolver moves) || !moves.resolve()) return;
        for (List<BlockPos> all : List.of(moves.getToPush(), moves.getToDestroy())) for (BlockPos at : all) if (holds(level, at, level.getBlockState(at))) { event.setCanceled(true); return; }
    }

    // ---- kept with the world
    private static Annex load(CompoundTag tag, HolderLookup.Provider registries) {
        Annex annex = new Annex();
        CompoundTag all = tag.getCompound("Fuses");
        for (String key : all.getAllKeys()) annex.fuses.put(key, all.getIntArray(key));
        return annex;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        fuses.forEach((key, have) -> all.putIntArray(key, have.clone()));
        tag.put("Fuses", all);
        return tag;
    }
}
