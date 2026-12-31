package com.halcyon.compat;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Voices;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Listens in on Simple Voice Chat. Only that mod loads this class, so nothing else may refer to it.
 * What people say into a radio goes on from here too, through RadioVoice. Someone in a private group is still talking out loud, so creatures hear them too.
 */
@ForgeVoicechatPlugin
public class VoiceChat implements VoicechatPlugin {
    private final Map<UUID, OpusDecoder> decoders = new HashMap<>();
    private final Map<UUID, RadioVoice> radios = new HashMap<>();

    @Override
    public String getPluginId() {
        return Halcyon.MODID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> e.getVoicechat().registerVolumeCategory(e.getVoicechat().volumeCategoryBuilder()
                .setId(RadioVoice.CATEGORY).setName("Halcyon radios").setDescription("How loud voices from radios are").build()));
        registration.registerEvent(PlayerDisconnectedEvent.class, e -> forget(e.getPlayerUuid()));
        registration.registerEvent(VoicechatServerStoppedEvent.class, e -> forgetAll());
    }

    /** Called on the voice chat's own thread, once for every 20 ms that someone talks. */
    private synchronized void onMicrophone(MicrophonePacketEvent event) {
        if (event.getSenderConnection() == null) return;
        UUID player = event.getSenderConnection().getPlayer().getUuid();
        byte[] data = event.getPacket().getOpusEncodedData();
        OpusDecoder decoder = decoders.computeIfAbsent(player, p -> event.getVoicechat().createDecoder());
        if (data.length == 0) { // they stopped talking
            decoder.resetState();
            RadioVoice radio = radios.get(player);
            if (radio != null) radio.hush();
            return;
        }
        short[] sound = decoder.decode(data);
        double decibels = decibels(sound);
        Voices.spoke(player, decibels, event.getPacket().isWhispering());
        radios.computeIfAbsent(player, RadioVoice::new).send(event.getVoicechat(), sound, decibels);
    }

    /** How loud it is on average, where 0 is the loudest there can be. */
    private static double decibels(short[] sound) {
        double sum = 0;
        for (short s : sound) sum += (double) s * s;
        return sum == 0 ? Double.NEGATIVE_INFINITY : 10 * Math.log10(sum / sound.length / (32768.0 * 32768.0));
    }

    private synchronized void forget(UUID player) {
        OpusDecoder decoder = decoders.remove(player);
        if (decoder != null) decoder.close();
        RadioVoice radio = radios.remove(player);
        if (radio != null) radio.close();
    }

    private synchronized void forgetAll() {
        decoders.values().forEach(OpusDecoder::close);
        decoders.clear();
        radios.values().forEach(RadioVoice::close);
        radios.clear();
    }
}
