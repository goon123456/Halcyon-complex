package com.halcyon.infection;

import com.halcyon.deco.DripStand;
import com.halcyon.entity.Bound;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Who has which stand's needle in their arm. It only reaches so far, and whoever walks away tears it out. */
public final class Drip {
    public static final long NONE = Long.MIN_VALUE;
    /** How far the line goes, in blocks, and how near somebody has to be for it to be put in. */
    private static final double LINE = 5, NEAR = 4;
    /** How long one of the three parts of a bag lasts. */
    private static final int PART = 20 * 50;
    private static final String RUN = "HalcyonDrip";

    private Drip() {}

    /** The lower block of the stand they are on, or null. */
    @Nullable
    public static BlockPos of(Player who) {
        long at = who.getData(ModAttachments.DRIP);
        return at == NONE ? null : BlockPos.of(at);
    }

    /** Somebody's hand on the stand: the needle goes into whoever lies there, or else into themselves. If it is in somebody already, out it comes. */
    public static void use(ServerPlayer by, BlockPos stand, int left) {
        Vec3 from = Vec3.atBottomCenterOf(stand);
        List<ServerPlayer> all = by.serverLevel().players();
        ServerPlayer on = all.stream().filter(p -> stand.equals(of(p))).findFirst().orElse(null);
        if (on != null) {
            out(on, false);
            return;
        }
        ServerPlayer to = all.stream().filter(p -> p != by && p.isAlive() && Bound.of(p) instanceof Bound b && b.lying() && p.distanceToSqr(from) < NEAR * NEAR).min(Comparator.comparingDouble(p -> p.distanceToSqr(from))).orElse(by);
        if (of(to) != null) out(to, false);
        to.setData(ModAttachments.DRIP, stand.asLong());
        to.level().playSound(null, to.getX(), to.getY() + 0.8, to.getZ(), ModSounds.CURE_STAB.get(), SoundSource.PLAYERS, 0.5f, 1.25f);
        if (left > 0) Numb.Dose.DRIP.give(to);
    }

    private static void out(ServerPlayer who, boolean torn) {
        who.setData(ModAttachments.DRIP, NONE);
        who.level().playSound(null, who.getX(), who.getY() + 0.8, who.getZ(), ModSounds.CURE_PULL.get(), SoundSource.PLAYERS, torn ? 0.9f : 0.6f, torn ? 0.85f : 1.1f);
        if (torn) com.halcyon.blood.Blood.burst(who.serverLevel(), who.position().add(0, 0.9, 0), new Vec3(0, 0.1, 0), 3, com.halcyon.blood.Blood.Kind.RED);
    }

    public static void onTick(ServerTickEvent.Post event) {
        for (ServerPlayer who : event.getServer().getPlayerList().getPlayers()) {
            BlockPos at = of(who);
            if (at == null) continue;
            if (!who.isAlive() || who.isSpectator()) {
                who.setData(ModAttachments.DRIP, NONE);
                continue;
            }
            BlockState state = who.serverLevel().isLoaded(at) ? who.serverLevel().getBlockState(at) : null;
            if (state == null || !(state.getBlock() instanceof DripStand stand) || who.distanceToSqr(Vec3.atBottomCenterOf(at)) > LINE * LINE) {
                out(who, true);
                continue;
            }
            int left = state.getValue(DripStand.BAG);
            if (left == 0) continue;
            int run = who.getPersistentData().getInt(RUN) + 1;
            if (run % 20 == 0) Numb.Dose.DRIP.give(who);
            if (run % 40 == 0) who.level().playSound(null, at.getX() + 0.5, at.getY() + 1.4, at.getZ() + 0.5, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.35f, 1.5f);
            if (run >= PART) {
                run = 0;
                stand.fill(who.serverLevel(), at, left - 1);
            }
            who.getPersistentData().putInt(RUN, run);
        }
    }
}
