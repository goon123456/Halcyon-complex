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
import net.minecraft.network.chat.Component;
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
    /** Ticks for which the screen still shows a voice that has gone quiet. */
    private static final int LINGER = 8;

    public record Station(ServerPlayer player, int channel, ResourceKey<Level> level, Vec3 at) {}

    private static final Map<UUID, Station> STATIONS = new ConcurrentHashMap<>();
    private static final Set<UUID> TALKING = ConcurrentHashMap.newKeySet();
    /** Frames that came out of somebody's radio since it was last counted, and how poor the last of them was. */
    private static final Map<UUID, int[]> HEARD = new ConcurrentHashMap<>();
    private static final Map<UUID, int[]> SHOWN = new ConcurrentHashMap<>(); // ticks left, and how poor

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

    /** 0 for clear, up to WORST, and -1 for out of reach. The Annex and the world above it reach each other, badly. */
    public static int poor(Station from, Station to) {
        if (!from.level.equals(to.level)) return pair(from.level, to.level) || pair(to.level, from.level) ? 2 : -1;
        double far = from.at.distanceTo(to.at) / Config.RADIO_RANGE.get();
        return far > 1 ? -1 : far < 0.5 ? 0 : far < 0.7 ? 1 : far < 0.87 ? 2 : WORST;
    }

    private static boolean pair(ResourceKey<Level> a, ResourceKey<Level> b) {
        return a.location().getNamespace().equals("halcyon") && a.location().getPath().startsWith("annex_") && b.equals(Level.OVERWORLD);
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
        if (from == null) {
            if (player.getInventory().contains(s -> s.getItem() instanceof RadioItem)) player.displayClientMessage(Component.translatable("item.halcyon.radio.off"), true);
            return;
        }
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
            STATIONS.put(player.getUUID(), new Station(player, RadioItem.channel(radio), player.level().dimension(), player.position()));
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
        int[] shown = SHOWN.get(id);
        if (shown != null && --shown[0] <= 0) SHOWN.remove(id);
        int[] frames = HEARD.get(id);
        if (frames != null && here != null) SHOWN.put(id, shown = new int[]{LINGER, frames[1]});
        if (player.tickCount % EVERY == 0 && (frames = HEARD.remove(id)) != null && frames[0] >= ENOUGH && here != null) {
            double reach = SPEAKER * Config.VOICE_REACH.get(); // it gives away whoever carries it
            if (reach > 0) Noise.emit(player.serverLevel(), player.position(), reach, player);
            if (Boolean.getBoolean("halcyon.radio.log")) Halcyon.LOGGER.info("CHECK radio {} heard {} frames, poor {}", player.getScoreboardName(), frames[0], frames[1]);
        }
        shown = SHOWN.get(id);
        int state = here == null ? 0 : RadioState.of(here.channel, TALKING.contains(id), shown != null, shown == null ? 0 : shown[1]);
        if (state != player.getData(ModAttachments.RADIO)) player.setData(ModAttachments.RADIO, state);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            stop(player);
            UUID id = player.getUUID();
            STATIONS.remove(id);
            HEARD.remove(id);
            SHOWN.remove(id);
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        STATIONS.clear();
        TALKING.clear();
        HEARD.clear();
        SHOWN.clear();
    }
}
