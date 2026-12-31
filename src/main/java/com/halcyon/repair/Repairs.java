package com.halcyon.repair;

import com.halcyon.Halcyon;
import com.halcyon.deco.Control;
import com.halcyon.facility.Tasks;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.network.RepairTouchPayload;
import com.halcyon.registry.ModSounds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The machines that people put right with their own hands: RepairPanel blocks, worked by aiming at their parts. There is no screen, and nothing says what to do.
 * Everybody at the same one works on the same one. How far it has come is kept for a while when they walk off.
 */
public final class Repairs {
    public enum Game implements StringRepresentable {
        PIPES, PRESSURE, BREAKERS, SIGNAL;

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** What a machine is for. Tasks has the ones of the Annex. */
    public interface Owner {
        /** One of RepairEntity.DEAD, WORKS and WANTS. */
        default int live() { return RepairEntity.WORKS; }
        /** Whether it has been put right already. If it stops being so, there is a new puzzle in it. */
        boolean finished();
        /** Somebody lays hands on it. False if it will not have that. */
        default boolean touched(ServerPlayer player) { return true; }
        /** Somebody just put it right. */
        void done(ServerPlayer player);
        /** Painted on it, or 0. */
        default int number() { return 0; }
        /** How many lamps it has for the others like it, and how many of them are lit. */
        default int lamps() { return 0; }
        default int lit() { return 0; }
    }

    /** How far someone may be from it, and how long one that nobody is near is remembered. */
    private static final double REACH = 6;
    private static final int NEAR = 24, KEPT = 20 * 600;
    /** From when it is right until it counts, long enough to see that it worked. */
    private static final int SHOWN = 26;

    private static final class Job {
        final ServerLevel level;
        final BlockPos at;
        final Game game;
        final int hard;
        final Puzzle puzzle;
        final Owner owner;
        final Set<UUID> holding = new HashSet<>();
        ServerPlayer last;
        int idle, ending = -1, wrongs;
        boolean solved;

        Job(ServerLevel level, BlockPos at, Game game, int hard, Owner owner) {
            this.level = level;
            this.at = at;
            this.game = game;
            this.hard = Mth.clamp(hard, 0, 3);
            this.owner = owner;
            puzzle = Puzzle.make(game, this.hard, RandomSource.create(level.getSeed() ^ at.asLong() * 0x9E3779B97F4A7C15L ^ level.dimension().location().hashCode() * 31L ^ game.ordinal()));
        }

        void sound(SoundEvent sound, float loud, float pitch) {
            level.playSound(null, at, sound, SoundSource.BLOCKS, loud, pitch);
        }
    }

    private static final Map<GlobalPos, Job> JOBS = new HashMap<>();

    private Repairs() {}

    private static GlobalPos key(ServerLevel level, BlockPos at) { return GlobalPos.of(level.dimension(), at.immutable()); }

    /**
     * Makes the machine at this place something to put right, from 0 to 3 in how hard it is. There has to be a RepairPanel. Whoever keeps their own ones has
     * to do this again after ten minutes without anybody near, or after the world was closed: for something lasting, answer in job() as Tasks does.
     */
    public static void start(ServerLevel level, BlockPos at, Game game, int hard, Owner owner) {
        if (level.getBlockState(at).getBlock() instanceof RepairPanel) level.setBlock(at, level.getBlockState(at).setValue(RepairPanel.GAME, game).setValue(Control.ON, false), 3);
        JOBS.put(key(level, at), new Job(level, at.immutable(), game, hard, owner));
    }

    private static Job job(ServerLevel level, BlockPos at, RepairEntity machine) {
        Job job = JOBS.get(key(level, at));
        if (job != null && job.level == level && job.game == machine.game()) return job;
        Tasks.Machine task = Tasks.machine(level, at);
        BlockPos here = at.immutable();
        job = task != null ? new Job(level, here, machine.game(), task.hard(), task.owner()) : new Job(level, here, machine.game(), 1, own(level, here));
        JOBS.put(key(level, at), job);
        return job;
    }

    /** One that belongs to nobody, put up by a player: it is for the sake of it. */
    public static Owner own(ServerLevel level, BlockPos at) {
        return new Owner() {
            @Override public boolean finished() { return level.getBlockState(at).getBlock() instanceof RepairPanel && level.getBlockState(at).getValue(Control.ON); }
            @Override public void done(ServerPlayer player) { if (level.getBlockState(at).getBlock() instanceof RepairPanel) level.setBlock(at, level.getBlockState(at).setValue(Control.ON, true), 3); }
        };
    }

