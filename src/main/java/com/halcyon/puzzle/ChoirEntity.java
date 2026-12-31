package com.halcyon.puzzle;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Five heads on a wall that still sing when they are made to. The organ in front of them has them sing a few notes, and they want to be touched in the same order.
 * It gets longer four times. Over it hangs a grate with spikes, which comes down a little for every wrong note, and at the third all the way.
 */
public class ChoirEntity extends PuzzleEntity {
    public static final int HEADS = 5, ROUNDS = 4, FIRST = 3, WRONG = 3;
    /** Of the heads, from the organ: out, up, and how far apart. And of the grate: half its width, from and to where, and its height at first. */
    public static final double OUT = -6, UP = 1.5, APART = 2, WIDE = 5.5, FROM = -5.5, TO = .5, HIGH = 5.6;
    /** How high it sounds, of the one note that was recorded. */
    private static final float[] PITCH = {.667f, .75f, .891f, 1, 1.189f};
    /** Ticks that the grate creaks before it falls, and that it lies there. */
    public static final int CREAK = 16, FALL = 5, LIES = 50;
    private static final int IDLE = 0, SINGS = 1, LISTENS = 2;

    private final int[] song = {-1, -1, -1, -1, -1, -1};
    private int round, mode, next, wrong;
    /** When the song began, when anything was last touched, and when the third wrong note was. */
    private long since, touched, falls = -1000;
    /** Who opened their mouth last, -1 for nobody and 5 for all of them, and when. */
    private int voice = -1;
    private long voiceAt = -1000;

