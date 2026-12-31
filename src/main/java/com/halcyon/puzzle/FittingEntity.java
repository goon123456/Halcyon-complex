package com.halcyon.puzzle;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.entity.Crawler;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A line on which people are put together. A trunk comes out at one end, and three presses hang over the belt: one for what goes into the chest, one for the arms, one for the head.
 * Each holds one of three kinds, and a crank changes which. The press has to come down while the trunk is under it. What stands in the case at the start is what the far end lets through.
 * Everything else goes into the grinder, awake, and now and then something comes back out.
 */
public class FittingEntity extends PuzzleEntity {
    /** To the right of the console: where a trunk starts, the three presses, where it is looked at, and where it falls. */
    public static final double START = 1.6, GATE = 14, DROP = 16.4, BELT = .62, LINE = -4;
    public static final double[] PRESS = {5, 8, 11};
    /** Blocks a tick, how far off a trunk may be, ticks until the press is down and until it can again, and how long it is looked at. */
    private static final double SPEED = .048, NEAR = .42;
    public static final int DOWN = 4, AGAIN = 26, LOOK = 50;

    private final int[] want = {-1, -1, -1}, shown = {0, 1, 2}, on = {-1, -1, -1};
    private final long[] pressed = {-1000, -1000, -1000}, turned = {-1000, -1000, -1000};
    /** When the trunk on the belt set out, or -1, and when it was found to be wrong, or -1. */
    private long started = -1, refused = -1;
    private int wrong;

    // ---- only on the server
    @Nullable private ServerPlayer last;
    private long crawls = -1;