    /** From nothing to the worst: how hard one is this far down (0 to 1), and the third of a floor's is harder than its first. */
    public static int hard(float depth, int which) {
        return Mth.clamp((int) (depth * 3 + Math.max(0, which) * .4f), 0, 3);
    }

    /** Forgets how far they got with it. */
    public static void cancel(ServerLevel level, BlockPos at) {
        JOBS.remove(key(level, at));
    }

    /** What a player's game says they did. */
    public static void onTouch(RepairTouchPayload touch, IPayloadContext context) {
        context.enqueueWork(() -> { if (context.player() instanceof ServerPlayer player) touch(player, touch.at(), touch.part(), touch.value()); });
    }

    static void touch(ServerPlayer player, BlockPos at, int part, int value) {
        Job job = JOBS.get(key(player.serverLevel(), at));
        if (job == null || job.level != player.serverLevel()) return;
        if (job.puzzle instanceof Pressure && value == 0) {
            job.holding.remove(player.getUUID());
            return;
        }
        if (job.ending >= 0 || job.solved || !able(job, player)) return;
        if (job.owner.live() != RepairEntity.WORKS) {
            job.sound(ModSounds.LAMP_TICK.get(), 1, .5f);
            return;
        }
        if (!job.owner.touched(player)) {
            job.last = player;
            wrong(job);
            return;
        }
        if (job.puzzle instanceof Pressure) {
            if (job.holding.isEmpty()) job.sound(SoundEvents.IRON_TRAPDOOR_OPEN, .5f, .7f);
            job.holding.add(player.getUUID());
            job.last = player;
            return;
        }
        Puzzle.Said said = job.puzzle.touch(part, value);
        if (said == Puzzle.Said.NOTHING) return;
        job.last = player;
        if (said == Puzzle.Said.WRONG) wrong(job);
        else switch (job.game) {
            case PIPES -> job.sound(SoundEvents.COPPER_GRATE_HIT, .8f, .6f + job.level.random.nextFloat() * .2f);
            case BREAKERS -> job.sound(SoundEvents.LEVER_CLICK, .8f, .7f);
            default -> { if (job.level.random.nextInt(3) == 0) job.sound(ModSounds.LAMP_TICK.get(), .25f, 1.6f); }
        }
    }

    /** It blows off or trips: loud, and it hurts a little. Steam gets everybody in front of it. */
    private static void wrong(Job job) {
        Vec3 middle = job.level.getBlockEntity(job.at) instanceof RepairEntity m ? m.middle().add(m.facing().getStepX() * .3, 0, m.facing().getStepZ() * .3) : Vec3.atCenterOf(job.at);
        boolean steam = job.game == Game.PRESSURE;
        job.wrongs++;
        job.holding.clear();
        job.sound(steam ? ModSounds.STEAM.get() : SoundEvents.IRON_DOOR_CLOSE, steam ? 1.6f : 1.2f, steam ? .9f : .6f);
        if (!steam) job.sound(ModSounds.LAMP_TICK.get(), 1.4f, .5f);
        job.level.sendParticles(steam ? ParticleTypes.CLOUD : ParticleTypes.ELECTRIC_SPARK, middle.x, middle.y, middle.z, steam ? 40 : 26, .45, .35, .45, steam ? .08 : .25);
        for (ServerPlayer player : List.copyOf(job.level.players())) if (steam ? player.isAlive() && player.getEyePosition().closerThan(middle, 2.2) : player == job.last) {
            if (player.getHealth() > 3) player.hurt(steam ? job.level.damageSources().inFire() : job.level.damageSources().generic(), steam ? 2 : 1); // it never kills
        }
        Noise.emit(job.level, middle, steam ? 32 : 24, job.last);
        Halcyon.LOGGER.info("CHECK repair {} went wrong", job.game);
    }

