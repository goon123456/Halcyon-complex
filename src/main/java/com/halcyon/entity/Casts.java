package com.halcyon.entity;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Where in this dimension a Cast has been put, and whether it is still alive, so that nobody has to kill the same one twice. */
final class Casts extends SavedData {
    private final Map<BlockPos, Boolean> all = new HashMap<>();

    static Casts get(ServerLevel level) {
        return get(level, "halcyon_casts");
    }

    /** The same for the Paunch, which is not a Cast, but there is one of it too. */
    static Casts paunches(ServerLevel level) {
        return get(level, "halcyon_paunches");
    }

    private static Casts get(ServerLevel level, String name) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Casts::new, Casts::load), name);
    }

    private static Casts load(CompoundTag tag, HolderLookup.Provider registries) {
        Casts c = new Casts();
        for (long at : tag.getLongArray("Alive")) c.all.put(BlockPos.of(at), true);
        for (long at : tag.getLongArray("Dead")) c.all.put(BlockPos.of(at), false);
        return c;
    }

    /** Whether there is one, or was one, this close to a place. There is one to a floor, however many furnace halls it has. */
    boolean near(BlockPos pos, double range) {
        return all.keySet().stream().anyMatch(at -> at.closerThan(pos, range));
    }

    void set(BlockPos pos, boolean alive) {
        all.put(pos.immutable(), alive);
        setDirty();
    }

    void remove(BlockPos pos) {
        all.remove(pos);
        setDirty();
    }

    void clear() {
        all.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        for (boolean alive : new boolean[] {true, false})
            tag.put(alive ? "Alive" : "Dead", new LongArrayTag(all.entrySet().stream().filter(e -> e.getValue() == alive).mapToLong(e -> e.getKey().asLong()).toArray()));
        return tag;
    }
}