    public FittingEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.FITTING.get(), pos, state);
    }

    public int want(int k) { return want[k]; }
    public int shown(int k) { return shown[k]; }
    public int on(int k) { return finished ? want[k] : on[k]; }
    public long pressed(int k) { return pressed[k]; }
    public long turned(int k) { return turned[k]; }
    public long started() { return started; }
    public long refused() { return refused; }

    /** How far to the right the trunk is, or -1 if there is none. */
    public double trunk(double time) {
        if (finished) return GATE;
        if (started < 0) return -1;
        double way = START + (time - started) * SPEED;
        if (refused < 0) return Math.min(way, GATE);
        return GATE + Math.max(0, time - refused) * SPEED * 1.6;
    }

    @Override
    protected void use(ServerLevel level, ServerPlayer player, BlockPos part, PuzzlePart.Role role) {
        long now = level.getGameTime();
        last = player;
        if (role == PuzzlePart.Role.CONSOLE) {
            if (started >= 0) return;
            started = now;
            Arrays.fill(on, -1);
            sound(Vec3.atCenterOf(part), ModSounds.SWITCH.get(), 1.2f, .8f);
            sound(at(START, 1, LINE), ModSounds.PUZZLE_BELT.get(), 1.4f, 1);
            Noise.emit(level, at(START, 1, LINE), 18, player);
            changed();
            return;
        }
        double right = local(Vec3.atCenterOf(part)).x;
        int k = right < 6.5 ? 0 : right < 9.5 ? 1 : 2;
        if (role == PuzzlePart.Role.CRANK) {
            if (now - turned[k] < 8 || now - pressed[k] < AGAIN) return;
            turned[k] = now;
            shown[k] = (shown[k] + 1) % 3;
            sound(Vec3.atCenterOf(part), ModSounds.PUZZLE_CRANK.get(), .9f, 1);
            Noise.emit(level, Vec3.atCenterOf(part), 8, player);
            changed();
        } else if (role == PuzzlePart.Role.BUTTON) {
            if (now - pressed[k] < AGAIN) return;
            pressed[k] = now;
            sound(at(PRESS[k], 2, LINE), ModSounds.PUZZLE_PRESS.get(), 1.4f, 1);
            Noise.emit(level, at(PRESS[k], 1, LINE), 16, player);
            changed();
        }
    }

    @Override
    protected void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (want[0] < 0) {
            for (int k = 0; k < 3; k++) {
                want[k] = level.random.nextInt(3);
                shown[k] = (want[k] + 1 + level.random.nextInt(2)) % 3;
            }
            changed();
        }
        if (crawls >= 0 && now >= crawls) {
            crawls = -1;
            Crawler back = ModEntities.CRAWLER.get().create(level);
            Vec3 out = at(DROP - 1.2, .8, LINE + 1.4);
            if (back != null && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL) {
                back.moveTo(out.x, out.y, out.z, facing().toYRot(), 0);
                level.addFreshEntity(back);
                sound(out, ModSounds.CRAWLER_CHITTER.get(), 1.4f, .8f);
                Blood.burst(level, out, new Vec3(facing().getStepX(), .3, facing().getStepZ()), 8, Blood.Kind.RED);
            }
        }
        if (finished) return;
        for (int k = 0; k < 3; k++) if (now - pressed[k] == DOWN) down(level, k, now);
        if (started < 0) return;
        double at = trunk(now);
        if (refused < 0) {
            long arrived = started + (long) Math.ceil((GATE - START) / SPEED);
            if (now % 40 == 0 && now < arrived) sound(at(at, .8, LINE), ModSounds.PUZZLE_BELT.get(), .8f, 1);
            if (now == arrived) sound(at(GATE, 1.4, LINE), ModSounds.PUZZLE_SCAN.get(), 1.2f, 1);
            if (now < arrived + LOOK) return;
            if (Arrays.equals(on, want)) {
                sound(at(GATE, 1.4, LINE), ModSounds.TERMINAL_YES.get(), 1.4f, .7f);
                sound(at(GATE, 1.6, LINE), ModSounds.PUZZLE_WAKE.get(), 1.4f, 1);
                started = -1;
                if (last != null) solved(level, last);
                else finished = true;
                changed();
                return;
            }
            refused = now;
            wrong++;
            Halcyon.LOGGER.info("CHECK fitting refused {} wanted {}", Arrays.toString(on), Arrays.toString(want));
            sound(at(GATE, 1.4, LINE), ModSounds.TERMINAL_NO.get(), 1.4f, .5f);
            changed();
        } else if (at >= DROP) {
            Vec3 mouth = at(DROP, 1, LINE);
            sound(mouth, ModSounds.PUZZLE_GRIND.get(), 2, 1);
            Blood.burst(level, mouth, new Vec3(0, 1.1, 0), 14, Blood.Kind.RED);
            Blood.burst(level, mouth, new Vec3(facing().getStepX() * .8, .7, facing().getStepZ() * .8), 10, Blood.Kind.RED);
            Noise.emit(level, mouth, 36, last);
            started = refused = -1;
            Arrays.fill(on, -1);
            if (wrong % 2 == 0) crawls = now + 70;
            changed();
        }
    }

    private void down(ServerLevel level, int k, long now) {
        Vec3 under = at(PRESS[k], BELT + .6, LINE);
        double off = started < 0 || refused >= 0 ? 99 : Math.abs(trunk(now) - PRESS[k]);
        if (off < NEAR && on[k] < 0) {
            on[k] = shown[k];
            sound(under, ModSounds.PUZZLE_FIT.get(), 1.4f, 1);
            Blood.burst(level, under, new Vec3(facing().getStepX() * .4, .5, facing().getStepZ() * .4), 6, Blood.Kind.RED);
        } else { // on to the bare belt, and that was somebody's
            sound(under, ModSounds.GORE_CRUNCH.get(), 1.3f, .8f);
            Blood.burst(level, under.subtract(0, .5, 0), new Vec3(0, .6, 0), 9, Blood.Kind.RED);
        }
        Halcyon.LOGGER.info("CHECK fitting press {} came down {} off", k, String.format("%.2f", off));
        changed();
    }

    @Override
    protected void write(CompoundTag tag, boolean sent) {
        tag.putIntArray("Want", want);
        tag.putIntArray("Shown", shown);
        tag.putInt("Wrong", wrong);
        if (!sent) return;
        tag.putIntArray("On", on);
        tag.putLongArray("Pressed", pressed);
        tag.putLongArray("Turned", turned);
        tag.putLong("Started", started);
        tag.putLong("Refused", refused);
    }

    @Override
    protected void read(CompoundTag tag, boolean sent) {
        copy(tag.getIntArray("Want"), want);
        copy(tag.getIntArray("Shown"), shown);
        wrong = tag.getInt("Wrong");
        if (!sent) return;
        copy(tag.getIntArray("On"), on);
        long[] p = tag.getLongArray("Pressed"), t = tag.getLongArray("Turned");
        for (int k = 0; k < 3; k++) {
            if (k < p.length) pressed[k] = p[k];
            if (k < t.length) turned[k] = t[k];
        }
        started = tag.getLong("Started");
        refused = tag.getLong("Refused");
    }

    @Override
    protected void work(ServerLevel level, ServerPlayer player, boolean right) {
        long now = level.getGameTime();
        if (want[0] < 0) return;
        boolean ready = true;
        for (int k = 0; k < 3; k++) if (shown[k] != want[k] && (right || k != 1)) {
            ready = false;
            use(level, player, BlockPos.containing(at(PRESS[k], .5, -2)), PuzzlePart.Role.CRANK);
        }
        if (ready && started < 0) use(level, player, worldPosition, PuzzlePart.Role.CONSOLE);
        for (int k = 0; k < 3; k++) if (on[k] < 0 && started >= 0 && Math.abs(trunk(now + DOWN) - PRESS[k]) < .1) use(level, player, BlockPos.containing(at(PRESS[k], .5, -2)), PuzzlePart.Role.BUTTON);
    }

    private static void copy(int[] from, int[] to) {
        System.arraycopy(from, 0, to, 0, Math.min(from.length, to.length));
    }
}
