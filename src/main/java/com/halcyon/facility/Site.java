package com.halcyon.facility;

import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;

/** A facility above ground, by the number of its lift: the yard, the building, and what goes about in them. */
record Site(ServerLevel level, int id, BlockPos corner) implements Annex.Zone {
    /** A height no site is asked about: a place there counts by where it is on the map alone. */
    static final int ANY = Integer.MIN_VALUE;

    /** Which way they are likely to come from, and what kind of place it is. */
    private static final Object[][] FROM = {
            {"yard", 20, 0, 40}, {"yard", 104, 0, 40}, {"yard", 30, 0, 20}, {"yard", 90, 0, 14}, {"yard", 112, 0, 82}, {"yard", 40, 0, 101}, {"yard", 80, 0, 101}, {"yard", 24, 0, 74}, {"yard", 60, 0, 100},
            {"rooms", 37, 0, 52}, {"rooms", 82, 0, 53}, {"rooms", 32, 0, 64}, {"rooms", 88, 0, 64}, {"rooms", 46, 0, 89}, {"rooms", 90, 0, 74}, {"rooms", 38, 7, 64}, {"rooms", 86, 7, 64}, {"rooms", 38, 7, 86}, {"rooms", 78, 7, 56}, {"rooms", 47, 7, 72},
            {"deep", 52, 0, 64}, {"deep", 68, 0, 64}, {"deep", 58, 0, 70}, {"deep", 60, 7, 70}, {"deep", 60, 7, 78}, {"deep", 80, 0, 73}};
    private static final List<Supplier<? extends EntityType<? extends Mob>>> DAY = List.of(ModEntities.INKHOUND, ModEntities.GUISE), NIGHT = List.of(ModEntities.ECHO, ModEntities.ECHO, ModEntities.INKHOUND, ModEntities.NOCTURNAL),
            ROOMS = List.of(ModEntities.ROSEMAW, ModEntities.VIPER, ModEntities.GUISE, ModEntities.MOTH), DEEP = List.of(ModEntities.NOCTURNAL, ModEntities.INKHOUND, ModEntities.MOTH, ModEntities.REEF);

    Surface.Plan plan() { return Surface.plan(level.getSeed(), corner); }

    boolean holds(BlockPos at) {
        int x = at.getX() - corner.getX(), y = at.getY() - corner.getY(), z = at.getZ() - corner.getZ();
        return x > -16 && x < Surface.W + 16 && z > -16 && z < Surface.D + 16 && (at.getY() == ANY || y > -10 && y < 70);
    }

    /** Whether something there is part of what was built, and not something that grows on it or that people put there. */
    boolean made(BlockPos at, net.minecraft.world.level.block.state.BlockState state) {
        net.minecraft.world.level.block.state.BlockState drawn = plan().canvas().at(at.getX() - corner.getX(), at.getY() - corner.getY(), at.getZ() - corner.getZ());
        return drawn != null && !drawn.isAir() && !drawn.canBeReplaced() && drawn.getBlock() == state.getBlock();
    }

    @Override public String key() { return "site/" + id; }
    @Override public int slot() { return 0; }
    @Override public int needed() { return Surface.FUSES; }
    @Override public List<BlockPos> lamps() { return plan().lamps().stream().map(corner::offset).toList(); }
    @Override public List<BlockPos> lamps(ChunkPos chunk) { return lamps().stream().filter(at -> at.getX() >> 4 == chunk.x && at.getZ() >> 4 == chunk.z).toList(); }

    @Override public int atOnce() { return level.isNight() ? 4 : 3; }

    @Override public List<Residents.Spot> spots() {
        List<Residents.Spot> all = new ArrayList<>();
        for (Object[] f : FROM) all.add(new Residents.Spot(corner.offset((int) f[1], (int) f[2], (int) f[3]), (String) f[0]));
        return all;
    }

    @Override public boolean safe(BlockPos at) { return false; }

    @Override public EntityType<? extends Mob> kind(Residents.Spot spot) {
        List<Supplier<? extends EntityType<? extends Mob>>> all = switch (spot.room()) { case "rooms" -> ROOMS; case "deep" -> DEEP; default -> level.isDay() ? DAY : NIGHT; };
        return all.get(level.random.nextInt(all.size())).get();
    }
}
