package com.halcyon.facility;

import com.halcyon.Halcyon;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockState;

/** For trying it out: goes at every door and all of the generator house of a site, in each way a block can be lost, and says what came loose. All of it is put back. */
final class Tamper {
    private interface Way { void at(ServerLevel level, BlockPos pos, BlockState state); }

    private Tamper() {}

    static int start(ServerPlayer player, Site site) {
        ServerLevel level = player.serverLevel();
        List<BlockPos> all = new ArrayList<>();
        int doors = 0;
        for (BlockPos p : BlockPos.betweenClosed(0, 0, 0, Surface.W - 1, 40, Surface.D - 1)) {
            BlockPos at = site.corner().offset(p);
            BlockState state = level.getBlockState(at);
            boolean door = state.getBlock() instanceof com.halcyon.deco.SlidingDoor || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock;
            if (door) doors++;
            if (door || p.getX() >= 4 && p.getX() <= 20 && p.getY() <= 6 && p.getZ() >= 49 && p.getZ() <= 63 && state.getBlock().getDescriptionId().startsWith("block.halcyon.")) all.add(at);
        }
        Map<String, Way> ways = new java.util.LinkedHashMap<>();
        ways.put("dug", (l, at, s) -> {
            player.teleportTo(at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5);
            player.gameMode.destroyBlock(at);
        });
        ways.put("shot", (l, at, s) -> l.destroyBlock(at, false, player));
        ways.put("taken", (l, at, s) -> l.removeBlock(at, false));
        ways.put("blown", (l, at, s) -> s.onExplosionHit(l, at, new Explosion(l, null, at.getX(), at.getY(), at.getZ(), 4, false, Explosion.BlockInteraction.DESTROY), (stack, pos) -> {}));
        ways.put("broken down", (l, at, s) -> {
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(l);
            if (net.neoforged.neoforge.common.CommonHooks.canEntityDestroy(l, at, zombie)) l.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        });
        ways.put("drilled", (l, at, s) -> { if (s.getDestroySpeed(l, at) != -1) l.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2); });
        long loose = all.stream().filter(at -> !com.halcyon.lift.Lifts.get(player.server).around(level, at) && !site.keeps(Surface.plan(level.getSeed() + 1, site.corner()), at, level.getBlockState(at))).count();
        long unknown = all.stream().filter(at -> !(Site.standing(level, at) instanceof Site s && s.corner().equals(site.corner()))).count();
        Halcyon.LOGGER.info("CHECK tamper with another seed: {} of {} loose. Not in the world's own record: {}", loose, all.size(), unknown);
        for (var way : ways.entrySet()) {
            Map<String, Integer> lost = new TreeMap<>();
            List<BlockState> was = all.stream().map(level::getBlockState).toList();
            List<net.minecraft.nbt.CompoundTag> kept = all.stream().map(at -> level.getBlockEntity(at) == null ? null : level.getBlockEntity(at).saveWithFullMetadata(level.registryAccess())).toList();
            for (int i = 0; i < all.size(); i++) {
                BlockPos at = all.get(i);
                if (level.getBlockState(at).getBlock() != was.get(i).getBlock()) continue; // went with another
                way.getValue().at(level, at, was.get(i));
            }
            for (int i = 0; i < all.size(); i++) if (level.getBlockState(all.get(i)).getBlock() != was.get(i).getBlock()) {
                lost.merge(was.get(i).getBlock().getDescriptionId(), 1, Integer::sum);
                level.setBlock(all.get(i), was.get(i), 2 | 16);
            }
            for (int i = 0; i < all.size(); i++) if (kept.get(i) != null && level.getBlockEntity(all.get(i)) != null) level.getBlockEntity(all.get(i)).loadWithComponents(kept.get(i), level.registryAccess());
            Halcyon.LOGGER.info("CHECK tamper {}: {} of {} blocks lost ({} of them doors stand there) {}", way.getKey(), lost.values().stream().mapToInt(i -> i).sum(), all.size(), doors, lost);
        }
        return 1;
    }
}
