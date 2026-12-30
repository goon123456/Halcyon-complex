package com.halcyon.repair;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.network.RepairPayload;
import com.halcyon.network.RepairTouchPayload;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The small jobs with their own screen: open() puts one up for a player, and says so when it is done. The world goes on meanwhile. Everybody who uses the
 * same block works on the same one and sees what the others do. Stepping away keeps what has been done; a blow from a creature takes the screen away.
 */
public final class Repairs {
    public enum Game { PIPES, PRESSURE, BREAKERS, SIGNAL }

    /** How far someone may be from it, and how long one that nobody looks at is remembered. */
    private static final double REACH = 6;
    private static final int KEPT = 20 * 600;
    /** Long enough to see that it worked. */
    private static final int SHOWN = 26;

    private static final class Job {
        final int id = ++lastId;
        final ServerLevel level;
        final BlockPos at;
        final Game game;
        final int hard;
        final Puzzle puzzle;
        final Set<ServerPlayer> there = new HashSet<>();
        final Set<UUID> holding = new HashSet<>();
        BooleanSupplier still;
        Consumer<ServerPlayer> done;
        ServerPlayer last;
        int idle, ending = -1;
        boolean dirty;

        Job(ServerLevel level, BlockPos at, Game game, int hard) {
            this.level = level;
            this.at = at;
            this.game = game;
            this.hard = hard;
            puzzle = Puzzle.make(game, hard, RandomSource.create(level.getSeed() ^ at.asLong() * 0x9E3779B97F4A7C15L ^ level.dimension().location().hashCode() * 31L ^ game.ordinal()));
        }

        void send(ServerPlayer player, RepairPayload.What what) {
            PacketDistributor.sendToPlayer(player, new RepairPayload(id, game, hard, what, puzzle.state()));
        }

        void leave(ServerPlayer player) {
            there.remove(player);
            holding.remove(player.getUUID());
        }

        void sound(SoundEvent sound, float loud, float pitch) {
            level.playSound(null, at, sound, SoundSource.BLOCKS, loud, pitch);
        }
    }

    private static final Map<GlobalPos, Job> JOBS = new HashMap<>();
    private static int lastId;

    private Repairs() {}

    /**
     * Shows a player the one at this block. hard goes from 0 to 3. It goes away when still says false, and done is told once, with whoever finished it.
     * The same block always asks for the same thing until it has been done, so nobody gets an easier one by walking off.
     */
    public static void open(ServerPlayer player, BlockPos at, Game game, int hard, BooleanSupplier still, Consumer<ServerPlayer> done) {
        GlobalPos key = GlobalPos.of(player.level().dimension(), at.immutable());
        Job job = JOBS.get(key);
        if (job == null || job.game != game || job.hard != Mth.clamp(hard, 0, 3) || job.level != player.serverLevel()) {
            if (job != null) close(job);
            JOBS.put(key, job = new Job(player.serverLevel(), at.immutable(), game, Mth.clamp(hard, 0, 3)));
        }
        if (job.ending >= 0) return;
        job.still = still;
        job.done = done;
        for (Job other : JOBS.values()) if (other != job) other.leave(player);
        job.there.add(player);
        job.send(player, RepairPayload.What.OPEN);
        Halcyon.LOGGER.info("CHECK repair {} {} opened by {}, {} there", game, job.hard, player.getScoreboardName(), job.there.size());
    }

    /** From nothing to the worst: how hard one is this far down (0 to 1), and the third of a floor's is harder than its first. */
    public static int hard(float depth, int which) {
        return Mth.clamp((int) (depth * 3 + Math.max(0, which) * .4f), 0, 3);
    }

    /** Takes it away from everybody and forgets how far they got. */
    public static void cancel(ServerLevel level, BlockPos at) {
        Job job = JOBS.remove(GlobalPos.of(level.dimension(), at.immutable()));
        if (job != null) close(job);
    }

    private static void close(Job job) {
        for (ServerPlayer player : job.there) job.send(player, RepairPayload.What.CLOSE);
        job.there.clear();
        job.holding.clear();
    }

    /** What a player's screen says they did. */
    public static void onTouch(RepairTouchPayload touch, IPayloadContext context) {
        context.enqueueWork(() -> { if (context.player() instanceof ServerPlayer player) touch(player, touch.id(), touch.part(), touch.value()); });
    }

    static void touch(ServerPlayer player, int id, int part, int value) {
        Job job = JOBS.values().stream().filter(j -> j.id == id && j.there.contains(player)).findFirst().orElse(null);
        if (job == null) return;
        if (part == RepairTouchPayload.LEAVE) {
            job.leave(player);
            return;
        }
        if (job.ending >= 0) return;
        if (job.puzzle instanceof Pressure) {
            boolean was = !job.holding.isEmpty();
            if (value == 1) job.holding.add(player.getUUID()); else job.holding.remove(player.getUUID());
            job.last = player;
            if (!was && value == 1) job.sound(SoundEvents.IRON_TRAPDOOR_OPEN, .5f, .7f);
            return;
        }
        Puzzle.Said said = job.puzzle.touch(part, value);
        if (said == Puzzle.Said.NOTHING) return;
        job.last = player;
        job.dirty = true;
        if (said == Puzzle.Said.WRONG) wrong(job);
        else switch (job.game) {
            case PIPES -> job.sound(SoundEvents.COPPER_GRATE_HIT, .8f, .6f + job.level.random.nextFloat() * .2f);
            case BREAKERS -> job.sound(SoundEvents.LEVER_CLICK, .8f, .7f);
            default -> { if (job.level.random.nextInt(3) == 0) job.sound(ModSounds.LAMP_TICK.get(), .25f, 1.6f); }
        }
    }