    public ChoirEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CHOIR.get(), pos, state);
    }

    public int voice() { return voice; }
    public long voiceAt() { return voiceAt; }
    public int round() { return finished ? ROUNDS : round; }
    public boolean listens() { return mode == LISTENS; }
    public boolean sings() { return mode == SINGS; }

    /** How high up the grate is. */
    public double grate(double time) {
        double high = HIGH - wrong * 1.05, t = time - falls;
        if (t < 0 || t > CREAK + FALL + LIES + 60) return high;
        double low = HIGH - (WRONG - 1) * 1.05;
        if (t < CREAK) return low - .08 * t / CREAK + .012 * Math.sin(t * 2.6);
        if (t < CREAK + FALL) return Mth.lerp(Mth.square((t - CREAK) / FALL), low - .08, .35);
        if (t < CREAK + FALL + LIES) return .35;
        return Mth.lerp((t - CREAK - FALL - LIES) / 60, .35, HIGH);
    }

    private int beat() { return 15 - 2 * round; }
    private int length() { return FIRST + round; }
    private boolean falling(long now) { return now - falls < CREAK + FALL + LIES + 60; }

    @Override
    protected void use(ServerLevel level, ServerPlayer player, BlockPos part, PuzzlePart.Role role) {
        long now = level.getGameTime();
        if (falling(now) || mode == SINGS) return;
        touched = now;
        if (role == PuzzlePart.Role.STAND) {
            sound(Vec3.atCenterOf(part), ModSounds.PUZZLE_CRANK.get(), 1, .7f);
            begin(now + 10);
            return;
        }
        int head = Mth.clamp((int) Math.round(local(Vec3.atCenterOf(part)).x / APART) + 2, 0, HEADS - 1);
        if (mode != LISTENS) { // it only moans at whoever touches it
            open(head, now, ModSounds.PUZZLE_MOAN.get(), .7f);
            return;
        }
        Halcyon.LOGGER.info("CHECK choir head {} touched by {}", head, player.getScoreboardName());
        if (song[next] == head) {
            open(head, now, ModSounds.PUZZLE_VOICE.get(), 1);
            Noise.emit(level, Vec3.atCenterOf(part), 10, player);
            if (++next < length()) return;
            round++;
            Halcyon.LOGGER.info("CHECK choir round {} right", round);
            if (round >= ROUNDS) {
                mode = IDLE;
                sound(at(0, 2, OUT), ModSounds.TERMINAL_YES.get(), 1.4f, .6f);
                sound(at(0, 2, OUT), ModSounds.PUZZLE_AMEN.get(), 2f, 1);
                voice = HEADS;
                voiceAt = now;
                solved(level, player);
                return;
            }
            begin(now + 34);
            return;
        }
        wrong++;
        Halcyon.LOGGER.info("CHECK choir wrong note {}, wanted {}, {} wrong", head, song[next], wrong);
        open(HEADS, now, ModSounds.PUZZLE_SCREAM.get(), 1);
        sound(at(0, HIGH, -2.5), ModSounds.TRIAL_LOCK.get(), 1.6f, .6f);
        Noise.emit(level, at(0, 1, OUT), 34, player);
        if (wrong >= WRONG) {
            wrong = 0;
            falls = now;
            mode = IDLE;
            sound(at(0, HIGH - 2, -2.5), ModSounds.GORE_STRETCH.get(), 2, .5f);
        } else begin(now + 50);
        changed();
    }

    private void begin(long when) {
        mode = SINGS;
        since = when;
        next = 0;
        changed();
    }

    private void open(int head, long now, net.minecraft.sounds.SoundEvent sound, float loud) {
        voice = head;
        voiceAt = now;
        sound(at(head == HEADS ? 0 : (head - 2) * APART, UP, OUT), sound, loud * 1.5f, head == HEADS ? 1 : PITCH[head]);
        changed();
    }

    @Override
    protected void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (song[0] < 0) {
            for (int i = 0; i < song.length; i++) do song[i] = level.random.nextInt(HEADS); while (i > 0 && song[i] == song[i - 1]);
            setChanged();
        }
        if (now - falls == CREAK + FALL) slam(level);
        if (mode == SINGS && now >= since) {
            long t = now - since;
            if (t % beat() == 0) {
                int i = (int) (t / beat());
                if (i < length()) open(song[i], now, ModSounds.PUZZLE_VOICE.get(), 1);
                else {
                    mode = LISTENS;
                    touched = now;
                    changed();
                }
            }
        }
        if (mode == LISTENS && now - touched > 400) { // they are tired of waiting
            mode = IDLE;
            changed();
        }
    }

    private void slam(ServerLevel level) {
        sound(at(0, .5, -2.5), ModSounds.TRIAL_SNAP.get(), 2.6f, .7f);
        for (LivingEntity one : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(worldPosition).inflate(9, 3, 9))) {
            Vec3 p = local(one.position());
            if (Math.abs(p.x) > WIDE || p.z < FROM || p.z > TO || p.y > 2 || one.isSpectator()) continue;
            Halcyon.LOGGER.info("CHECK choir grate hit {}", one.getScoreboardName());
            Blood.burst(level, one.position().add(0, 1, 0), new Vec3(0, .3, 0), 14, Blood.of(one));
            one.hurt(level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FALLING_ANVIL), 14);
        }
        Noise.emit(level, at(0, .5, -2.5), 34, null);
    }

    @Override
    protected void stopped(ServerLevel level) { mode = IDLE; }

    @Override
    protected void work(ServerLevel level, ServerPlayer player, boolean right) {
        long now = level.getGameTime();
        if (falling(now) || now - voiceAt < 9) return;
        if (mode == IDLE) use(level, player, worldPosition, PuzzlePart.Role.STAND);
        else if (wanted() >= 0) use(level, player, BlockPos.containing(at(((right ? wanted() : (wanted() + 1) % HEADS) - 2) * APART, UP, OUT)), PuzzlePart.Role.HEAD);
    }

    /** For the checks: what has to be touched next, or -1. */
    public int wanted() { return mode == LISTENS ? song[next] : -1; }

    @Override
    protected void write(CompoundTag tag, boolean sent) {
        if (!sent) tag.putIntArray("Song", song); // nobody's game needs to know it
        tag.putInt("Round", round);
        if (!sent) return;
        tag.putInt("Mode", mode);
        tag.putInt("Wrong", wrong);
        tag.putLong("Falls", falls);
        tag.putInt("Voice", voice);
        tag.putLong("VoiceAt", voiceAt);
    }

    @Override
    protected void read(CompoundTag tag, boolean sent) {
        int[] s = tag.getIntArray("Song");
        System.arraycopy(s, 0, song, 0, Math.min(s.length, song.length));
        round = tag.getInt("Round");
        if (!sent) return;
        mode = tag.getInt("Mode");
        wrong = tag.getInt("Wrong");
        falls = tag.getLong("Falls");
        voice = tag.getInt("Voice");
        voiceAt = tag.getLong("VoiceAt");
    }
}
