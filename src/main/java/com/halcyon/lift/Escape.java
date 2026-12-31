package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.infection.Fits;
import com.halcyon.infection.Infection;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Those who came up while the Annex went. Once it is gone and they stand under the open sky, all of them together have a last scene: the sun comes
 * up, nothing is to be heard, and then one of them coughs. client/Daylight.java has the pictures; nothing can touch them while they see it.
 * Whoever had it in them for certain does not get this far: {@link Turning}.
 */
public final class Escape {
    /** How long the scene is, and when the one who coughs does. */
    public static final int FREE = 186, COUGH = 116;
    /** Whoever never goes outside sees it all the same. */
    private static final int LONGEST = 20 * 60 * 2;
    /** And this long the others wait for somebody who is still in there. */
    private static final int WAITS = 20 * 15;
    private static final String KEY = "halcyon:escaped";
    private static final Map<UUID, Integer> WATCHING = new HashMap<>();
    /** Whose cough it is. */
    private static final Set<UUID> COUGHS = new HashSet<>();

    private Escape() {}

    static void remember(ServerPlayer player, int lift) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Lift", lift);
        player.getPersistentData().put(KEY, tag);
    }

    static void forget(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
    }

    /** They come out as the sun rises, whatever time it was. */
    static void morning(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long day = Math.floorMod(level.getDayTime(), 24000L);
        if (level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) level.setDayTime(level.getDayTime() - day + (day < 23100 ? 23300 : day < 23600 ? day : 47300));
        if (level.isRaining() && level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) level.setWeatherParameters(12000, 0, false, false);
    }

    /** The one who coughs has more of it in them than anybody else, and if nobody has any it is somebody. */
    public static void begin(List<ServerPlayer> all) {
        if (all.isEmpty()) return;
        ServerPlayer ill = all.stream().max(Comparator.comparingDouble(Infection::get)).orElseThrow();
        if (Infection.get(ill) <= 0) ill = all.get(ill.getRandom().nextInt(all.size()));
        COUGHS.add(ill.getUUID());
        for (ServerPlayer player : all) {
            forget(player);
            Fits.stop(player);
            WATCHING.put(player.getUUID(), FREE);
            PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.FREE, ill.getId()));
        }
        Halcyon.LOGGER.info("ESCAPED {}, and {} coughs", all.stream().map(ServerPlayer::getScoreboardName).toList(), ill.getScoreboardName());
    }

    /** For {@link Turning}: this one is about to die. */
    static void turn(ServerPlayer player, float yaw) {
        forget(player);
        Fits.stop(player);
        WATCHING.put(player.getUUID(), Turning.LASTS + 40);
        PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.CARRIER, Math.floorMod(Math.round(yaw), 360)));
    }

    static void stop(ServerPlayer player) { WATCHING.remove(player.getUUID()); }

    public static boolean watching(ServerPlayer player) {
        return WATCHING.containsKey(player.getUUID()) || Rush.has(player);
    }

    /** Whether that is what they are doing just now. */
    public static boolean coughs(ServerPlayer player) {
        return COUGHS.contains(player.getUUID()) && WATCHING.getOrDefault(player.getUUID(), FREE) <= FREE - COUGH;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Integer left = WATCHING.get(player.getUUID());
        if (left != null) {
            if (left <= 1 || !player.isAlive()) {
                WATCHING.remove(player.getUUID());
                COUGHS.remove(player.getUUID());
            } else {
                WATCHING.put(player.getUUID(), left - 1);
                if (left - 1 == FREE - COUGH && coughs(player)) Fits.begin(player, Fits.Fit.COUGH);
            }
            return;
        }
        if (!player.getPersistentData().contains(KEY)) return;
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        Meltdown melt = Lifts.get(player.server).melt(tag.getInt("Lift"));
        if (!player.isAlive() || melt == null || Lift.below(player.level())) {
            forget(player);
            return;
        }
        if (melt.running()) return;
        int waited = tag.getInt("Waited") + 1;
        tag.putInt("Waited", waited);
        boolean out = player.level().canSeeSky(BlockPos.containing(player.getEyePosition())) && player.onGround() && !player.isPassenger();
        tag.putInt("Sky", out ? tag.getInt("Sky") + 1 : 0);
        if (!ready(player)) return;
        int ready = tag.getInt("Ready") + 1;
        tag.putInt("Ready", ready);
        List<ServerPlayer> all = player.server.getPlayerList().getPlayers().stream().filter(p -> p.isAlive() && p.getPersistentData().contains(KEY) && p.getPersistentData().getCompound(KEY).getInt("Lift") == tag.getInt("Lift")).toList();
        if (ready > WAITS || all.stream().allMatch(Escape::ready)) begin(all.stream().filter(Escape::ready).toList());
    }

    /** Under the sky for a moment, or it has been too long. */
    private static boolean ready(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        return tag.getInt("Sky") >= 12 || tag.getInt("Waited") > LONGEST && player.onGround();
    }

    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && watching(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        WATCHING.remove(event.getEntity().getUUID());
        COUGHS.remove(event.getEntity().getUUID());
    }
}
