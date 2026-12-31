package com.halcyon.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Which Surgeon belongs to which operating table, saved with the level the table is in. */
final class Theatres extends SavedData {
    /** died: when, in game time, or 0 if it is still about. */
    record Entry(UUID who, BlockPos last, long died) {}

    private final Map<BlockPos, Entry> tables = new HashMap<>();

    static Theatres of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Theatres::new, Theatres::load), "halcyon_theatres");
    }

    @Nullable
    Entry at(BlockPos table) {
        return tables.get(table);
    }

    void put(BlockPos table, Entry entry) {
        tables.put(table.immutable(), entry);
        setDirty();
    }

    void moved(BlockPos table, UUID who, BlockPos to) {
        Entry e = tables.get(table);
        if (e != null && e.died == 0 && e.who.equals(who) && !e.last.equals(to)) put(table, new Entry(who, to, 0));
    }

    private static Theatres load(CompoundTag tag, HolderLookup.Provider registries) {
        Theatres t = new Theatres();
        for (Tag each : tag.getList("Tables", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) each;
            t.tables.put(BlockPos.of(c.getLong("At")), new Entry(c.getUUID("Who"), BlockPos.of(c.getLong("Last")), c.getLong("Died")));
        }
        return t;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        tables.forEach((at, e) -> {
            CompoundTag c = new CompoundTag();
            c.putLong("At", at.asLong());
            c.putUUID("Who", e.who);
            c.putLong("Last", e.last.asLong());
            c.putLong("Died", e.died);
            list.add(c);
        });
        tag.put("Tables", list);
        return tag;
    }
}
