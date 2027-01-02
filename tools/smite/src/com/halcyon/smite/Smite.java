package com.halcyon.smite;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * A temporary mod for servers only. It finds the facilities that Halcyon put above ground in the overworld, says which it would keep so that they
 * stand far apart, and on an operator's word takes the others away and puts land back. Nothing happens by itself: not at the start, not on a timer.
 *
 * /smite scan [blocks apart]   reads only. Writes config/halcyon-smite/plan.txt and says what it found.
 * /smite list [page]           what the scan found.
 * /smite keep N | remove N | remove all | keep all      changes the plan for one site or all.
 * /smite go                    takes away what the plan says, a chunk a tick. Goes on after a restart only when told "go" again.
 * /smite stop                  stops after the chunk it is at.
 * /smite status
 */
@Mod("halcyonsmite")
public final class Smite {
    static final Logger LOG = LogManager.getLogger("HalcyonSmite");
    static final ResourceLocation ANNEX = ResourceLocation.fromNamespaceAndPath("halcyon", "annex");
    /** The building: as wide, as deep and as high as Halcyon makes it, with its lift at this place in it. */
    static final int W = 121, D = 111, H = 58, DEEP = 4, LIFT_X = 60, LIFT_Z = 87;
    /** How the world was made until January 2027. A datapack may have changed it since, so both are looked at. */
    static final RandomSpreadStructurePlacement OLD = new RandomSpreadStructurePlacement(30, 14, RandomSpreadType.LINEAR, 482091735);

    static final class Site {
        int n;
        BlockPos corner;
        ChunkPos start;
        boolean painted;          // at least one of its chunks is finished, so there are blocks
        boolean lift, ridden;     // Halcyon knows its lift; somebody has gone down with it
        int foreignBlocks, foreignThings, chunksDone, chunksAll;
        long inhabited;           // the longest that players have been about any of its chunks, in ticks
        String things = "";
        final Map<String, Integer> kinds = new HashMap<>();
        boolean keep, forced, done;
        String why = "";

        int midX() { return corner.getX() + W / 2; }
        int midZ() { return corner.getZ() + D / 2; }
        boolean left() { return inhabited >= 1200 && (foreignThings > 0 || foreignBlocks >= 6); }
        boolean used() { return ridden || left(); }
    }

    private final List<Site> sites = new ArrayList<>();
    private int apart = 3000;
    private String state = "idle";
    private String note = "";

