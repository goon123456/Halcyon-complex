package com.halcyon.facility;

import com.halcyon.Halcyon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** For commands: every kind of creature is let loose on somebody in the building above ground, who then walks out of it, by the front and by the side, and hits them from there. Writes down whoever comes out. */
final class Hold {
    private static final int IN = 300, EACH = 300;
    private static final int[][] STAND = {{60, 0, 50}, {60, 0, 35}, {23, 0, 64}, {98, 0, 80}};

    private final ServerPlayer player;
    private final Site site;
    private final List<Mob> mobs = new ArrayList<>();
    private int ticks, out, after, held;
    private double near = 1000;
    private final java.util.Set<String> who = new java.util.TreeSet<>();

    private Hold(ServerPlayer player, Site site) {
        this.player = player;
        this.site = site;
    }

    static int start(ServerPlayer player, Site site) {
        ServerLevel level = player.serverLevel();
        Hold hold = new Hold(player, site);
        for (int[] door : new int[][] {{59, 39}, {60, 39}, {61, 39}, {27, 64}, {93, 64}}) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(site.corner().offset(door[0], y, door[1]), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()); // nothing but itself keeps them in
        for (var kind : Chase.KINDS) {
            Mob mob = kind.get().create(level);
            if (mob == null) continue;
            Vec3 at = Vec3.atBottomCenterOf(site.corner().offset(54 + hold.mobs.size() % 7 * 2, 0, 48 + hold.mobs.size() / 7 % 2 * 2));
            mob.moveTo(at.x, at.y, at.z, 0, 0);
            level.addFreshEntity(mob);
            hold.mobs.add(mob);
        }
        NeoForge.EVENT_BUS.register(hold);
        return 1;
    }

    @net.neoforged.bus.api.SubscribeEvent
    public void onTick(ServerTickEvent.Post event) {
        int part = ticks < IN ? 0 : 1 + (ticks - IN) / EACH, since = ticks < IN ? ticks : (ticks - IN) % EACH;
        ticks++;
        if (part >= STAND.length) {
            Halcyon.LOGGER.info("HOLD done: {} kinds, {} left alive", mobs.size(), mobs.stream().filter(Mob::isAlive).count());
            mobs.forEach(Mob::discard);
            NeoForge.EVENT_BUS.unregister(this);
            return;
        }
        Vec3 to = Vec3.atBottomCenterOf(site.corner().offset(STAND[part][0], STAND[part][1], STAND[part][2]));
        if (since == 0 || part > 0 && since < 20 && player.position().distanceToSqr(to) > 4) { // whoever has hold of them lets go first
            if (part > 0) mobs.forEach(m -> m.setTarget(null));
            if (!player.isPassenger()) player.teleportTo(player.serverLevel(), to.x, to.y, to.z, part == 2 ? -90 : part == 3 ? 90 : 0, 0);
        }
        player.setHealth(player.getMaxHealth());
        com.halcyon.infection.Infection.set(player, 0);
        for (Mob mob : mobs) {
            if (!mob.isAlive()) continue;
            BlockPos at = mob.blockPosition().subtract(site.corner());
            boolean in = at.getX() >= 26 && at.getX() <= 94 && at.getZ() >= 45 && at.getZ() <= 93 || at.getX() >= 53 && at.getX() <= 67 && at.getZ() >= 39 && at.getZ() <= 45;
            if (!in && out++ % 40 == 0) Halcyon.LOGGER.info("HOLD {} IS OUT at {}", EntityType.getKey(mob.getType()).getPath(), at.toShortString());
            if (part == 0) continue;
            near = Math.min(near, mob.distanceTo(player));
            if (since > 40 && mob.getTarget() == player) {
                after++;
                who.add(EntityType.getKey(mob.getType()).getPath());
            }
            if (since % 30 == 20) mob.hurt(player.damageSources().playerAttack(player), 1);
        }
        if (part > 0 && since > 40 && player.isPassenger()) held++;
        if (since == (part == 0 ? IN : EACH) - 1) Halcyon.LOGGER.info("HOLD part {}: out for {} ticks, after them for {}, held for {}, nearest {}, hunting {}, they are {} from where they should be, after them were {}", part, out, after, held, Math.round(near), mobs.stream().filter(m -> m.getTarget() == player).count(), Math.round(Math.sqrt(player.position().distanceToSqr(to))), who);
    }
}
