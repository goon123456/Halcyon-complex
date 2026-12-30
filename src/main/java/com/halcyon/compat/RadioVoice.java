package com.halcyon.compat;

import com.halcyon.item.Radios;
import com.halcyon.item.Radios.Station;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Carries one person's voice to every radio on their channel. Whoever carries a radio hears it in their ear, and people near them hear it
 * come from them. Like VoiceChat, only for when the voice chat mod is there.
 */
final class RadioVoice {
    static final String CATEGORY = "halcyon_radio";
    /** Anything softer is the room. It is sent, but no creature hears it. */
    private static final double SILENCE = -50;

    /** One way for the voice to sound, by how poor the signal is. Everyone with the same signal shares it. */
    private record Tone(RadioTone filter, OpusEncoder encoder) {}

    private record Speaker(ServerPlayer owner, StaticAudioChannel ear, EntityAudioChannel around) {}

    private final UUID sender;
    private final Tone[] tones = new Tone[Radios.WORST + 1];
    private final Map<UUID, Speaker> speakers = new HashMap<>();

    RadioVoice(UUID sender) {
        this.sender = sender;
    }

    void send(VoicechatServerApi api, short[] voice, double decibels) {
        Station from = Radios.sending(sender);
        if (from == null) {
            hush();
            return;
        }
        List<Station> to = Radios.receivers(from);
        Set<UUID> there = new HashSet<>();
        byte[][] sound = new byte[tones.length][];
        for (Station s : to) {
            UUID id = s.player().getUUID();
            Speaker speaker = speakers.get(id);
            if (speaker == null || speaker.owner != s.player()) { // a new body after a death
                VoicechatConnection line = api.getConnectionOf(id);
                if (line == null) continue;
                speakers.put(id, speaker = open(api, s.player(), line));
            }
            there.add(id);
            int poor = Radios.poor(from, s);
            if (poor < 0) continue;
            if (sound[poor] == null) {
                if (tones[poor] == null) tones[poor] = new Tone(new RadioTone(poor), api.createEncoder());
                sound[poor] = tones[poor].encoder.encode(tones[poor].filter.apply(voice));
            }
            speaker.ear.send(sound[poor]);
            speaker.around.send(sound[poor]);
            if (decibels > SILENCE) Radios.heard(id, poor);
        }
        speakers.entrySet().removeIf(e -> {
            if (there.contains(e.getKey())) return false;
            flush(e.getValue());
            return true;
        });
    }

    private Speaker open(VoicechatServerApi api, ServerPlayer owner, VoicechatConnection line) {
        UUID id = owner.getUUID();
        StaticAudioChannel ear = api.createStaticAudioChannel(UUID.randomUUID(), api.fromServerLevel(owner.serverLevel()), line);
        EntityAudioChannel around = api.createEntityAudioChannel(UUID.randomUUID(), api.fromEntity(owner));
        around.setDistance(Radios.SPEAKER);
        // not the owner, not whoever is talking, and nobody whose own radio says the same
        around.setFilter(p -> {
            if (p.getUuid().equals(id) || p.getUuid().equals(sender)) return false;
            Station from = Radios.station(sender), own = Radios.station(p.getUuid());
            return from == null || own == null || own.channel() != from.channel() || Radios.poor(from, own) < 0;
        });
        for (AudioChannel c : new AudioChannel[]{ear, around}) c.setCategory(CATEGORY);
        return new Speaker(owner, ear, around);
    }

    private static void flush(Speaker s) {
        s.ear.flush();
        s.around.flush();
    }

    /** They stopped talking, or let go of the key. */
    void hush() {
        if (speakers.isEmpty()) return;
        speakers.values().forEach(RadioVoice::flush);
        speakers.clear();
        for (Tone t : tones) if (t != null) t.encoder.resetState();
    }

    void close() {
        hush();
        for (Tone t : tones) if (t != null) t.encoder.close();
    }
}