    public Smite() {
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::stopping);
    }

    /** If the server takes long to stop, this says in the log what it still waits for. It changes nothing. */
    private void stopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        state = "idle";
        work = null;
        MinecraftServer server = event.getServer();
        Thread watch = new Thread(() -> {
            try {
                for (int n = 0; n < 20; n++) {
                    Thread.sleep(30000);
                    for (ServerLevel level : server.getAllLevels()) {
                        var map = level.getChunkSource().chunkMap;
                        if (!map.hasWork()) continue;
                        StringBuilder text = new StringBuilder();
                        for (String name : new String[] {"updatingChunkMap", "pendingUnloads", "toDrop", "unloadQueue"}) {
                            Field f = net.minecraft.server.level.ChunkMap.class.getDeclaredField(name);
                            f.setAccessible(true);
                            Object o = f.get(map);
                            text.append(name).append(' ').append(o instanceof java.util.Collection<?> c ? c.size() : o instanceof Map<?, ?> m ? m.size() : -1).append(", ");
                        }
                        Field t = net.minecraft.server.level.DistanceManager.class.getDeclaredField("tickets");
                        t.setAccessible(true);
                        Map<?, ?> tickets = (Map<?, ?>) t.get(map.getDistanceManager());
                        text.append("tickets ").append(tickets.size()).append(": ");
                        int shown = 0;
                        for (var e : tickets.entrySet()) { if (shown++ > 8) break; text.append(new ChunkPos((Long) e.getKey())).append(' ').append(e.getValue()).append("; "); }
                        LOG.warn("Still stopping, {} waits for: {}", level.dimension().location(), text);
                    }
                }
            } catch (Throwable e) {
                LOG.warn("watch: {}", e.toString());
            }
        }, "smite stop watch");
        watch.setDaemon(true);
        watch.start();
    }

    // ---------------------------------------------------------------- commands
    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("smite").requires(s -> s.hasPermission(4))
                .then(Commands.literal("scan").executes(c -> scan(c.getSource(), 3000))
                        .then(Commands.argument("apart", IntegerArgumentType.integer(0, 100000)).executes(c -> scan(c.getSource(), IntegerArgumentType.getInteger(c, "apart")))))
                .then(Commands.literal("list").executes(c -> list(c.getSource(), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(c -> list(c.getSource(), IntegerArgumentType.getInteger(c, "page")))))
                .then(Commands.literal("keep").then(Commands.argument("which", StringArgumentType.word()).executes(c -> decide(c.getSource(), StringArgumentType.getString(c, "which"), true))))
                .then(Commands.literal("remove").then(Commands.argument("which", StringArgumentType.word()).executes(c -> decide(c.getSource(), StringArgumentType.getString(c, "which"), false))))
                .then(Commands.literal("go").executes(c -> go(c.getSource())))
                .then(Commands.literal("stop").executes(c -> { if (state.equals("removing")) { state = "idle"; work = null; } say(c.getSource(), "Stopped. \"/smite go\" goes on where it was."); return 1; }))
                .then(Commands.literal("status").executes(c -> { say(c.getSource(), status()); return 1; })));
    }

    private static void say(CommandSourceStack to, String text) {
        to.sendSuccess(() -> Component.literal("[smite] " + text), true);
        LOG.info(text);
    }

    private String status() {
        long keep = sites.stream().filter(s -> s.keep).count(), done = sites.stream().filter(s -> s.done).count();
        return "State: " + state + ". " + sites.size() + " sites known, " + keep + " to keep, " + (sites.size() - keep) + " to remove, " + done + " removed so far. " + note;
    }

    // ---------------------------------------------------------------- scan: reads only
    private CommandSourceStack asker;
    private final ArrayDeque<ChunkPos> toRead = new ArrayDeque<>();
    private int reading;
    private final ArrayDeque<Site> toLook = new ArrayDeque<>();
    private Site looking;
    private final ArrayDeque<ChunkPos> lookChunks = new ArrayDeque<>();
    private Object lookPlan;

    private int scan(CommandSourceStack source, int blocks) {
        if (!state.equals("idle")) { say(source, "Busy: " + state); return 0; }
        MinecraftServer server = source.getServer();
        ServerLevel level = server.overworld();
        apart = blocks;
        sites.clear();
        toRead.clear();
        toLook.clear();
        asker = source;
        Set<ChunkPos> may = new LinkedHashSet<>();
        List<RandomSpreadStructurePlacement> spreads = new ArrayList<>(List.of(OLD));
        StructureSet set = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(ANNEX);
        if (set != null && set.placement() instanceof RandomSpreadStructurePlacement now && (now.spacing() != OLD.spacing() || now.separation() != OLD.separation())) spreads.add(now);
        Path regions = server.getWorldPath(LevelResource.ROOT).resolve("region");
        Pattern name = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
        int files = 0;
        try (var all = Files.list(regions)) {
            for (Path file : (Iterable<Path>) all::iterator) {
                Matcher m = name.matcher(file.getFileName().toString());
                if (!m.matches() || Files.size(file) == 0) continue;
                files++;
                int rx = Integer.parseInt(m.group(1)) * 32, rz = Integer.parseInt(m.group(2)) * 32;
                for (RandomSpreadStructurePlacement spread : spreads) for (int x = rx - spread.spacing(); x < rx + 32 + spread.spacing(); x += Math.max(1, spread.spacing() / 2)) for (int z = rz - spread.spacing(); z < rz + 32 + spread.spacing(); z += Math.max(1, spread.spacing() / 2)) {
                    ChunkPos c = spread.getPotentialStructureChunk(level.getSeed(), x, z);
                    if (c.x >= rx && c.x < rx + 32 && c.z >= rz && c.z < rz + 32) may.add(c);
                }
            }
        } catch (Exception e) {
            say(source, "Cannot read " + regions + ": " + e);
            return 0;
        }
        toRead.addAll(may);
        state = "scanning";
        note = "";
        say(source, "Scanning " + files + " region files of the overworld: " + may.size() + " places where one may stand. This only reads.");
        return 1;
    }

    /** What a chunk says of a facility that starts in it: its corner, or null. From memory if the chunk is loaded, else from the disk. */
    private void read(ServerLevel level, ChunkPos pos) {
        LevelChunk loaded = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (loaded != null) {
            Structure annex = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ANNEX);
            StructureStart start = annex == null ? null : loaded.getStartForStructure(annex);
            if (start != null && start.isValid() && !start.getPieces().isEmpty()) { var box = start.getPieces().get(0).getBoundingBox(); found(pos, new BlockPos(box.minX(), box.minY(), box.minZ())); }
            return;
        }
        reading++;
        level.getChunkSource().chunkMap.read(pos).whenCompleteAsync((tag, error) -> {
            reading--;
            if (error != null || tag == null || tag.isEmpty()) return;
            CompoundTag start = tag.get().getCompound("structures").getCompound("starts").getCompound(ANNEX.toString());
            if (!start.contains("Children")) return;
            ListTag pieces = start.getList("Children", Tag.TAG_COMPOUND);
            if (pieces.isEmpty()) return;
            int[] box = pieces.getCompound(0).getIntArray("BB");
            if (box.length == 6) found(pos, new BlockPos(box[0], box[1], box[2]));
        }, level.getServer());
    }

    private void found(ChunkPos start, BlockPos corner) {
        Site site = new Site();
        site.start = start;
        site.corner = corner;
        sites.add(site);
    }

    /** Looks at one chunk of a site: how much of it is there, and what in it Halcyon did not put there. */
    private void look(ServerLevel level, Site site, ChunkPos pos, Object plan) {
        site.chunksAll++;
        LevelChunk loaded = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (loaded != null) {
            site.chunksDone++;
            site.painted = true;
            site.inhabited = Math.max(site.inhabited, loaded.getInhabitedTime());
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int x = Math.max(pos.getMinBlockX(), site.corner.getX()); x <= Math.min(pos.getMaxBlockX(), site.corner.getX() + W - 1); x++) for (int z = Math.max(pos.getMinBlockZ(), site.corner.getZ()); z <= Math.min(pos.getMaxBlockZ(), site.corner.getZ() + D - 1); z++)
                for (int y = -DEEP; y <= H; y++) compare(site, plan, x, y, z, BuiltInRegistries.BLOCK.getKey(loaded.getBlockState(at.set(x, site.corner.getY() + y, z)).getBlock()).toString());
            for (var be : loaded.getBlockEntities().values()) thing(site, plan, be.getBlockPos(), BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()) + "");
            return;
        }
        reading++;
        level.getChunkSource().chunkMap.read(pos).whenCompleteAsync((tag, error) -> {
            reading--;
            if (error != null || tag == null || tag.isEmpty()) return;
            CompoundTag chunk = tag.get();
            if (!chunk.getString("Status").endsWith("full")) return;
            site.chunksDone++;
            site.painted = true;
            site.inhabited = Math.max(site.inhabited, chunk.getLong("InhabitedTime"));
            for (Tag each : chunk.getList("sections", Tag.TAG_COMPOUND)) {
                CompoundTag section = (CompoundTag) each;
                int sy = section.getByte("Y") * 16;
                if (sy + 15 < site.corner.getY() - DEEP || sy > site.corner.getY() + H) continue;
                CompoundTag states = section.getCompound("block_states");
                ListTag palette = states.getList("palette", Tag.TAG_COMPOUND);
                long[] data = states.getLongArray("data");
                if (palette.isEmpty()) continue;
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1)), per = 64 / bits;
                long mask = (1L << bits) - 1;
                for (int x = Math.max(pos.getMinBlockX(), site.corner.getX()); x <= Math.min(pos.getMaxBlockX(), site.corner.getX() + W - 1); x++) for (int z = Math.max(pos.getMinBlockZ(), site.corner.getZ()); z <= Math.min(pos.getMaxBlockZ(), site.corner.getZ() + D - 1); z++)
                    for (int y = Math.max(sy, site.corner.getY() - DEEP); y <= Math.min(sy + 15, site.corner.getY() + H); y++) {
                        int i = (y & 15) << 8 | (z & 15) << 4 | x & 15;
                        int p = data.length == 0 ? 0 : (int) (data[i / per] >>> i % per * bits & mask);
                        compare(site, plan, x, y - site.corner.getY(), z, p < palette.size() ? palette.getCompound(p).getString("Name") : "minecraft:air");
                    }
            }
            for (Tag each : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
                CompoundTag be = (CompoundTag) each;
                thing(site, plan, new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be.getString("id"));
            }
        }, level.getServer());
    }

    private static final Set<String> GROWS = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:snow", "minecraft:short_grass", "minecraft:tall_grass", "minecraft:fern", "minecraft:large_fern", "minecraft:water", "minecraft:ice",
            "minecraft:fire", "minecraft:vine", "minecraft:dead_bush", "minecraft:dandelion", "minecraft:poppy", "minecraft:moss_carpet", "minecraft:powder_snow", "minecraft:lava");

    private static final Set<String> SOIL = Set.of("minecraft:dirt", "minecraft:grass_block", "minecraft:coarse_dirt", "minecraft:podzol", "minecraft:mycelium", "minecraft:dirt_path", "minecraft:rooted_dirt", "minecraft:mud");

    /** A block that is neither what Halcyon built there, nor Halcyon's, nor what grows or falls by itself: somebody put it there. */
    private static void compare(Site site, Object plan, int x, int y, int z, String name) {
        if (y < 0 || name.startsWith("halcyon:") || natural(name)) return; // under the floor the world puts ores and gravel by itself
        if (plan == null) return; // without Halcyon's plan only the things with something in them can be told apart
        String meant = planned(plan, x - site.corner.getX(), y, z - site.corner.getZ());
        if (!name.equals(meant)) { site.foreignBlocks++; site.kinds.merge(name + " for " + meant, 1, Integer::sum); }
    }

    private static final Map<String, Boolean> NATURAL = new java.util.concurrent.ConcurrentHashMap<>();

    /** What grows, falls or lies there without anybody: trees, plants, snow, soil, stone and ores. */
    private static boolean natural(String name) {
        return NATURAL.computeIfAbsent(name, n -> {
            if (GROWS.contains(n) || SOIL.contains(n) || n.endsWith("_leaves") || n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_ore") || n.contains("mushroom") || n.contains("bee_nest") || n.contains("pumpkin") || n.contains("melon") || n.contains("dripstone") || n.contains("bamboo") || n.contains("cactus") || n.contains("berry") || n.contains("sugar_cane") || n.endsWith("gravel") || n.contains("moss")) return true;
            ResourceLocation id = ResourceLocation.tryParse(n);
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
            BlockState state = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
            return state.isAir() || state.canBeReplaced() || state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.is(net.minecraft.tags.BlockTags.SAPLINGS)
                    || state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.tags.BlockTags.SAND) || state.is(net.minecraft.tags.BlockTags.SNOW) || state.is(net.minecraft.tags.BlockTags.ICE);
        });
    }

    private static void thing(Site site, Object plan, BlockPos at, String id) {
        if (id.startsWith("halcyon:") || id.equals("minecraft:beehive") || at.getX() < site.corner.getX() || at.getX() >= site.corner.getX() + W || at.getZ() < site.corner.getZ() || at.getZ() >= site.corner.getZ() + D || at.getY() < site.corner.getY() - DEEP || at.getY() > site.corner.getY() + H) return;
        if (plan != null) {
            String meant = planned(plan, at.getX() - site.corner.getX(), at.getY() - site.corner.getY(), at.getZ() - site.corner.getZ());
            if (!meant.equals("minecraft:air") && !meant.startsWith("halcyon:")) return; // Halcyon put a thing of the game's own there
        }
        site.foreignThings++;
        if (site.things.length() < 120) site.things += (site.things.isEmpty() ? "" : ", ") + id.replace("minecraft:", "") + " " + at.toShortString();
    }

    // ---- what Halcyon knows, asked without needing its code to build this: if that fails, the scan says so and is more careful
    private static Method planMethod, canvasMethod, atMethod;
    private static boolean planFailed;

    private static Object plan(ServerLevel level, BlockPos corner) {
        if (planFailed) return null;
        try {
            if (planMethod == null) {
                Class<?> surface = Class.forName("com.halcyon.facility.Surface");
                planMethod = surface.getDeclaredMethod("plan", long.class, BlockPos.class);
                planMethod.setAccessible(true);
                canvasMethod = planMethod.getReturnType().getDeclaredMethod("canvas");
                canvasMethod.setAccessible(true);
                atMethod = canvasMethod.getReturnType().getDeclaredMethod("at", int.class, int.class, int.class);
                atMethod.setAccessible(true);
            }
            return canvasMethod.invoke(planMethod.invoke(null, level.getSeed(), corner));
        } catch (Throwable e) {
            planFailed = true;
            LOG.warn("Halcyon's plan of a building cannot be asked for: {}", e.toString());
            return null;
        }
    }

    private static String planned(Object canvas, int x, int y, int z) {
        try {
            BlockState state = (BlockState) atMethod.invoke(canvas, x, y, z);
            return state == null ? "minecraft:air" : BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        } catch (Throwable e) {
            return "minecraft:air";
        }
    }

    /** Halcyon's lifts: where their top is, whether somebody has been down, and the object itself. */
    private record Shaft(Object it, BlockPos top, boolean built, boolean site) {}

    private static List<Shaft> shafts(MinecraftServer server) {
        List<Shaft> all = new ArrayList<>();
        try {
            Class<?> lifts = Class.forName("com.halcyon.lift.Lifts");
            Object saved = lifts.getMethod("get", MinecraftServer.class).invoke(null, server);
            Field list = lifts.getDeclaredField("shafts");
            list.setAccessible(true);
            for (Object shaft : (List<?>) list.get(saved)) {
                Field top = shaft.getClass().getDeclaredField("top"), built = shaft.getClass().getDeclaredField("built"), site = shaft.getClass().getDeclaredField("site"), world = shaft.getClass().getDeclaredField("world");
                top.setAccessible(true); built.setAccessible(true); site.setAccessible(true); world.setAccessible(true);
                if (!world.get(shaft).equals(net.minecraft.world.level.Level.OVERWORLD)) continue;
                boolean ridden = built.getBoolean(shaft); // a week's end makes it unbuilt again, so its number and where its car is count too
                try {
                    Field epoch = shaft.getClass().getDeclaredField("epoch"), at = shaft.getClass().getDeclaredField("at");
                    epoch.setAccessible(true); at.setAccessible(true);
                    ridden |= epoch.getInt(shaft) > 0 || at.getInt(shaft) != -1;
                } catch (Throwable ignored) { }
                all.add(new Shaft(shaft, (BlockPos) top.get(shaft), ridden, site.getBoolean(shaft)));
            }
        } catch (Throwable e) {
            LOG.warn("Halcyon's lifts cannot be asked for: {}", e.toString());
            return null;
        }
        return all;
    }

    private static boolean in(Site site, BlockPos pos) {
        return pos.getX() >= site.corner.getX() && pos.getX() < site.corner.getX() + W && pos.getZ() >= site.corner.getZ() && pos.getZ() < site.corner.getZ() + D;
    }

    /** Which stay: all that are in use, then the others from the world's spawn outwards, each only if none that stays is nearer than asked. */
    private void choose(MinecraftServer server) {
        List<Shaft> shafts = shafts(server);
        for (Site site : sites) {
            site.lift = site.ridden = false;
            if (shafts != null) for (Shaft shaft : shafts) if (in(site, shaft.top)) { site.lift = true; site.ridden |= shaft.built; }
        }
        BlockPos spawn = server.overworld().getSharedSpawnPos();
        sites.sort(Comparator.comparingDouble(s -> Math.hypot(s.midX() - spawn.getX(), s.midZ() - spawn.getZ())));
        List<Site> kept = new ArrayList<>();
        for (Site site : sites) {
            site.keep = false;
            site.why = "";
            if (!site.painted) { site.keep = false; site.why = "not built yet, only planned: it is struck from the plan so that it never appears"; }
            else if (shafts == null || planFailed && site.inhabited >= 1200 && site.foreignThings > 0) { site.keep = true; site.why = "kept to be safe: Halcyon could not be asked about it"; }
            else if (site.ridden) { site.keep = true; site.why = "in use: somebody has gone down its elevator"; }
            else if (site.left()) { site.keep = true; site.why = "players were here for " + site.inhabited / 1200 + " min and may have left something: " + site.foreignThings + " chests and the like, " + site.foreignBlocks + " blocks that are not Halcyon's" + (site.things.isEmpty() ? "" : " (" + site.things + ")"); }
            if (site.keep) kept.add(site);
        }
        if (apart > 0) for (Site site : sites) {
            if (site.keep || !site.painted) continue;
            boolean near = false;
            for (Site other : kept) if (Math.hypot(site.midX() - other.midX(), site.midZ() - other.midZ()) < apart) { near = true; break; }
            if (near) continue;
            site.keep = true;
            site.why = "far enough from the others";
            kept.add(site);
        }
        for (int i = 0; i < sites.size(); i++) sites.get(i).n = i + 1;
    }

    private int list(CommandSourceStack source, int page) {
        if (sites.isEmpty()) load(source.getServer());
        if (sites.isEmpty()) { say(source, "Nothing scanned yet: /smite scan"); return 0; }
        int pages = (sites.size() + 11) / 12;
        say(source, "Page " + Math.min(page, pages) + " of " + pages + ". The whole list is in config/halcyon-smite/plan.txt");
        for (int i = (Math.min(page, pages) - 1) * 12; i < Math.min(sites.size(), Math.min(page, pages) * 12); i++) say(source, line(sites.get(i)));
        return 1;
    }

    private static String line(Site s) {
        return "#" + s.n + " at " + s.midX() + " " + s.corner.getY() + " " + s.midZ() + (s.done ? "  REMOVED" : s.keep ? "  KEEP" : "  REMOVE") + (s.forced ? " (your choice)" : "") + (s.why.isEmpty() ? "" : "  - " + s.why)
                + (s.lift && !s.ridden ? "  [somebody has been near, nobody has gone down]" : "");
    }

    private int decide(CommandSourceStack source, String which, boolean keep) {
        if (sites.isEmpty()) load(source.getServer());
        if (!state.equals("idle")) { say(source, "Busy: " + state); return 0; }
        int changed = 0;
        for (Site site : sites) {
            if (site.done || !which.equals("all") && !which.equals("" + site.n)) continue;
            if (!site.painted && keep) continue;
            if (site.keep != keep) { site.keep = keep; site.forced = true; changed++; }
            if (!which.equals("all")) say(source, line(site) + (!keep && site.used() ? "   CAREFUL: this one is in use. What players left there goes, and whoever is below it comes up into an open field." : ""));
        }
        save(source.getServer());
        say(source, changed + " changed. " + status());
        return 1;
    }

    // ---------------------------------------------------------------- the plan on disk, so that a stop of the server loses nothing
    private static Path file(MinecraftServer server) {
        return server.getServerDirectory().resolve("config").resolve("halcyon-smite").resolve("plan.txt");
    }

    private void save(MinecraftServer server) {
        StringBuilder text = new StringBuilder("# Halcyon site remover. apart=" + apart + "\n# number | corner x y z | start chunk x z | KEEP or REMOVE | done | forced | painted | ridden | lift | things | blocks | why | ticks players were about\n");
        for (Site s : sites) text.append(s.n).append('|').append(s.corner.getX()).append(' ').append(s.corner.getY()).append(' ').append(s.corner.getZ()).append('|').append(s.start.x).append(' ').append(s.start.z).append('|')
                .append(s.keep ? "KEEP" : "REMOVE").append('|').append(s.done).append('|').append(s.forced).append('|').append(s.painted).append('|').append(s.ridden).append('|').append(s.lift).append('|').append(s.foreignThings).append('|').append(s.foreignBlocks).append('|').append(s.why.replace('|', '/').replace('\n', ' ')).append('|').append(s.inhabited).append('\n');
        try {
            Files.createDirectories(file(server).getParent());
            Path tmp = file(server).resolveSibling("plan.txt.tmp");
            Files.writeString(tmp, text);
            Files.move(tmp, file(server), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            StringBuilder readable = new StringBuilder("Halcyon facilities above ground in this world. Kept ones stand at least " + apart + " blocks apart, unless they are in use.\n\n");
            for (Site s : sites) { readable.append(line(s)).append('\n'); if (!s.kinds.isEmpty()) readable.append("      blocks that differ: ").append(s.kinds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).map(e -> e.getValue() + " " + e.getKey()).collect(java.util.stream.Collectors.joining(", "))).append('\n'); }
            Files.writeString(file(server).resolveSibling("list.txt"), readable);
        } catch (Exception e) {
            LOG.error("Cannot write the plan", e);
        }
    }

    private void load(MinecraftServer server) {
        try {
            if (!Files.exists(file(server))) return;
            sites.clear();
            for (String row : Files.readAllLines(file(server))) {
                if (row.startsWith("#") || row.isBlank()) continue;
                String[] p = row.split("\\|", -1), c = p[1].split(" "), st = p[2].split(" ");
                Site s = new Site();
                s.n = Integer.parseInt(p[0]);
                s.corner = new BlockPos(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2]));
                s.start = new ChunkPos(Integer.parseInt(st[0]), Integer.parseInt(st[1]));
                s.keep = p[3].equals("KEEP"); s.done = Boolean.parseBoolean(p[4]); s.forced = Boolean.parseBoolean(p[5]); s.painted = Boolean.parseBoolean(p[6]); s.ridden = Boolean.parseBoolean(p[7]); s.lift = Boolean.parseBoolean(p[8]);
                s.foreignThings = Integer.parseInt(p[9]); s.foreignBlocks = Integer.parseInt(p[10]); s.why = p[11]; s.inhabited = p.length > 12 ? Long.parseLong(p[12]) : 0;
                sites.add(s);
            }
        } catch (Exception e) {
            LOG.error("Cannot read the plan", e);
            sites.clear();
        }
    }

    // ---------------------------------------------------------------- removal
    private static final class Work {
        Site site;
        final ArrayDeque<ChunkPos> chunks = new ArrayDeque<>(), grow = new ArrayDeque<>();
        final List<int[]> ring = new ArrayList<>(); // x, z, then the ids of top, under and cover
        final List<BlockState[]> ringStates = new ArrayList<>();
        int side;
        boolean started;
    }
    private Work work;
    private final Set<Site> later = new LinkedHashSet<>();

    private int go(CommandSourceStack source) {
        if (!state.equals("idle")) { say(source, "Busy: " + state); return 0; }
        if (sites.isEmpty()) load(source.getServer());
        if (sites.isEmpty()) { say(source, "Nothing scanned yet: /smite scan"); return 0; }
        long left = sites.stream().filter(s -> !s.keep && !s.done).count();
        if (left == 0) { say(source, "Nothing left to remove."); return 0; }
        asker = source;
        later.clear();
        state = "removing";
        say(source, "Removing " + left + " sites, a chunk a tick. \"/smite stop\" halts it. Sites with somebody close by are left for the end.");
        return 1;
    }

    private void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        try {
            if (state.equals("scanning")) scanTick(server, level);
            else if (state.equals("removing") && server.getAverageTickTimeNanos() < 45_000_000L) removeTick(server, level);
        } catch (Throwable e) {
            LOG.error("Stopped by an error", e);
            note = "Stopped by an error: " + e;
            state = "idle";
            work = null;
            if (asker != null) say(asker, note);
        }
    }

    private void scanTick(MinecraftServer server, ServerLevel level) {
        for (int i = 0; i < 24 && reading < 64 && !toRead.isEmpty(); i++) read(level, toRead.poll());
        if (!toRead.isEmpty() || reading > 0) return;
        if (looking == null && toLook.isEmpty() && sites.stream().noneMatch(s -> s.chunksAll > 0)) { // all starts are known: now each site is looked at
            toLook.addAll(sites);
            if (sites.isEmpty()) { finishScan(server); return; }
        }
        for (int i = 0; i < 12 && reading < 64; i++) {
            if (lookChunks.isEmpty()) {
                looking = toLook.poll();
                if (looking == null) break;
                lookPlan = plan(level, looking.corner);
                for (int x = looking.corner.getX() >> 4; x <= looking.corner.getX() + W - 1 >> 4; x++) for (int z = looking.corner.getZ() >> 4; z <= looking.corner.getZ() + D - 1 >> 4; z++) lookChunks.add(new ChunkPos(x, z));
                // the plan of one site is used by the answers that come back for it, so one site at a time
                while (!lookChunks.isEmpty()) look(level, looking, lookChunks.poll(), lookPlan);
                return;
            }
        }
        if (reading > 0 || !toLook.isEmpty()) return;
        finishScan(server);
    }

    private void finishScan(MinecraftServer server) {
        looking = null;
        choose(server);
        save(server);
        state = "idle";
        long keep = sites.stream().filter(s -> s.keep).count(), used = sites.stream().filter(Site::used).count(), planned = sites.stream().filter(s -> !s.painted).count();
        say(asker, "Scan done: " + sites.size() + " facilities. " + keep + " would stay (" + used + " of them because they are in use), " + (sites.size() - keep) + " would go (" + planned + " of those are not built yet)."
                + (planFailed ? " Halcyon could not be asked what it built, so changed blocks were not counted." : "") + " See /smite list and config/halcyon-smite/list.txt. Nothing was changed.");
    }

    private void removeTick(MinecraftServer server, ServerLevel level) {
        if (work == null) {
            Site next = null;
            for (Site s : sites) if (!s.keep && !s.done && !later.contains(s)) { next = s; break; }
            if (next == null) {
                state = "idle";
                save(server);
                say(asker, "Done. " + sites.stream().filter(s -> s.done).count() + " removed." + (later.isEmpty() ? "" : " " + later.size() + " were left because somebody was there: run /smite go again later.") + " Use /save-all, and take this mod out when you are finished.");
                return;
            }
            if (busy(server, level, next)) { later.add(next); return; }
            work = new Work();
            work.site = next;
            return;
        }
        Site site = work.site;
        Structure annex = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ANNEX);
        if (!work.started) { // first it is struck from the world's plan, so that nothing of it is built from now on
            work.started = true;
            ChunkAccess first = level.getChunk(site.start.x, site.start.z, ChunkStatus.STRUCTURE_STARTS, true);
            if (first instanceof net.minecraft.world.level.chunk.ImposterProtoChunk whole) first = whole.getWrapped(); // that one lets nothing be written
            if (annex != null && first != null) {
                Map<Structure, StructureStart> starts = new HashMap<>(first.getAllStarts());
                if (starts.remove(annex) != null) { first.setAllStarts(starts); first.setUnsaved(true); }
            }
            if (!site.painted) { finish(server, level, site); return; }
            ChunkPos lift = new ChunkPos(site.corner.getX() + LIFT_X >> 4, site.corner.getZ() + LIFT_Z >> 4);
            work.chunks.add(lift); // before Halcyon finds the lift in it and takes it on
            for (int x = site.corner.getX() >> 4; x <= site.corner.getX() + W - 1 >> 4; x++) for (int z = site.corner.getZ() >> 4; z <= site.corner.getZ() + D - 1 >> 4; z++) {
                ChunkPos c = new ChunkPos(x, z);
                if (!c.equals(lift)) work.chunks.add(c);
                if (c.getMinBlockX() >= site.corner.getX() && c.getMaxBlockX() < site.corner.getX() + W && c.getMinBlockZ() >= site.corner.getZ() && c.getMaxBlockZ() < site.corner.getZ() + D) work.grow.add(c);
            }
            return;
        }
        if (work.side < 4) { sample(level, work); work.side++; return; }
        if (!work.chunks.isEmpty()) {
            ChunkPos pos = work.chunks.poll();
            ChunkAccess saved = level.getChunk(pos.x, pos.z, ChunkStatus.EMPTY, true);
            if (saved == null || !saved.getPersistedStatus().isOrAfter(ChunkStatus.FULL)) return; // never finished: the world makes it later, without the building
            LevelChunk chunk = level.getChunk(pos.x, pos.z);
            clear(level, work, chunk, annex);
            return;
        }
        if (!work.grow.isEmpty()) { grow(level, work.grow.poll(), site); return; }
        finish(server, level, site);
    }

    /** Somebody stands in it or close to it, or is below it. */
    private static boolean busy(MinecraftServer server, ServerLevel level, Site site) {
        for (ServerPlayer player : level.players()) if (Math.abs(player.getX() - site.midX()) < W / 2 + 96 && Math.abs(player.getZ() - site.midZ()) < D / 2 + 96) return true;
        if (site.ridden) for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player.level().dimension().location().getNamespace().equals("halcyon")) return true;
        return false;
    }

    /** What the land is made of just outside one side of the yard: what lies on top, what is under that, and what covers it. */
    private static void sample(ServerLevel level, Work work) {
        Site s = work.site;
        int out = 5;
        for (int i = -out; i < (work.side < 2 ? W : D) + out; i += 3) {
            int x = work.side == 0 ? s.corner.getX() + i : work.side == 1 ? s.corner.getX() + i : work.side == 2 ? s.corner.getX() - out : s.corner.getX() + W - 1 + out;
            int z = work.side == 0 ? s.corner.getZ() - out : work.side == 1 ? s.corner.getZ() + D - 1 + out : s.corner.getZ() + i;
            int y = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, y, z);
            BlockState top = level.getBlockState(at), cover = Blocks.AIR.defaultBlockState();
            for (int n = 0; n < 12 && (!top.isSolidRender(level, at) || top.is(net.minecraft.tags.BlockTags.LOGS)); n++) { // down through snow, grass and trunks
                if (top.is(Blocks.SNOW)) cover = Blocks.SNOW.defaultBlockState();
                top = level.getBlockState(at.move(0, -1, 0));
            }
            if (!top.isSolidRender(level, at) || BuiltInRegistries.BLOCK.getKey(top.getBlock()).getNamespace().equals("halcyon")) continue;
            BlockState under = level.getBlockState(at.move(0, -1, 0));
            if (!under.isSolidRender(level, at)) under = top;
            if (top.hasProperty(BlockStateProperties.SNOWY)) top = top.setValue(BlockStateProperties.SNOWY, cover.is(Blocks.SNOW));
            work.ring.add(new int[] {x, z});
            work.ringStates.add(new BlockState[] {top, under, cover});
        }
    }

    private static void clear(ServerLevel level, Work work, LevelChunk chunk, Structure annex) {
        Site s = work.site;
        ChunkPos pos = chunk.getPos();
        if (annex != null) try { chunk.getAllReferences().getOrDefault(annex, new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).remove(s.start.toLong()); } catch (UnsupportedOperationException ignored) { }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
        int ground = s.corner.getY() - 1;
        for (var be : new ArrayList<>(chunk.getBlockEntities().values())) if (in(s, be.getBlockPos()) && be.getBlockPos().getY() >= s.corner.getY() - DEEP) Clearable.tryClear(be); // or what is in them lies about afterwards
        RandomSource random = RandomSource.create(pos.toLong() ^ level.getSeed());
        for (int x = Math.max(pos.getMinBlockX(), s.corner.getX()); x <= Math.min(pos.getMaxBlockX(), s.corner.getX() + W - 1); x++) for (int z = Math.max(pos.getMinBlockZ(), s.corner.getZ()); z <= Math.min(pos.getMaxBlockZ(), s.corner.getZ() + D - 1); z++) {
            BlockState top = grass, under = dirt, cover = air;
            long best = Long.MAX_VALUE;
            for (int i = 0; i < work.ring.size(); i++) {
                int[] r = work.ring.get(i);
                long far = (long) (r[0] - x) * (r[0] - x) + (long) (r[1] - z) * (r[1] - z) + random.nextInt(40);
                if (far < best) { best = far; top = work.ringStates.get(i)[0]; under = work.ringStates.get(i)[1]; cover = work.ringStates.get(i)[2]; }
            }
            int high = Math.max(s.corner.getY() + H + 2, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1);
            for (int y = high; y >= s.corner.getY() - DEEP; y--) {
                BlockState to = y > ground + 1 ? air : y == ground + 1 ? cover : y == ground ? top : under;
                at.set(x, y, z);
                if (level.getBlockState(at) != to) level.setBlock(at, to, 2 | 16);
            }
            boolean inner = x >> 4 << 4 >= s.corner.getX() && (x >> 4 << 4) + 15 < s.corner.getX() + W && z >> 4 << 4 >= s.corner.getZ() && (z >> 4 << 4) + 15 < s.corner.getZ() + D;
            if (!inner && cover.isAir() && top.is(Blocks.GRASS_BLOCK) && random.nextInt(7) == 0) level.setBlock(at.set(x, ground + 1, z), Blocks.SHORT_GRASS.defaultBlockState(), 2 | 16);
        }
        AABB box = new AABB(Math.max(pos.getMinBlockX(), s.corner.getX()), s.corner.getY() - DEEP, Math.max(pos.getMinBlockZ(), s.corner.getZ()), Math.min(pos.getMaxBlockX(), s.corner.getX() + W - 1) + 1, s.corner.getY() + H + 3, Math.min(pos.getMaxBlockZ(), s.corner.getZ() + D - 1) + 1);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof ServerPlayer) && (e instanceof ItemEntity || e instanceof HangingEntity || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("halcyon")))) entity.discard();
        chunk.setUnsaved(true);
    }

    /** What grows in that kind of land, put there as the world does it when it makes a chunk. */
    private static int grown;

    private static void grow(ServerLevel level, ChunkPos pos, Site site) {
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) level.getChunk(pos.x + i, pos.z + k); // or it is not there for what looks at the ground
        BlockPos origin = new BlockPos(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ());
        Holder<net.minecraft.world.level.biome.Biome> biome = level.getBiome(new BlockPos(pos.getMiddleBlockX(), site.corner.getY(), pos.getMiddleBlockZ()));
        List<HolderSet<PlacedFeature>> steps = biome.value().getGenerationSettings().features();
        int step = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
        if (steps.size() <= step) return;
        RandomSource random = RandomSource.create(pos.toLong() * 31 + level.getSeed());
        if (System.getProperty("smite.debug") != null) LOG.info("grow {} biome {} steps {} here {} height {}", pos, biome.unwrapKey().map(k -> k.location().toString()).orElse("?"), steps.size(), steps.get(step).size(), level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pos.getMiddleBlockX(), pos.getMiddleBlockZ()));
        for (Holder<PlacedFeature> feature : steps.get(step)) {
            try {
                if (feature.value().placeWithBiomeCheck(level, level.getChunkSource().getGenerator(), random, origin)) grown++;
            } catch (Throwable e) {
                LOG.warn("A plant could not be put back at {}: {}", pos, e.toString());
            }
        }
    }

    private void finish(MinecraftServer server, ServerLevel level, Site site) {
        List<Shaft> shafts = shafts(server);
        if (shafts != null) for (Shaft shaft : shafts) if (in(site, shaft.top) && shaft.site) try { // or Halcyon would go on keeping creatures where it stood
            Field flag = shaft.it.getClass().getDeclaredField("site");
            flag.setAccessible(true);
            flag.setBoolean(shaft.it, false);
            Object saved = Class.forName("com.halcyon.lift.Lifts").getMethod("get", MinecraftServer.class).invoke(null, server);
            ((net.minecraft.world.level.saveddata.SavedData) saved).setDirty();
        } catch (Throwable e) {
            LOG.warn("Halcyon still counts a lift at {}: {}", shaft.top, e.toString());
        }
        site.done = true;
        work = null;
        save(server);
        long left = sites.stream().filter(s -> !s.keep && !s.done).count();
        LOG.info("Removed #{} at {} {} {}; {} kinds of plants put back; {} to go", site.n, site.midX(), site.corner.getY(), site.midZ(), grown, left);
        grown = 0;
        if (left % 10 == 0 && left > 0 && asker != null) say(asker, left + " sites to go.");
    }
}
