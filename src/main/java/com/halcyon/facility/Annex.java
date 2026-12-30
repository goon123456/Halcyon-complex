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
    private static final TagKey<Block> PART = TagKey.create(Registries.BLOCK, Halcyon.id("annex_walls"));

    private final Map<String, int[]> fuses = new HashMap<>(); // by lift and layout, how many each floor has

    static Annex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Annex::new, Annex::load), "halcyon_annex");
    }

    /** One floor of one underground. */
    record Place(ServerLevel level, int id, int epoch, int floor) {
        Underground plan() { return Underground.of(level.getSeed(), id, epoch); }
        String key() { return id + "/" + epoch; }
        BlockPos real(BlockPos at) { return at.offset(Underground.middleX(id), 0, Underground.middleZ(epoch)); }
        int[] fuses() { return get(level.getServer()).fuses.getOrDefault(key(), new int[4]); }
        boolean powered() { return fuses()[floor] >= Furnishing.FUSES[floor]; }
    }

    /** Null outside of the undergrounds. */
    @Nullable
    static Place place(Level level, BlockPos pos) {
        if (level.dimension() != Lift.ANNEX || !(level instanceof ServerLevel server)) return null;
        int id = Underground.id(pos.getX()), epoch = Underground.epoch(pos.getZ()), floor = 0;
        if (id < 0 || epoch < 0 || Math.abs(pos.getX() - Underground.middleX(id)) > 720 || Math.abs(pos.getZ() - Underground.middleZ(epoch)) > 720) return null;
        while (floor < 3 && pos.getY() < Underground.HEIGHTS[floor] - 9) floor++;
        return new Place(server, id, epoch, floor);
    }

    public static boolean powered(Level level, BlockPos pos) {
        Place place = place(level, pos);
        return place == null || place.powered();
    }

    // ---- locks
    /** What is missing to open a door, or null if nothing is. */
    @Nullable
    public static Component locked(Player player, SlidingDoorEntity door) {
        if (!powered(door.getLevel(), door.getBlockPos())) return Component.translatable("halcyon.terminal.dead");
        if (door.needs().equals("power")) return null;
        Item card = BuiltInRegistries.ITEM.get(Halcyon.id(door.needs()));
        return player.isCreative() || player.getInventory().contains(new ItemStack(card)) ? null : Component.translatable("halcyon.terminal.card", card.getDescription());
    }

    // ---- power
    /** Someone uses the console that a floor gets its power from. */
    public static boolean fuse(Player player, BlockPos pos) {
        Place place = place(player.level(), pos);
        if (place == null) return false;
        if (place.powered()) {
            player.displayClientMessage(Component.translatable("halcyon.power.running"), true);
            return true;
        }
        int needed = Furnishing.FUSES[place.floor];
        int slot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize() && slot < 0; i++) if (player.getInventory().getItem(i).is(ModItems.FUSE)) slot = i;
        if (slot < 0) {
            player.displayClientMessage(Component.translatable("halcyon.power.missing", needed - place.fuses()[place.floor], needed), true);
            return false;
        }
        if (!player.isCreative()) player.getInventory().getItem(slot).shrink(1);
        Annex annex = get(place.level.getServer());
        int[] have = annex.fuses.computeIfAbsent(place.key(), k -> new int[4]);
        have[place.floor]++;
        annex.setDirty();
        place.level.playSound(null, pos, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.4f, 0.6f);
        if (!place.powered()) {
            player.displayClientMessage(Component.translatable("halcyon.power.fuse", have[place.floor], needed), true);
            return true;
        }
        start(place, pos);
        return true;
    }

    /** For commands: one more creature for the floor someone is on, now. */
    public static int send(ServerPlayer player) {
        Place place = place(player.level(), player.blockPosition());
        net.minecraft.world.entity.Mob mob = place == null ? null : Residents.send(place, List.of(player));
        if (mob != null) Halcyon.LOGGER.info("CHECK sent {} to floor {}, {} blocks away", mob.getType().toShortString(), place.floor, Math.round(mob.distanceTo(player)));
        return mob == null ? 0 : 1;
    }

    /** For commands: gives the floor someone is on its power back. */
    public static boolean restore(ServerPlayer player) {
        Place place = place(player.level(), player.blockPosition());
        if (place == null || place.powered()) return false;
        Annex annex = get(player.server);
        annex.fuses.computeIfAbsent(place.key(), k -> new int[4])[place.floor] = Furnishing.FUSES[place.floor];
        annex.setDirty();
        start(place, player.blockPosition());
        return true;
    }

    /** The lamps come back one after the other, going out from where the power is. */
    private record Wave(Place place, List<BlockPos> lamps, BlockPos from, int[] next, int[] time) {}

    private static final List<Wave> WAVES = new ArrayList<>();
    private static final ConcurrentLinkedQueue<ChunkPos> LOADED = new ConcurrentLinkedQueue<>();

    private static void start(Place place, BlockPos from) {
        List<BlockPos> lamps = new ArrayList<>();
        place.plan().things.lamps.get(place.floor).values().forEach(l -> l.forEach(at -> lamps.add(place.real(at))));
        lamps.sort(Comparator.comparingDouble(at -> at.distSqr(from)));
        WAVES.add(new Wave(place, lamps, from, new int[1], new int[1]));
        place.level.playSound(null, from, ModSounds.LIFT_START.get(), SoundSource.BLOCKS, 3, 0.8f);
        for (ServerPlayer player : place.level.getPlayers(p -> place.equals(place(p.level(), p.blockPosition())))) player.displayClientMessage(Component.translatable("halcyon.power.on"), true);
    }

    public static void onChunk(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Lift.ANNEX) LOADED.add(event.getChunk().getPos());
    }

    public static void onTick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().getLevel(Lift.ANNEX);
        if (level == null) return;
        WAVES.removeIf(wave -> {
            if (wave.place.level != level) return true; // another world
            double reach = Math.pow(++wave.time[0] * 1.6, 2);
            for (; wave.next[0] < wave.lamps.size() && wave.lamps.get(wave.next[0]).distSqr(wave.from) < reach; wave.next[0]++) {
                BlockPos at = wave.lamps.get(wave.next[0]);
                if (!level.isLoaded(at)) continue;
                Lamp.revive(level, at);
                if (wave.next[0] % 5 == 0) level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 0.7f, 0.8f + level.random.nextFloat() * 0.3f);
            }
            return wave.next[0] >= wave.lamps.size();
        });
        for (int i = LOADED.size(); i > 0; i--) { // those that were not there when the power came back
            ChunkPos chunk = LOADED.poll();
            if (chunk == null) break;
            BlockPos middle = chunk.getMiddleBlockPosition(Underground.HEIGHTS[0]);
            Place any = place(level, middle);
            if (any == null || !level.hasChunk(chunk.x, chunk.z)) continue;
            int[] have = any.fuses();
            long key = Furnishing.chunk(middle.offset(-Underground.middleX(any.id), 0, -Underground.middleZ(any.epoch)));
            for (int floor = 0; floor < 4; floor++) if (have[floor] >= Furnishing.FUSES[floor])
                for (BlockPos at : any.plan().things.lamps.get(floor).getOrDefault(key, List.of())) Lamp.revive(level, any.real(at));
        }
        Residents.tick(level);
    }

    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        WAVES.clear();
        LOADED.clear();
        Residents.forget();
    }

    // ---- nobody digs their way round a lock
    private static boolean holds(Level level, BlockState state) {
        return level.dimension() == Lift.ANNEX && state.is(PART);
    }

    public static void onDig(PlayerEvent.BreakSpeed event) {
        if (!event.getEntity().isCreative() && holds(event.getEntity().level(), event.getState())) event.setCanceled(true);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getPlayer().isCreative() && holds(event.getPlayer().level(), event.getState())) event.setCanceled(true);
    }

    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(at -> holds(event.getLevel(), event.getLevel().getBlockState(at)));
    }

    // ---- kept with the world
    private static Annex load(CompoundTag tag, HolderLookup.Provider registries) {
        Annex annex = new Annex();
        CompoundTag all = tag.getCompound("Fuses");
        for (String key : all.getAllKeys()) annex.fuses.put(key, java.util.Arrays.copyOf(all.getIntArray(key), 4));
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
