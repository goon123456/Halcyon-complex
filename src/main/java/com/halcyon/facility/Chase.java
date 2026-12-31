package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** For commands: sends every kind of creature from room to room of a site, the way it goes after somebody, and writes down who got stuck where. */
final class Chase {
    private static final String[][] LEGS = {
            {"foyer", "offices"}, {"offices", "lockers"}, {"lift hall", "ward"}, {"ward", "records"}, {"security", "loading bay"}, {"records", "foyer"}, {"loading bay", "lift hall"},
            {"foyer", "canteen"}, {"canteen", "lab"}, {"bunks", "director"}, {"director", "bay gallery"}, {"control room", "meeting"}, {"gate", "security"}, {"truck yard", "offices"}};
    private static final List<Supplier<? extends EntityType<? extends Mob>>> KINDS = List.of(ModEntities.INKHOUND, ModEntities.SEEPER, ModEntities.MOTH, ModEntities.ECHO, ModEntities.VIPER, ModEntities.ROSEMAW, ModEntities.NOCTURNAL,
            ModEntities.REEF, ModEntities.GUISE, ModEntities.ANACONDA, ModEntities.GULLET, ModEntities.GLUTTON, ModEntities.OUTGROWTH, ModEntities.LIKENESS, ModEntities.FROST, ModEntities.WEAVER, ModEntities.WEAVERLING, ModEntities.BROOD_MOTHER, ModEntities.CAST, ModEntities.CALLUS, ModEntities.CUD, ModEntities.CRAWLER, ModEntities.SURGEON);
    private static final int LIMIT = 700;

    private static final class Runner {
        final Mob mob;
        Vec3 last;
        int stuck, longest, now, took;
        Vec3 where = Vec3.ZERO;

        Runner(Mob mob) { this.mob = mob; last = mob.position(); }
    }

    private final ServerLevel level;
    private final Site site;
    private final List<Runner> running = new ArrayList<>();
    private int leg = -1, ticks, sent, arrived, stuck;

    private Chase(ServerLevel level, Site site) {
        this.level = level;
        this.site = site;
    }

    static int start(ServerPlayer player, Site site) {
        NeoForge.EVENT_BUS.register(new Chase(player.serverLevel(), site));
        return 1;
    }

    private Vec3 at(String room) {
        int[] p = Surface.PLACES.get(room);
        return Vec3.atBottomCenterOf(site.corner().offset(p[0], p[1], p[2]));
    }

    @net.neoforged.bus.api.SubscribeEvent
    public void onTick(ServerTickEvent.Post event) {
        if (running.isEmpty()) {
            if (++leg >= LEGS.length) {
                Halcyon.LOGGER.info("CHASE done: {} of {} arrived, {} ticks stuck", arrived, sent, stuck);
                NeoForge.EVENT_BUS.unregister(this);
                return;
            }
            ticks = 0;
            var board = level.getScoreboard();
            PlayerTeam team = board.getPlayerTeam("chase") == null ? board.addPlayerTeam("chase") : board.getPlayerTeam("chase");
            team.setCollisionRule(Team.CollisionRule.NEVER);
            Vec3 from = at(LEGS[leg][0]);
            for (var kind : KINDS) {
                Mob mob = kind.get().create(level);
                if (mob == null) continue;
                if (mob instanceof com.halcyon.entity.BroodMother || mob instanceof com.halcyon.entity.Cast) { // awake, and with nowhere to go back to
                    var tag = new net.minecraft.nbt.CompoundTag();
                    tag.putString("Pose", "ROAM");
                    mob.readAdditionalSaveData(tag);
                }
                mob.moveTo(from.x, from.y, from.z, 0, 0);
                mob.goalSelector.removeAllGoals(g -> true);
                mob.targetSelector.removeAllGoals(g -> true);
                if (mob instanceof com.halcyon.entity.Weaver weaver) weaver.stayDown();
                level.addFreshEntity(mob);
                board.addPlayerToTeam(mob.getScoreboardName(), team);
                running.add(new Runner(mob));
                sent++;
            }
            return;
        }
        ticks++;
        Vec3 to = at(LEGS[leg][1]);
        running.removeIf(r -> {
            boolean there = r.mob.position().distanceTo(to) < 2.5;
            if (!there && ticks < LIMIT && r.mob.isAlive()) {
                double pace = Pursuit.pace(r.mob, 6.5);
                if (ticks % 6 == 1 || r.mob.getNavigation().isDone()) r.mob.getNavigation().moveTo(to.x, to.y, to.z, pace);
                if (ticks % 10 == 0) {
                    if (r.mob.position().distanceTo(r.last) < 0.5) {
                        r.stuck += 10;
                        r.now += 10;
                        if (r.now > r.longest) { r.longest = r.now; r.where = r.mob.position(); }
                    } else r.now = 0;
                    r.last = r.mob.position();
                }
                return false;
            }
            BlockPos where = BlockPos.containing(r.where).subtract(site.corner());
            String name = EntityType.getKey(r.mob.getType()).getPath();
            if (there) arrived++;
            stuck += r.stuck;
            if (!there || r.longest >= 30) Halcyon.LOGGER.info("CHASE {} to {}: {} {} after {}, stuck {}, longest {} at {} in {}", LEGS[leg][0], LEGS[leg][1], name, there ? "arrived" : "DID NOT ARRIVE", ticks, r.stuck, r.longest, where.toShortString(),
                    level.getBlockState(BlockPos.containing(r.where)).getBlock());
            r.mob.discard();
            return true;
        });
    }
}