    /** Twenty times a second for every machine that is loaded. */
    static void tick(ServerLevel level, BlockPos at, RepairEntity machine) {
        if ((level.getGameTime() + at.hashCode()) % 10 == 0) machine.near = level.hasNearbyAlivePlayer(at.getX() + .5, at.getY() + .5, at.getZ() + .5, NEAR);
        if (!machine.near) {
            Job job = JOBS.get(key(level, at));
            if (job != null && job.ending < 0) {
                job.holding.clear();
                if (++job.idle > KEPT) JOBS.remove(key(level, at));
            }
            return;
        }
        Job job = job(level, at, machine);
        job.idle = 0;
        if (job.ending >= 0) {
            if (--job.ending < 0 && job.last != null && !job.owner.finished()) job.owner.done(job.last);
            return;
        }
        boolean finished = job.owner.finished();
        if (job.solved && !finished) { // whatever it was for has been undone
            JOBS.remove(key(level, at));
            job = job(level, at, machine);
        }
        if (finished && !job.solved) {
            job.puzzle.finish();
            job.solved = true;
        }
        int live = job.owner.live();
        if (live != RepairEntity.WORKS) job.holding.clear();
        if (!job.solved && live == RepairEntity.WORKS) {
            if (job.puzzle instanceof Pressure p) {
                Job here = job;
                job.holding.removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer player) || !able(here, player));
                p.held = !job.holding.isEmpty();
                if (p.held && level.getGameTime() % 14 == 0) job.sound(ModSounds.STEAM.get(), .22f, 1.5f);
            }
            if (job.puzzle.tick() == Puzzle.Said.WRONG) wrong(job);
            if (job.puzzle.solved() && job.last != null) {
                job.solved = true;
                job.ending = SHOWN;
                job.holding.clear();
                job.sound(ModSounds.TERMINAL_YES.get(), 1, .8f);
                Halcyon.LOGGER.info("CHECK repair {} {} solved by {}", job.game, job.hard, job.last.getScoreboardName());
            }
        }
        if (job.puzzle instanceof Pressure p) p.held = !job.holding.isEmpty();
        machine.show(new int[] {job.hard, live, job.solved ? 1 : 0, job.owner.number(), job.owner.lamps(), job.owner.lit(), job.wrongs, job.game.ordinal()}, job.puzzle.state());
    }

    private static boolean able(Job job, ServerPlayer player) {
        return player.isAlive() && !player.hasDisconnected() && !player.isRemoved() && player.level() == job.level && !player.isPassenger() && !player.isSpectator() && Prompts.calm(player)
                && player.getEyePosition().closerThan(Vec3.atCenterOf(job.at), REACH);
    }

    /** A blow makes them let go. What the machine itself does to them has nobody behind it. */
    public static void onHurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() != null) for (Job job : JOBS.values()) job.holding.remove(player.getUUID());
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        for (Job job : JOBS.values()) job.holding.remove(event.getEntity().getUUID());
    }

    public static void onStop(ServerStoppedEvent event) {
        JOBS.clear();
    }

    // ---- for the checks
    /** What would be right to touch next in this one, {part, value}, or null. */
    @javax.annotation.Nullable
    public static int[] hint(ServerLevel level, BlockPos at) {
        Job job = JOBS.get(key(level, at));
        return job == null || job.ending >= 0 || job.solved ? null : job.puzzle.hint();
    }

    /** A second player who is not really there touches what is right in this one. */
    public static void help(ServerPlayer friend, BlockPos at) {
        int[] hint = hint(friend.serverLevel(), at);
        if (hint != null) touch(friend, at, hint[0], hint[1]);
    }

    /** Makes as many of each kind and level and works them the way a person could. Returns how many could not be done. */
    public static int test(int many) {
        int wrong = 0;
        for (Game game : Game.values()) for (int hard = 0; hard < 4; hard++) {
            int bad = 0, at0 = 0;
            long steps = 0, blown = 0;
            for (int i = 0; i < many; i++) {
                RandomSource r = RandomSource.create(i * 7919L + hard);
                Puzzle p = Puzzle.make(game, hard, r);
                if (p.solved()) at0++;
                int n = 0;
                float seen = 0, before = 0;
                boolean[] late = new boolean[6]; // a hand that is 0.3 seconds behind the eye
                for (; n < 6000 && !p.solved(); n++) {
                    if (p instanceof Pressure q) {
                        int[] s = q.state();
                        before = seen;
                        seen = s[0];
                        q.held = late[n % 6];
                        late[n % 6] = seen + (seen - before) * 14 < (s[1] + s[2]) / 2f;
                    } else {
                        int[] hint = p.hint();
                        if (hint != null) { if (p.touch(hint[0], hint[1]) != Puzzle.Said.MOVED) { n = 6000; break; } }
                    }
                    if (p.tick() == Puzzle.Said.WRONG) blown++;
                }
                if (!p.solved()) bad++;
                steps += n;
            }
            wrong += bad + at0;
            Halcyon.LOGGER.info("REPAIR {} level {}: {} made, {} cannot be done, {} done already, {} steps on average, blew off {} times", game, hard, many, bad, at0, steps / many, blown);
        }
        Halcyon.LOGGER.info("REPAIR {} things wrong", wrong);
        return wrong;
    }
}
