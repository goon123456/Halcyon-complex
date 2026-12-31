package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lifts;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Above ground nothing of ours goes about but inside of the building. Whatever is in there stays in there, nothing in there goes after
 * somebody who is out of it, and what somebody carries out in their own body does not live long once it is out of that as well.
 */
public final class Indoors {
    /** Who stands in a yard, or anywhere else near a building that is not in it. */
    private static final Set<UUID> OUT = new HashSet<>();

    private Indoors() {}

    /** One building, by the corner of its yard: the porch, both floors, and the tower over the lift. Not its roof. */
    public record Walls(BlockPos corner) {
        public boolean holds(double x, double y, double z) {
            x -= corner.getX();
            y -= corner.getY();
            z -= corner.getZ();
            if (y < -12) return false;
            return x >= 27 && x < 94 && z >= 46 && z < 93 && y < 13 || x >= 55 && x < 66 && z >= 41 && z < 47 && y < 6 || x >= 51 && x < 70 && z >= 75 && z < 93 && y < 36;
        }

        public boolean holds(Vec3 at) { return holds(at.x, at.y, at.z); }
        public boolean holds(BlockPos at) { return holds(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); }
    }

    /** The building that somewhere is in, or null. */
    @Nullable
    public static Walls walls(Level level, Vec3 at) {
        if (!(level instanceof ServerLevel server) || ours(level)) return null;
        Walls[] found = new Walls[1];
        Lifts.get(server.getServer()).sites(level, (id, lift) -> {
            Walls walls = new Walls(lift.subtract(Surface.LIFT));
            if (walls.holds(at)) found[0] = walls;
        });
        return found[0];
    }

    /** The floors below, and wherever else the lift goes. */
    private static boolean ours(Level level) {
        return level.dimension().location().getNamespace().equals(Halcyon.MODID);
    }

    /** In the ordinary world, and not in one of the buildings. */
    public static boolean outside(Level level, Vec3 at) {
        return !ours(level) && walls(level, at) == null;
    }

    /** Near a building and not in it, where nothing comes after them. */
    public static boolean out(Player player) {
        return !player.level().isClientSide && OUT.contains(player.getUUID());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 4 != 0) return;
        Level level = player.level();
        if (!ours(level) && Annex.zone(level, player.blockPosition()) instanceof Site && walls(level, player.position()) == null) OUT.add(player.getUUID());
        else OUT.remove(player.getUUID());
    }

    public static void onStop(ServerStoppedEvent event) {
        OUT.clear();
    }

    /** Those that a world still has from when they went about everywhere. Whatever somebody put there on purpose stays. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob) || !(event.getLevel() instanceof ServerLevel level) || ours(level)) return;
        MobSpawnType how = mob.getSpawnType();
        if (mob.getType().getCategory() != MobCategory.MONSTER || !EntityType.getKey(mob.getType()).getNamespace().equals(Halcyon.MODID) || mob.hasCustomName()
                || how == MobSpawnType.SPAWN_EGG || how == MobSpawnType.COMMAND || how == MobSpawnType.BUCKET || how == MobSpawnType.DISPENSER) return;
        if (walls(level, mob.position()) == null) event.setCanceled(true);
    }

    /** What keeps one creature in. It has no say until the creature is in a building. */
    public static final class Leash {
        private final Mob mob;
        @Nullable private Walls walls;
        private Vec3 last = Vec3.ZERO;
        private int doom;

        public Leash(Mob mob) { this.mob = mob; }

        @Nullable public Walls walls() { return walls; }

        /** It came out of somebody. If that was out in the world, it has this many ticks. */
        public void born(int ticks) {
            if (outside(mob.level(), mob.position())) doom = ticks;
        }

        /** Every tick, on the server. */
        public void tick() {
            if (doom > 0 && --doom == 0) {
                mob.kill();
                return;
            }
            if (walls == null) {
                if ((mob.tickCount + mob.getId()) % 10 == 1 || mob.tickCount <= 1) walls = Indoors.walls(mob.level(), mob.position());
                if (walls != null) last = mob.position();
            } else if (walls.holds(mob.position())) last = mob.position();
            else if (mob.position().distanceToSqr(last) > 24 * 24) walls = null; // somebody took it somewhere
            else {
                mob.setPos(last);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.getNavigation().stop();
            }
        }

        /** As much of a step as does not take it out. */
        public Vec3 step(Vec3 by) {
            if (walls == null || !walls.holds(mob.position())) return by;
            Vec3 at = mob.position();
            if (walls.holds(at.x + by.x, at.y, at.z + by.z)) return by;
            boolean x = walls.holds(at.x + by.x, at.y, at.z), z = walls.holds(at.x, at.y, at.z + by.z);
            return new Vec3(x ? by.x : 0, by.y, z && !x ? by.z : 0);
        }
    }
}
