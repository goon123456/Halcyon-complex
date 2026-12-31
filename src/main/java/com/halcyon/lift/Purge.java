package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.facility.Klaxons;
import com.halcyon.facility.Ruin;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The week is over while people are still below. The alarm goes and the clock runs for half an hour of the real world. Whoever is not up by then
 * has the walls come in on them from all sides. After that the lift leads to another layout. Only what is below goes: nothing above ground changes.
 * Those who were away the while are brought up unharmed when they come back, by {@link Lifts}.
 */
public final class Purge {
    public static final ResourceKey<DamageType> CRUSHED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("annex_crushed"));
    /** How long there is to get out: thirty minutes. */
    public static final long WARNING = 30 * 60_000L;
    /** The walls take this many ticks to meet, from this far away. */
    private static final int CLOSING = 160, FAR = 5;
    /** Once they have reached someone: how long it takes, and when they push. The last push is the end of it. */
    public static final int PRESS = 104;
    public static final int[] PUSHES = {22, 42, 60, 84};

    private final Lifts.Shaft shaft;
    /** When the walls come, by {@link Lifts#now()}. 0 when it is not going on. */
    private long ends;
    /** Ticks since they began to. */
    private int closing = -1;
    private int quake;

    Purge(Lifts.Shaft shaft) {
        this.shaft = shaft;
    }

    public boolean running() { return ends != 0; }

    /** The time is up. */
    boolean closing() { return closing >= 0; }

    /** Seconds left of the warning, 0 when there is none or the walls are coming. */
    public int seconds() { return ends == 0 || closing >= 0 ? 0 : (int) Math.max(0, (ends - Lifts.now()) / 1000); }

    private List<ServerPlayer> below(MinecraftServer server) {
        return shaft.under(server, p -> p.isAlive() && !p.isSpectator() && Ruin.under(p, shaft.id, shaft.epoch));
    }

    /** For commands: the walls come in so many seconds. */
    public void hurry(int seconds) {
        if (ends != 0 && closing < 0) ends = Lifts.now() + seconds * 1000L;
    }

    void tick(MinecraftServer server, Lifts lifts) {
        if (!shaft.built || shaft.melt.running()) {
            ends = 0;
            closing = -1;
            return;
        }
        long now = Lifts.now();
        if (ends == 0) {
            if (Lifts.week(now) == Lifts.week(shaft.born) || server.getTickCount() % 20 != 0) return;
            if (below(server).isEmpty()) return; // nobody to warn: the next ride down finds the new one
            ends = now + WARNING;
            lifts.setDirty();
            Halcyon.LOGGER.info("The week is over under lift {}: {} minutes to get out", shaft.id, WARNING / 60_000);
        }
        List<ServerPlayer> below = below(server);
        if (closing < 0) {
            if (below.isEmpty() && shaft.phase == Lifts.Phase.IDLE) { // all of them are out
                over(server, lifts);
                return;
            }
            int left = (int) Math.max(0, (ends - now) / 50);
            if (server.getTickCount() % 20 == 0) for (ServerPlayer player : below) PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.COUNT, left));
            // the klaxons lead them out: for a minute at first, then half a minute in every three, and without a break for the last five
            int gone = (int) (WARNING / 50) - left;
            if (left < 6000 || gone < 1200 || gone % 3600 < 600) Klaxons.ring(server, shaft.id, shaft.epoch, 2, left < 1200);
            if (--quake <= 0) { // it stirs more often as the time runs out
                float how = 1 - Math.min(1, left / (float) (WARNING / 50));
                quake = (int) (900 - 700 * how) + server.overworld().random.nextInt(200);
                for (ServerPlayer player : below) {
                    PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.QUAKE, (int) (20 + 50 * how)));
                    player.playNotifySound(ModSounds.ANNEX_RUMBLE.get(), SoundSource.AMBIENT, 0.5f + 0.5f * how, 0.8f + 0.2f * how);
                }
            }
            if (now >= ends) closing = 0;
            return;
        }
        // the walls: a ring round each of them that gets smaller, and then there is no room left
        BlockState wall = ModBlocks.CONCRETE.get().defaultBlockState();
        if (closing < 20 && shaft.phase == Lifts.Phase.IDLE && shaft.below() && shaft.end(server, shaft.at) instanceof Lift car
                && (Lifts.players(car).stream().anyMatch(p -> p.isAlive() && !p.isSpectator()) || Parting.anyoneNear(car))) lifts.send(server, shaft, Lifts.TOP); // it does not wait to be told
        boolean leaving = shaft.phase != Lifts.Phase.IDLE;
        for (ServerPlayer player : below) {
            if (leaving && inCar(server, player) || Parting.has(player)) continue; // the doors shut in time
            if (closing % 10 == 0) {
                PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.QUAKE, 60 + 40 * closing / CLOSING));
                player.playNotifySound(ModSounds.ANNEX_QUAKE.get(), SoundSource.AMBIENT, 1.1f, 0.6f);
            }
            int far = FAR - closing * FAR / CLOSING;
            if (closing % (CLOSING / FAR) == 0 && far >= 1) ring((ServerLevel) player.level(), player.blockPosition(), far, wall);
            if (closing >= CLOSING) press(player, closing - CLOSING, wall);
        }
        if (++closing > CLOSING + PRESS + 20 && shaft.phase == Lifts.Phase.IDLE) over(server, lifts);
    }

    /** They are held where they stand, and with each push there is less of them. Everyone near hears it. */
    private static void press(ServerPlayer player, int t, BlockState wall) {
        ServerLevel level = (ServerLevel) player.level();
        if (t == 0) {
            player.stopRiding();
            PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.PRESS, PRESS));
            level.playSound(null, player.blockPosition(), ModSounds.ANNEX_RUMBLE.get(), SoundSource.BLOCKS, 1.4f, 0.6f);
        }
        player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
        player.hurtMarked = true;
        for (int i = 0; i < PUSHES.length; i++) if (t == PUSHES[i]) {
            boolean last = i == PUSHES.length - 1;
            level.playSound(null, player.blockPosition(), last ? ModSounds.GORE_CRUNCH.get() : ModSounds.ENDING_BONES.get(), SoundSource.PLAYERS, 1.5f, 1 - 0.07f * i);
            level.playSound(null, player.blockPosition(), ModSounds.ANNEX_QUAKE.get(), SoundSource.BLOCKS, 0.9f, 0.5f + 0.05f * i);
            if (!last) level.playSound(null, player.blockPosition(), ModSounds.ENDING_SCREAM.get(), SoundSource.PLAYERS, 1.3f - 0.25f * i, 1 - 0.1f * i);
            else level.playSound(null, player.blockPosition(), ModSounds.ENDING_SQUELCH.get(), SoundSource.PLAYERS, 1.5f, 0.8f);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    player.getX(), player.getY() + 0.9, player.getZ(), last ? 90 : 24, 0.25, 0.5, 0.25, 0.1);
            if (!last && player.getHealth() > 2) player.setHealth(Math.max(1, player.getHealth() - player.getMaxHealth() * 0.3f));
        }
        if (t == PUSHES[PUSHES.length - 1] + 6) {
            ring(level, player.blockPosition(), 0, wall);
            player.hurt(new DamageSource(level.registryAccess().holderOrThrow(CRUSHED)), Float.MAX_VALUE);
        }
    }

    /** A square of wall round a place, three high, wherever there is room for it. */
    private static void ring(ServerLevel level, BlockPos middle, int far, BlockState wall) {
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != far) continue;
            for (int y = 0; y < 3; y++) {
                BlockPos at = middle.offset(x, y, z);
                if (level.isLoaded(at) && level.getBlockState(at).getCollisionShape(level, at).isEmpty()) level.setBlock(at, wall, Block.UPDATE_CLIENTS);
            }
        }
    }

    private boolean inCar(MinecraftServer server, ServerPlayer player) {
        Lift car = shaft.end(server, shaft.left);
        return car != null && car.level() == player.level() && car.inside().intersects(player.getBoundingBox());
    }

    private void over(MinecraftServer server, Lifts lifts) {
        ends = 0;
        closing = -1;
        shaft.epoch++;
        shaft.built = false;
        shaft.at = shaft.to = shaft.left = Lifts.TOP;
        shaft.deepest = -1;
        shaft.dents.clear();
        lifts.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.OVER, 0));
        Halcyon.LOGGER.info("Lift {} leads to a new layout, number {}: the week is over", shaft.id, shaft.epoch);
    }

    void load(CompoundTag tag) {
        ends = tag.getLong("PurgeEnds");
    }

    void save(CompoundTag tag) {
        if (ends != 0) tag.putLong("PurgeEnds", closing >= 0 ? Lifts.now() : ends);
    }
}