    /** It blows off or trips: loud, and it hurts a little. */
    private static void wrong(Job job) {
        Vec3 middle = Vec3.atCenterOf(job.at);
        boolean steam = job.game == Game.PRESSURE;
        job.sound(steam ? ModSounds.STEAM.get() : SoundEvents.IRON_DOOR_CLOSE, steam ? 1.6f : 1.2f, steam ? .9f : .6f);
        if (!steam) job.sound(ModSounds.LAMP_TICK.get(), 1.4f, .5f);
        job.level.sendParticles(steam ? ParticleTypes.CLOUD : ParticleTypes.ELECTRIC_SPARK, middle.x, middle.y, middle.z, steam ? 30 : 18, .35, .35, .35, steam ? .08 : .25);
        for (ServerPlayer player : List.copyOf(job.there)) {
            job.send(player, RepairPayload.What.WRONG);
            if (player.getHealth() > 3) player.hurt(steam ? job.level.damageSources().inFire() : job.level.damageSources().generic(), steam ? 2 : 1); // it never kills
        }
        Noise.emit(job.level, middle, steam ? 32 : 24, job.last);
        Halcyon.LOGGER.info("CHECK repair {} went wrong", job.game);
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (JOBS.isEmpty()) return;
        for (GlobalPos key : new ArrayList<>(JOBS.keySet())) {
            Job job = JOBS.get(key);
            if (job == null) continue; // one that was done may have called off others
            if (event.getServer().getLevel(key.dimension()) != job.level || job.ending < 0 && !job.still.getAsBoolean() || job.there.isEmpty() && job.ending < 0 && ++job.idle > KEPT) {
                JOBS.remove(key);
                close(job);
                continue;
            }
            for (ServerPlayer player : List.copyOf(job.there)) if (!stays(job, player)) {
                job.leave(player);
                if (!player.hasDisconnected()) job.send(player, RepairPayload.What.CLOSE);
            }
            if (job.ending >= 0) {
                if (--job.ending > 0) continue;
                JOBS.remove(key);
                close(job);
                if (job.last != null && job.still.getAsBoolean()) job.done.accept(job.last);
                continue;
            }
            if (job.there.isEmpty()) continue;
            job.idle = 0;
            if (job.puzzle instanceof Pressure p) {
                p.held = !job.holding.isEmpty();
                if (p.held && job.level.getGameTime() % 14 == 0) job.sound(ModSounds.STEAM.get(), .22f, 1.5f);
            }
            if (job.puzzle.tick() == Puzzle.Said.WRONG) wrong(job);
            boolean solved = job.puzzle.solved();
            if (job.dirty || solved || job.puzzle.lively()) for (ServerPlayer player : job.there) job.send(player, solved ? RepairPayload.What.DONE : RepairPayload.What.STATE);
            job.dirty = false;
            if (!solved) continue;
            job.ending = SHOWN;
            if (job.last == null) job.last = job.there.iterator().next();
            job.sound(ModSounds.TERMINAL_YES.get(), 1, .8f);
            Halcyon.LOGGER.info("CHECK repair {} {} solved by {}", job.game, job.hard, job.last.getScoreboardName());
        }
    }

    private static boolean stays(Job job, ServerPlayer player) {
        return player.isAlive() && !player.hasDisconnected() && !player.isRemoved() && player.level() == job.level && !player.isPassenger() && !player.isSpectator() && Prompts.calm(player)
                && player.getEyePosition().closerThan(Vec3.atCenterOf(job.at), REACH);
    }

    /** Whatever hits them, they see it at once. What the panel itself does to them has nobody behind it. */
    public static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().getEntity() == null) return;
        for (Job job : JOBS.values()) if (job.there.contains(player)) {
            job.leave(player);
            job.send(player, RepairPayload.What.CLOSE);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) for (Job job : JOBS.values()) job.leave(player);
    }

    public static void onStop(ServerStoppedEvent event) {
        JOBS.clear();
    }

    // ---- for the checks
    /** What would be right to touch next in the one that this player looks at, {part, value}, or null. */
    @javax.annotation.Nullable
    public static int[] hint(ServerPlayer player) {
        for (Job job : JOBS.values()) if (job.there.contains(player) && job.ending < 0) return job.puzzle.hint();
        return null;
    }

    /** A second player who is not really there touches the one that the first has open. */
    public static void help(ServerPlayer friend, ServerPlayer player) {
        for (Job job : JOBS.values()) if (job.there.contains(player)) {
            job.there.add(friend);
            int[] hint = job.puzzle.hint();
            if (hint != null) touch(friend, job.id, hint[0], hint[1]);
        }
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
