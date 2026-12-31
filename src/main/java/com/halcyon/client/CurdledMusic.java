package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.BufferUtils;

/**
 * The game's own background music, gone bad, for as long as you are in the Annex. None of it is in the mod: Curdle works on the player's copy while it plays,
 * so the game still chooses it, and music from other mods and resource packs is caught too. Discs are not touched. Put in by MusicManagerMixin.
 */
public final class CurdledMusic extends SimpleSoundInstance {
    /** Where each tune is at home, in semitones above C, so that its happy notes can be found. Measured from the files; "m" is minor. */
    private static final Map<String, String> KEYS = new HashMap<>();

    static {
        String keys = """
                menu/beginning_2 1, menu/floating_trees 6, menu/moog_city_2 4m, menu/mutation 8,
                game/a_familiar_room 0, game/an_ordinary_day 1, game/ancestry 0, game/bromeliad 5, game/clark 7, game/comforting_memories 0, game/crescent_dunes 3,
                game/danny 7, game/deeper 4m, game/dry_hands 8.55, game/echo_in_the_wind 11, game/eld_unknown 0, game/endless 0, game/featherfall 9,
                game/floating_dream 7, game/haggstrom 7, game/infinite_amethyst 3, game/key 0.55, game/komorebi 4, game/left_to_bloom 10, game/living_mice 0,
                game/mice_on_venus 0, game/minecraft 1, game/one_more_day 0, game/oxygene 7, game/pokopoko 5, game/puzzlebox 0m, game/stand_tall 0,
                game/subwoofer_lullaby 0, game/sweden 2, game/watcher 8, game/wending 10, game/wet_hands 8.84, game/yakusoku 0,
                game/swamp/aerie 0, game/swamp/firebugs 7, game/swamp/labyrinthine 0, game/water/axolotl 6, game/water/dragon_fish 7, game/water/shuniji 11m,
                game/creative/aria_math 4m, game/creative/biome_fest 7, game/creative/blind_spots 10, game/creative/dreiton 11, game/creative/haunt_muskie 0, game/creative/taswell 2,
                game/end/alpha 5, game/end/boss 5.80, game/end/the_end 10.90,
                game/nether/ballad_of_the_cats 8m, game/nether/concrete_halls 6, game/nether/dead_voxel 3, game/nether/warmth 9m,
                game/nether/crimson_forest/chrysopoeia 9m, game/nether/nether_wastes/rubedo 4m, game/nether/soulsand_valley/so_below 3""";
        for (String k : keys.split(",\\s*")) KEYS.put("sounds/music/" + k.split(" ")[0] + ".ogg", k.split(" ")[1]);
    }

    private CurdledMusic(SoundEvent sound) {
        super(sound.getLocation(), SoundSource.MUSIC, 1, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
    }

    public static SimpleSoundInstance of(SoundEvent sound) {
        boolean bad = here();
        Halcyon.LOGGER.info("Music {}, {}", sound.getLocation(), bad ? "curdled" : "as it is");
        return bad ? new CurdledMusic(sound) : SimpleSoundInstance.forMusic(sound);
    }

    /** Only in the Annex: above it, and in the menu, music is what it always was. The game itself stops a tune when the world changes, so none is carried in or out. */
    public static boolean here() {
        return ClientConfig.MUSIC.get() && Lift.below(Minecraft.getInstance().level);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return super.getStream(buffers, sound, looping).thenApply(tune -> {
            if (tune.getFormat().getSampleSizeInBits() != 16 || tune.getFormat().getChannels() > 2) return tune;
            String key = sound.getPath().getNamespace().equals("minecraft") ? KEYS.get(sound.getPath().getPath()) : null;
            Halcyon.LOGGER.info("Curdling {} in {}", sound.getPath(), key);
            return new Stream(tune, key);
        });
    }

    private static final class Stream implements AudioStream {
        private final AudioStream tune;
        private final AudioFormat format;
        private final Curdle curdle;
        private ByteBuffer part = ByteBuffer.allocate(0);

        Stream(AudioStream tune, String key) {
            this.tune = tune;
            float rate = tune.getFormat().getSampleRate();
            format = new AudioFormat(rate, 16, 2, true, false);
            curdle = new Curdle(this::pull, rate, key == null ? Double.NaN : Double.parseDouble(key.replace("m", "")), key != null && !key.endsWith("m"), System.nanoTime());
        }

        private int pull(float[] left, float[] right, int n) throws IOException {
            int channels = tune.getFormat().getChannels();
            if (part.remaining() < 2 * channels) {
                part = tune.read(16384);
                if (part == null) part = ByteBuffer.allocate(0);
            }
            int k = Math.min(n, part.remaining() / (2 * channels));
            for (int i = 0; i < k; i++) {
                left[i] = part.getShort() / 32768f;
                right[i] = channels == 2 ? part.getShort() / 32768f : left[i];
            }
            return k;
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            int n = size / 4;
            float[] left = new float[n], right = new float[n];
            n = curdle.read(left, right, n);
            ByteBuffer out = BufferUtils.createByteBuffer(n * 4);
            for (int i = 0; i < n; i++) out.putShort((short) (left[i] * 32767)).putShort((short) (right[i] * 32767));
            return out.flip();
        }

        @Override
        public void close() throws IOException {
            tune.close();
        }
    }
}
