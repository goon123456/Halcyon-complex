package com.halcyon.item;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lift;
import com.halcyon.network.RadioPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Who has a radio on, on which channel, and who holds the talk key. The game keeps this up to date, and the voice chat reads it on its own
 * thread (compat/RadioVoice.java). Nothing here needs the voice chat mod to be installed.
 */
public final class Radios {
    /** How far a radio that speaks is heard, by people and by creatures. */
    public static final float SPEAKER = 10;
    /** How poor the sound gets, from 0 for clear to this. */
    public static final int WORST = 3;
    private static final int EVERY = 10, ENOUGH = 3;

    public record Station(ServerPlayer player, int channel, ResourceKey<Level> level, int floor, Vec3 at) {}

    private static final Map<UUID, Station> STATIONS = new ConcurrentHashMap<>();
    private static final Set<UUID> TALKING = ConcurrentHashMap.newKeySet();
    /** Frames that came out of somebody's radio since it was last counted, and how poor the last of them was. */
    private static final Map<UUID, int[]> HEARD = new ConcurrentHashMap<>();

    private Radios() {}

    // ---- for the voice chat's thread

    /** Where somebody is sending from, or null when they are not. */
    public static Station sending(UUID player) {
        return TALKING.contains(player) ? STATIONS.get(player) : null;
    }

    public static Station station(UUID player) {
        return STATIONS.get(player);
    }

    /** Everyone who gets what is sent from there. */
    public static List<Station> receivers(Station from) {
        List<Station> all = new ArrayList<>();
        for (Station to : STATIONS.values()) if (to.channel == from.channel && !to.player.getUUID().equals(from.player.getUUID()) && poor(from, to) >= 0) all.add(to);
        return all;
    }

    /**
     * 0 for clear, up to WORST, and -1 for out of reach. The floors of the Annex reach each other, worse for every few floors between them,
     * and the world above, badly. Each floor is a world of its own, but they lie under each other, so how far it is across still counts.
     */
    public static int poor(Station from, Station to) {
        double range = Config.RADIO_RANGE.get();
        if (from.level.equals(to.level)) {
            double far = from.at.distanceTo(to.at) / range;
            return far > 1 ? -1 : far < 0.5 ? 0 : far < 0.7 ? 1 : far < 0.87 ? 2 : WORST;
        }
        if (from.floor < 0 && to.floor < 0) return -1;
        if (from.floor < 0 || to.floor < 0) return (from.floor < 0 ? from : to).level.equals(Level.OVERWORLD) ? 2 : -1;
        if (from.at.subtract(to.at).horizontalDistance() > range) return -1; // another Annex
        int between = Math.abs(from.floor - to.floor);
        return between == 1 ? 1 : between <= 4 ? 2 : WORST;
    }

    /** One frame of a voice came out of this radio. */
    public static void heard(UUID player, int poor) {
        HEARD.merge(player, new int[]{1, poor}, (a, b) -> new int[]{a[0] + 1, b[1]});
    }

    // ---- for the game's thread

    /** The talk key went down or up. */
    public static void onKey(RadioPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!payload.down()) {
            stop(player);
            return;
        }
        if (!player.isAlive() || player.isSpectator() || TALKING.contains(player.getUUID())) return;
        track(player);
        Station from = STATIONS.get(player.getUUID());
        if (from == null) return;
        TALKING.add(player.getUUID());
        click(player, ModSounds.RADIO_OPEN.get(), 0.25f);
        for (Station to : receivers(from)) click(to.player, ModSounds.RADIO_OPEN.get(), 0.35f);
    }

    private static void stop(ServerPlayer player) {
        if (!TALKING.remove(player.getUUID())) return;
        Station from = STATIONS.get(player.getUUID());
        if (from != null) for (Station to : receivers(from)) click(to.player, ModSounds.RADIO_CLOSE.get(), 0.4f);
    }

    private static void click(ServerPlayer at, SoundEvent sound, float volume) {
        at.level().playSound(null, at.getX(), at.getY() + 1, at.getZ(), sound, at.getSoundSource(), volume, 1);
    }

    private static void track(ServerPlayer player) {
        ItemStack radio = player.isAlive() && !player.isSpectator() ? RadioItem.carried(player) : ItemStack.EMPTY;
        if (!radio.isEmpty()) {
            STATIONS.put(player.getUUID(), new Station(player, RadioItem.channel(radio), player.level().dimension(), Lift.index(player.level()), player.position()));
            return;
        }
        stop(player); // while the others can still be told
        STATIONS.remove(player.getUUID());
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        track(player);
        Station here = STATIONS.get(id);
        int[] frames;
        if (player.tickCount % EVERY == 0 && (frames = HEARD.remove(id)) != null && frames[0] >= ENOUGH && here != null) {
            double reach = SPEAKER * Config.VOICE_REACH.get(); // it gives away whoever carries it
            if (reach > 0) Noise.emit(player.serverLevel(), player.position(), reach, player);
            if (Boolean.getBoolean("halcyon.radio.log")) Halcyon.LOGGER.info("CHECK radio {} heard {} frames, poor {}", player.getScoreboardName(), frames[0], frames[1]);
        }
        boolean sending = TALKING.contains(id);
        if (sending != player.getData(ModAttachments.ON_AIR)) player.setData(ModAttachments.ON_AIR, sending);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            stop(player);
            UUID id = player.getUUID();
            STATIONS.remove(id);
            HEARD.remove(id);
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        STATIONS.clear();
        TALKING.clear();
        HEARD.clear();
    }
}
