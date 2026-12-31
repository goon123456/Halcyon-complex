package com.halcyon.entity;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Where in this dimension a Brood Mother has been put, and whether she is still alive, so that nobody meets the same one twice. */
final class Nests extends SavedData {
    private final Map<BlockPos, BroodMother.Nest> all = new HashMap<>();

    static Nests get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Nests::new, Nests::load), "halcyon_nests");
    }

    private static Nests load(CompoundTag tag, HolderLookup.Provider registries) {
        Nests n = new Nests();
        for (long at : tag.getLongArray("Alive")) n.all.put(BlockPos.of(at), BroodMother.Nest.ALIVE);
        for (long at : tag.getLongArray("Dead")) n.all.put(BlockPos.of(at), BroodMother.Nest.DEAD);
        return n;
    }

    BroodMother.Nest at(BlockPos pos) {
        return all.getOrDefault(pos, BroodMother.Nest.NONE);
    }

    void set(BlockPos pos, BroodMother.Nest nest) {
        if (nest == BroodMother.Nest.NONE) all.remove(pos);
        else all.put(pos.immutable(), nest);
        setDirty();
    }

    void clear() {
        all.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        for (BroodMother.Nest nest : new BroodMother.Nest[] {BroodMother.Nest.ALIVE, BroodMother.Nest.DEAD})
            tag.put(nest == BroodMother.Nest.ALIVE ? "Alive" : "Dead", new LongArrayTag(all.entrySet().stream().filter(e -> e.getValue() == nest).mapToLong(e -> e.getKey().asLong()).toArray()));
        return tag;
    }
}
