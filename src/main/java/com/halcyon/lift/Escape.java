package com.halcyon.lift;

import com.halcyon.infection.Fits;
import com.halcyon.infection.Infection;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Those who came up while the Annex went. Their last scene waits until it is gone and they stand under the open sky. Whoever has any of the
 * lacquer in their blood by then has carried it out. client/Daylight.java has the pictures; nothing can touch them while they see it.
 */
public final class Escape {
    /** The two scenes, in ticks, the same as in client/Daylight.java. */
    public static final int FREE = 240, CARRIER = 380;
    /** Whoever never goes outside sees it all the same. */
    private static final int LONGEST = 20 * 60 * 2;
    private static final String KEY = "halcyon:escaped";
    private static final Map<UUID, Integer> WATCHING = new HashMap<>();

    private Escape() {}

    static void remember(ServerPlayer player, int lift) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Lift", lift);
        player.getPersistentData().put(KEY, tag);
    }

    static void forget(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
    }

    /** They come out into daylight, whatever time it was. */
    static void morning(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long day = level.getDayTime() % 24000;
        if (day > 11500 && day < 23500 && level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) level.setDayTime(level.getDayTime() - day + 24500);
        if (level.isRaining() && level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) level.setWeatherParameters(12000, 0, false, false);
    }

    public static void begin(ServerPlayer player, boolean infected) {
        forget(player);
        Fits.stop(player);
        WATCHING.put(player.getUUID(), infected ? CARRIER : FREE);
        PacketDistributor.sendToPlayer(player, new AnnexEndPayload(infected ? Step.CARRIER : Step.FREE, 0));
    }

    public static boolean watching(ServerPlayer player) {
        return WATCHING.containsKey(player.getUUID());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Integer left = WATCHING.get(player.getUUID());
        if (left != null) {
            if (left <= 1 || !player.isAlive()) WATCHING.remove(player.getUUID());
            else WATCHING.put(player.getUUID(), left - 1);
            return;
        }
        if (!player.getPersistentData().contains(KEY)) return;
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        Meltdown melt = Lifts.get(player.server).melt(tag.getInt("Lift"));
        if (!player.isAlive() || melt == null || player.level().dimension() == Lift.ANNEX) {
            forget(player);
            return;
        }
        if (melt.running()) return;
        int waited = tag.getInt("Waited") + 1;
        tag.putInt("Waited", waited);
        boolean out = player.level().canSeeSky(BlockPos.containing(player.getEyePosition())) && player.onGround() && !player.isPassenger();
        int sky = out ? tag.getInt("Sky") + 1 : 0;
        tag.putInt("Sky", sky);
        if (sky >= 12 || waited > LONGEST && player.onGround()) begin(player, Infection.get(player) > 0);
    }

    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && watching(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        WATCHING.remove(event.getEntity().getUUID());
    }
}
