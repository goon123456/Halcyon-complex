package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.compat.GasMask;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.halcyon.entity.Fixture;
import com.halcyon.entity.Proctor;
import com.halcyon.entity.Taken;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Meltdown;
import com.halcyon.lift.Purge;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The floor that the {@link Proctor} keeps. Whoever comes out of the elevator is gassed and wakes up in a washroom without anything they had, and with something
 * round their head that opens when its clock has run out. The keys are in the bodies. Behind the washroom a box wants flesh, behind that is a ward with somebody
 * in it and three things to be found, and behind that are the lockers. The rooms are drawn in {@link TrialRooms}, and what people had is in {@link Belongings}.
 *
 * How far they have got is kept with the floor, one bit each. If nobody of them is left it begins again. Once somebody has opened a locker there is no more
 * gas until the layout changes.
 */
public final class Trials {
    static final int STEPS = 6;
    private static final int FREED = 1, PAID = 2, HEART = 4, EYE = 8, HAND = 16, OUT = 32, ALL = 63, ORGANS = HEART | EYE | HAND;
    private static final ResourceKey<DamageType> UNHINGED = type("unhinged"), TITHED = type("tithed");

    /** Ticks: what the clock on a head is set to, how long an arm has to be in a body, and how long nobody has to be there for it all to begin again. */
    /** On somebody whose head was not locked up on this floor. */
    private static final String ANYWHERE = "HalcyonHeadTrap";
    private static final int CLOCK = 1500, DIG = 84, DEEP = 100, NOBODY = 200;
    /** What the box wants from each of them, in bites, how much health one is, and how much it always leaves. */
    private static final int BITES = 5;
    private static final float BITE = 2, LEAVES = 4;

    private static ResourceKey<DamageType> type(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id(name));
    }

    /** What is not written down: after a restart the bodies hold something else. */
    private static final class Run {
        /** By where they lie, what is still in the bodies, and which of them have been emptied. */
        final Map<BlockPos, Item> holds = new HashMap<>();
        final Set<BlockPos> empty = new HashSet<>();
        final Map<BlockPos, Fixture> fixtures = new LinkedHashMap<>();
        @Nullable Proctor writer, hunter;
        int bed, nobody;
        float paid;
    }

    private static final Map<Annex.Place, Run> RUNS = new HashMap<>();

    /** Somebody with an arm in something. */
    private static final class Dig {
        Fixture in;
        long last;
        int done;
    }
    private static final Map<UUID, Dig> DIGS = new HashMap<>();
    private record Shut(ServerLevel level, BlockPos locker, long at) {}
    private static final List<Shut> SHUT = new ArrayList<>();

    private Trials() {}

    static void forget() {
        RUNS.clear();
        DIGS.clear();
        SHUT.clear();
    }

    // ------------------------------------------------------------------ where

    /** The floor, if it is this one. */
    @Nullable
    private static Annex.Place at(Entity who) {
        Annex.Place place = Annex.place(who.level(), who.blockPosition());
        return place != null && Theme.of(place.floor()).trials() ? place : null;
    }

    private static BlockPos corner(Annex.Place place) {
        return new BlockPos(Underground.middleX(place.id()) - TrialRooms.CAR_X, Underground.LEVEL, Underground.middleZ(place.epoch()) - TrialRooms.CAR_Z);
    }

    private static boolean in(TrialRooms.Box box, Entity who, BlockPos corner) {
        double y = who.getY() - corner.getY();
        return y > -2 && y < 6 && box.holds(who.getX() - corner.getX(), who.getZ() - corner.getZ());
    }

    private static boolean in(Entity who, BlockPos corner, TrialRooms.Box... boxes) {
        for (TrialRooms.Box box : boxes) if (in(box, who, corner)) return true;
        return false;
    }

    /** What has to be done before anybody can be where they are, or -1 for outside of it all. */
    private static int needs(Entity who, BlockPos corner) {
        if (in(who, corner, TrialRooms.WAKE)) return 0;
        if (in(who, corner, TrialRooms.TO_TOLL, TrialRooms.TOLL)) return FREED;
        if (in(who, corner, TrialRooms.TO_HALL, TrialRooms.HALL, TrialRooms.WARD)) return FREED | PAID;
        if (in(who, corner, TrialRooms.TO_LOCKERS, TrialRooms.LOCKERS, TrialRooms.DOWN, TrialRooms.CORRIDOR)) return FREED | PAID | ORGANS;
        return -1;
    }

    private static List<BlockPos> marks(Annex.Place place, String... kinds) {
        List<BlockPos> all = new ArrayList<>();
        for (Floor.Piece p : place.plan().floors.get(place.floor()).pieces()) if (p.name().equals("arrival")) for (Canvas.Mark mark : p.canvas().marks) if (List.of(kinds).contains(mark.kind())) all.add(place.real(p.at(mark.at())));
        return all;
    }

    /** Whether it still goes on where this is, and so nothing hurts whoever runs it. */
    public static boolean running(Entity who) {
        Annex.Place place = at(who);
        return place != null && !place.finished();
    }

    // ------------------------------------------------------------------ all the time

    static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        SHUT.removeIf(s -> {
            if (server.getLevel(s.level.dimension()) != s.level) return true;
            if (s.level.getGameTime() < s.at) return false;
            if (s.level.isLoaded(s.locker)) s.level.blockEvent(s.locker, s.level.getBlockState(s.locker).getBlock(), 1, 0);
            return true;
        });
        if (now % 40 == 13) Belongings.get(server).sweep(server);
        Map<Annex.Place, List<ServerPlayer>> floors = new HashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Annex.Place place = p.isSpectator() || !p.isAlive() ? null : at(p);
            if (place != null) floors.computeIfAbsent(place, k -> new ArrayList<>()).add(p);
            if (p.isAlive()) clock(p, place);
        }
        RUNS.entrySet().removeIf(e -> {
            if (floors.containsKey(e.getKey())) return false;
            boolean stale = server.getLevel(e.getKey().level().dimension()) != e.getKey().level();
            if (!stale && ++e.getValue().nobody < NOBODY) return false;
            if (!stale) begin(e.getKey(), e.getValue());
            return true;
        });
        floors.forEach((place, people) -> tick(place, RUNS.computeIfAbsent(place, k -> new Run()), people, now));
    }

    private static void tick(Annex.Place place, Run run, List<ServerPlayer> people, long now) {
        ServerLevel level = place.level();
        BlockPos corner = corner(place);
        boolean over = place.finished();
        if (now % 10 == 0) {
            furnish(place, run, over);
            doors(place, corner);
        }
        if (!over && now % 20 == 5) {
            Meltdown melt = Lifts.get(level.getServer()).melt(place.id());
            Purge purge = Lifts.get(level.getServer()).purge(place.id());
            if (melt != null && melt.running() || purge != null && purge.running()) { // there are worse things now, and nobody is to be shut in
                for (ServerPlayer p : people) unlock(p);
                finish(place);
                return;
            }
        }
        if (over) return;
        List<ServerPlayer> captives = people.stream().filter(p -> !p.isCreative() && (needs(p, corner) >= 0 || Taken.of(p) != null)).toList();
        run.nobody = captives.isEmpty() ? run.nobody + 1 : 0;
        if (run.nobody == NOBODY) begin(place, run);
        for (ServerPlayer p : people) {
            if (in(TrialRooms.CHAMBER, p, corner) && p.getZ() > corner.getZ() + TrialRooms.CHAMBER.z0() + 0.9 && Taken.can(p)) {
                if (captives.isEmpty() && place.done() != 0) begin(place, run);
                Taken.take(p, corner, GasMask.filters(p, 10), false);
            } else if (Taken.of(p) instanceof Taken t && t.state() == Taken.State.GAS) gas(level, corner, t);
        }
        if (now % 5 != 0) return;
        int done = place.done();
        for (ServerPlayer p : captives) if ((needs(p, corner) & ~done) > 0 && Taken.can(p)) Taken.take(p, corner, false, true); // the doors shut while they were away
        boolean awake = captives.stream().anyMatch(p -> Taken.of(p) == null), trapped = captives.stream().anyMatch(p -> p.getData(ModAttachments.JAW_TRAP) != 0 || Taken.of(p) != null);
        if ((done & FREED) == 0 && awake && !trapped) {
            place.mark(done |= FREED);
            level.playSound(null, corner.offset(8, 1, 38), ModSounds.TERMINAL_YES.get(), SoundSource.BLOCKS, 1.2f, 0.7f);
            check("everybody still there is free");
        }
        if (now % 20 == 0) hide(place, run, captives, corner);
        hunt(place, run, captives, corner);
    }

    /** From the beginning, for the next ones. */
    private static void begin(Annex.Place place, Run run) {
        if (run.hunter != null) run.hunter.discard();
        run.hunter = null;
        run.holds.clear();
        run.empty.clear();
        run.paid = 0;
        run.fixtures.values().forEach(f -> f.state(0));
        if (place.done() == 0 || place.finished()) return;
        place.mark(0);
        doors(place, corner(place));
        check("begins again");
    }

    private static void check(String what) {
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("CHECK trials: {}", what);
    }

    /** Everything that stands about, for as long as somebody is there. */
    private static void furnish(Annex.Place place, Run run, boolean over) {
        ServerLevel level = place.level();
        for (BlockPos at : marks(place, "cadaver")) stand(level, run, at, Fixture.Kind.CADAVER, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5), (at.getX() * 47 + at.getZ() * 91) % 360);
        for (BlockPos at : marks(place, "patient")) stand(level, run, at, Fixture.Kind.CADAVER, new Vec3(at.getX() + 1, at.getY() + 0.9, at.getZ() + 0.5), 90);
        for (BlockPos at : marks(place, "tithe")) stand(level, run, at, Fixture.Kind.TITHE, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.98), 180);
        for (BlockPos at : marks(place, "scale")) stand(level, run, at, Fixture.Kind.SCALE, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.35), 0);
        int organs = (place.done() & ORGANS) / HEART;
        for (Fixture f : run.fixtures.values()) if (f.kind() == Fixture.Kind.SCALE) f.state(organs);
        if (over || run.hunter != null && run.hunter.isAlive() || level.getDifficulty() == Difficulty.PEACEFUL) {
            if (run.writer != null) run.writer.discard();
            run.writer = null;
        } else if (run.writer == null || run.writer.isRemoved()) for (BlockPos at : marks(place, "glass")) if (level.isLoaded(at)) run.writer = Proctor.put(level, Vec3.atBottomCenterOf(at), Direction.EAST.toYRot(), true);
    }

    private static void stand(ServerLevel level, Run run, BlockPos mark, Fixture.Kind kind, Vec3 at, float yaw) {
        Fixture f = run.fixtures.get(mark);
        if (f != null && !f.isRemoved() || !level.isLoaded(mark)) return;
        f = new Fixture(ModEntities.FIXTURE.get(), level).is(kind);
        f.moveTo(at.x, at.y, at.z, yaw, 0);
        if (run.empty.contains(mark)) f.state(1);
        level.addFreshEntity(f);
        run.fixtures.put(mark, f);
    }

    private static void doors(Annex.Place place, BlockPos corner) {
        int done = place.done();
        door(place, corner.offset(8, 0, 39), (done & FREED) != 0);
        door(place, corner.offset(16, 0, 46), (done & PAID) != 0);
        door(place, corner.offset(42, 0, 41), (done & ORGANS) == ORGANS);
        door(place, corner.offset(31, 0, 17), done == ALL);
        door(place, corner.offset(TrialRooms.W, 0, TrialRooms.D / 2), done == ALL);
    }

    private static void door(Annex.Place place, BlockPos middle, boolean open) {
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1)))
            if (place.level().isLoaded(at) && place.level().getBlockEntity(at) instanceof SlidingDoorEntity door) door.set(open);
    }

    // ------------------------------------------------------------------ the gas

    /** Out of the vents and over the floor. client/TrialView does the rest for whoever breathes it. */
    private static void gas(ServerLevel level, BlockPos corner, Taken t) {
        int age = (int) t.age(0);
        if (age < Taken.HISS) return;
        if ((age - Taken.HISS) % 44 == 0 && age < 190) level.playSound(null, corner.offset(24, 3, 20), ModSounds.TRIAL_GAS.get(), SoundSource.BLOCKS, 1.3f, 1);
        if (age % 3 == 0) for (int[] vent : TrialRooms.VENTS)
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, corner.getX() + vent[0] + 0.5, corner.getY() + 3.1, corner.getZ() + vent[1] + (vent[1] > 15 ? 0.6 : 0.4), 0, 0.02 - 0.04 * level.random.nextFloat(), -0.09, vent[1] > 15 ? -0.09 : 0.09, 1);
        if (age % 4 == 0) puff(level, new Vec3(corner.getX() + 24.5, corner.getY() + 0.4, corner.getZ() + 17), 2, 4.2);
    }

    public static void puff(ServerLevel level, Vec3 at, int many, double wide) {
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y, at.z, many, wide * 0.7, 0.2, wide * 0.4, 0.008);
    }

    /** They have gone under: everything they have is put away, and they wake up somewhere else. Null if that cannot be. */
    @Nullable
    public static Vec3 asleep(ServerPlayer who) {
        Annex.Place place = at(who);
        if (place == null || place.finished()) return null;
        Belongings.get(who.server).take(who, place);
        who.setData(ModAttachments.JAW_TRAP, CLOCK);
        who.setHealth(Math.max(who.getHealth(), Math.min(who.getMaxHealth(), 16))); // it wants them awake for this
        who.getFoodData().setFoodLevel(Math.max(who.getFoodData().getFoodLevel(), 14));
        who.clearFire();
        Run run = RUNS.computeIfAbsent(place, k -> new Run());
        int[] bed = TrialRooms.BEDS[run.bed++ % TrialRooms.BEDS.length];
        BlockPos corner = corner(place);
        check(who.getGameProfile().getName() + " is under, " + Belongings.get(who.server).count(who.getUUID()) + " things put away");
        return new Vec3(corner.getX() + bed[0] + (bed[2] > 0 ? 0.35 : 0.65), corner.getY(), corner.getZ() + bed[1] + 0.5);
    }

    /** Which way somebody looks who wakes up there: away from the wall. */
    public static float faces(Vec3 at) {
        double x = at.x - Underground.middleX(Underground.id(at.x)) + TrialRooms.CAR_X;
        return x < 8 ? Direction.EAST.toYRot() : Direction.WEST.toYRot();
    }

    // ------------------------------------------------------------------ what is round their heads

    private static void clock(ServerPlayer p, @Nullable Annex.Place place) {
        int left = p.getData(ModAttachments.JAW_TRAP);
        if (left == 0 || Taken.of(p) != null) return;
        if (left > 0 && (p.isCreative() || !p.getPersistentData().getBoolean(ANYWHERE) && (place == null || place.finished()))) { // they are not there any more, whoever got them out
            p.setData(ModAttachments.JAW_TRAP, 0);
            return;
        }
        if (left < 0) {
            if (left == -9) {
                p.setData(ModAttachments.JAW_TRAP, -10);
                p.invulnerableTime = 0;
                p.hurt(new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(UNHINGED)), Float.MAX_VALUE);
                p.getPersistentData().remove(ANYWHERE);
                if (p.isAlive()) p.setData(ModAttachments.JAW_TRAP, 0);
            } else p.setData(ModAttachments.JAW_TRAP, left - 1);
            return;
        }
        int every = left > 900 ? 20 : left > 400 ? 10 : left > 120 ? 5 : 2;
        if (p.tickCount % every == 0) p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.TRIAL_TICK.get(), SoundSource.PLAYERS, left > 400 ? 0.45f : 0.8f, left > 120 ? 1 : 1.25f);
        if (p.tickCount % 5 != 0) return;
        left = Math.max(0, left - 5);
        if (left > 0) {
            p.setData(ModAttachments.JAW_TRAP, left);
            return;
        }
        p.setData(ModAttachments.JAW_TRAP, -1);
        p.stopUsingItem();
        sound(p, ModSounds.TRIAL_SNAP.get(), 2.2f);
        sound(p, ModSounds.GORE_CRUNCH.get(), 2);
        Vec3 face = p.getEyePosition().add(p.getLookAngle().scale(0.2));
        Blood.hit(p, face, new Vec3(0, 0.4, 0), 40, Blood.Style.BURST);
        Blood.burst(p.serverLevel(), face, p.getLookAngle().add(0, 0.3, 0), 26, Blood.Kind.RED);
        PacketDistributor.sendToPlayer(p, new GorePayload(0.8f));
        check(p.getGameProfile().getName() + " was too late");
    }

    /** Round somebody's head, wherever they are. See surgeon/HeadTrapItem.java. */
    public static void shut(ServerPlayer who, int ticks) {
        who.getPersistentData().putBoolean(ANYWHERE, true);
        who.setData(ModAttachments.JAW_TRAP, ticks);
        sound(who, ModSounds.TRIAL_LOCK.get(), 1.4f);
    }

    public static void open(ServerPlayer who) {
        unlock(who);
    }

    /** Somebody has turned a key in it. */
    static void unlock(ServerPlayer who) {
        if (who.getData(ModAttachments.JAW_TRAP) <= 0) return;
        who.getPersistentData().remove(ANYWHERE);
        who.setData(ModAttachments.JAW_TRAP, 0);
        sound(who, ModSounds.TRIAL_UNLOCK.get(), 1.4f);
        check(who.getGameProfile().getName() + " is out of it");
    }

    private static void sound(Entity at, SoundEvent sound, float loud) {
        at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound, SoundSource.PLAYERS, loud, 0.95f + at.level().random.nextFloat() * 0.1f);
    }

    // ------------------------------------------------------------------ what is in the bodies

    private static final int[] BITS = {HEART, EYE, HAND};
    private static Item organ(int i) { return (i == 0 ? ModItems.TRIAL_HEART : i == 1 ? ModItems.TRIAL_EYE : ModItems.TRIAL_HAND).get(); }

    /** Whatever is wanted and is nowhere to be found is put into another body: a key for everybody who still needs one, and what is missing on the table. */
    private static void hide(Annex.Place place, Run run, List<ServerPlayer> captives, BlockPos corner) {
        long locked = captives.stream().filter(TrapKeyItem::trapped).count();
        long keys = there(place, run, captives, corner, ModItems.TRAP_KEY.get());
        for (; keys < locked; keys++) hide(place, run, "cadaver", ModItems.TRAP_KEY.get());
        for (int i = 0; i < 3; i++) if ((place.done() & BITS[i]) == 0 && there(place, run, captives, corner, organ(i)) == 0) hide(place, run, "patient", organ(i));
    }

    private static long there(Annex.Place place, Run run, List<ServerPlayer> captives, BlockPos corner, Item item) {
        long n = run.holds.values().stream().filter(i -> i == item).count();
        for (ServerPlayer p : captives) n += p.getInventory().countItem(item);
        n += place.level().getEntitiesOfClass(ItemEntity.class, new AABB(corner).expandTowards(TrialRooms.W, 6, TrialRooms.D), e -> e.getItem().is(item)).size();
        return n;
    }

    private static void hide(Annex.Place place, Run run, String kind, Item item) {
        List<BlockPos> all = marks(place, kind);
        Collections.shuffle(all, new java.util.Random(place.level().random.nextLong()));
        BlockPos in = all.stream().filter(at -> !run.holds.containsKey(at) && !run.empty.contains(at)).findFirst().or(() -> all.stream().filter(at -> !run.holds.containsKey(at)).findFirst()).orElse(null);
        if (in == null) return;
        run.empty.remove(in);
        if (run.fixtures.get(in) instanceof Fixture f) f.state(0);
        run.holds.put(in, item);
        check(item + " is in " + in.toShortString());
    }

    /** A hand on one of them. As long as the button is held this comes every few ticks. */
    public static void touch(Fixture f, ServerPlayer who) {
        Annex.Place place = at(f);
        Run run = place == null ? null : RUNS.get(place);
        if (run == null || Taken.of(who) != null || com.halcyon.hunt.Down.is(who)) return;
        long now = f.level().getGameTime();
        Dig dig = DIGS.computeIfAbsent(who.getUUID(), k -> new Dig());
        if (dig.in != f) {
            dig.in = f;
            dig.done = 0;
            dig.last = now - 100;
        }
        int since = (int) Math.min(now - dig.last, 100);
        if (since == 0) return;
        dig.last = now;
        int more = since <= 9 ? since : 1;
        switch (f.kind()) {
            case CADAVER -> dig(place, run, f, who, dig, more);
            case TITHE -> tithe(place, run, f, who, dig, more);
            case SCALE -> put(place, f, who);
        }
    }

    private static void dig(Annex.Place place, Run run, Fixture f, ServerPlayer who, Dig dig, int more) {
        BlockPos mark = run.fixtures.entrySet().stream().filter(e -> e.getValue() == f).map(Map.Entry::getKey).findFirst().orElse(null);
        if (mark == null) return;
        ServerLevel level = place.level();
        Vec3 hole = f.position().add(0, 0.3, 0);
        int before = dig.done;
        if (run.empty.contains(mark)) { // there is nothing left in it but what belongs there
            if (more > 6 || level.random.nextInt(3) == 0) level.playSound(null, hole.x, hole.y, hole.z, ModSounds.TRIAL_DIG.get(), SoundSource.PLAYERS, 0.5f, 1.2f);
            return;
        }
        boolean ward = mark.getX() - corner(place).getX() >= TrialRooms.HALL.x0();
        int whole = ward ? DEEP : DIG;
        dig.done += more;
        if (before / 14 != dig.done / 14 || before == 0) {
            level.playSound(null, hole.x, hole.y, hole.z, ModSounds.TRIAL_DIG.get(), SoundSource.PLAYERS, 1, 0.9f + level.random.nextFloat() * 0.2f);
            Blood.burst(level, hole, new Vec3(level.random.nextGaussian() * 0.2, 0.5, level.random.nextGaussian() * 0.2), 5, Blood.Kind.RED);
            if (ward) Noise.emit(level, hole, 9, who);
        }
        f.state(Math.min(0.95f, dig.done / (float) whole));
        if (dig.done < whole) return;
        dig.done = 0;
        run.empty.add(mark);
        f.state(1);
        Item found = run.holds.remove(mark);
        level.playSound(null, hole.x, hole.y, hole.z, ModSounds.ENDING_SQUELCH.get(), SoundSource.PLAYERS, 1.2f, found == null ? 0.8f : 1.1f);
        check(who.getGameProfile().getName() + " finds " + found);
        if (found == null) return;
        ItemStack stack = new ItemStack(found);
        if (who.getMainHandItem().isEmpty()) who.setItemInHand(InteractionHand.MAIN_HAND, stack);
        else if (!who.getInventory().add(stack)) who.drop(stack, false);
    }

    // ------------------------------------------------------------------ the box, and the table

    /** It takes from everybody who puts a hand in, as long as they leave it there, but it does not kill them. With almost nothing left in somebody it takes its time. */
    private static void tithe(Annex.Place place, Run run, Fixture f, ServerPlayer who, Dig dig, int more) {
        if ((place.done() & PAID) != 0) return;
        ServerLevel level = place.level();
        BlockPos corner = corner(place);
        Vec3 hole = f.position().add(0, 1.18, -0.3);
        boolean dry = who.getHealth() + who.getAbsorptionAmount() <= LEAVES + 0.5f;
        int whole = dry ? 50 : 16;
        if (dig.done == 0) level.playSound(null, hole.x, hole.y, hole.z, ModSounds.TRIAL_LOCK.get(), SoundSource.BLOCKS, 1, 1.3f);
        if ((dig.done += more) < whole) return;
        dig.done = 1;
        if (!dry) {
            float harm = Math.min(BITE, who.getHealth() + who.getAbsorptionAmount() - LEAVES);
            who.invulnerableTime = 0;
            who.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TITHED)), harm);
            Blood.hit(who, hole, new Vec3(0, -0.3, -0.2), 10, Blood.Style.CUT);
            PacketDistributor.sendToPlayer(who, new GorePayload(0.15f));
        }
        level.playSound(null, hole.x, hole.y, hole.z, ModSounds.TRIAL_GRIND.get(), SoundSource.BLOCKS, 1.4f, 0.95f + level.random.nextFloat() * 0.1f);
        long people = Math.max(1, level.players().stream().filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && place.equals(at(p)) && needs(p, corner) >= 0).count());
        run.paid += 1f / (BITES * Math.min(4, people));
        f.state(Math.min(1, run.paid));
        if (run.paid < 0.999f) return;
        place.mark(place.done() | PAID);
        level.playSound(null, hole.x, hole.y, hole.z, ModSounds.TRIAL_UNLOCK.get(), SoundSource.BLOCKS, 1.6f, 0.7f);
        check("the box is full");
    }

    private static void put(Annex.Place place, Fixture f, ServerPlayer who) {
        for (int i = 0; i < 3; i++) for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = who.getItemInHand(hand);
            if (!held.is(organ(i)) || (place.done() & BITS[i]) != 0) continue;
            held.shrink(1);
            place.mark(place.done() | BITS[i]);
            f.state((place.done() & ORGANS) / HEART);
            Vec3 at = f.position().add(-0.46 + 0.46 * i, 1.15, 0.2);
            f.level().playSound(null, at.x, at.y, at.z, ModSounds.TRIAL_SPIKE.get(), SoundSource.BLOCKS, 1.4f, 1);
            Blood.burst(place.level(), at, new Vec3(0, 0.4, 0.1), 8, Blood.Kind.RED);
            Noise.emit(place.level(), at, 16, who);
            check("on the table: " + (place.done() & ORGANS) / HEART);
            return;
        }
    }

    // ------------------------------------------------------------------ whoever runs it

    /** As soon as somebody is in the ward it comes in at the other end. */
    private static void hunt(Annex.Place place, Run run, List<ServerPlayer> captives, BlockPos corner) {
        ServerLevel level = place.level();
        List<ServerPlayer> there = captives.stream().filter(p -> in(p, corner, TrialRooms.HALL, TrialRooms.WARD)).toList();
        if (run.hunter != null && !run.hunter.isRemoved()) {
            if (level.getDifficulty() == Difficulty.PEACEFUL) run.hunter.discard();
            return;
        }
        run.hunter = null;
        if (there.isEmpty() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        BlockPos from = marks(place, "proctor").stream().filter(at -> level.isPositionEntityTicking(at))
                .max(java.util.Comparator.comparingDouble(at -> there.stream().mapToDouble(p -> p.distanceToSqr(Vec3.atBottomCenterOf(at))).min().orElse(0))).orElse(null);
        if (from == null) return;
        run.hunter = Proctor.put(level, Vec3.atBottomCenterOf(from), level.random.nextFloat() * 360, false);
        if (run.writer != null) run.writer.discard();
        run.writer = null;
        level.playSound(null, from, ModSounds.CELL_DOOR_STOP.get(), SoundSource.HOSTILE, 2, 0.6f);
        check("it comes in at " + from.toShortString());
    }

    /** Where it goes next on its round: beside one of the beds. */
    @Nullable
    public static Vec3 round(Proctor it) {
        Annex.Place place = at(it);
        if (place == null) return null;
        List<BlockPos> beds = marks(place, "patient");
        beds.removeIf(b -> b.closerThan(it.blockPosition(), 5));
        if (beds.isEmpty()) return null;
        BlockPos bed = beds.get(it.getRandom().nextInt(beds.size()));
        for (int side : it.getRandom().nextBoolean() ? new int[] {1, -1} : new int[] {-1, 1}) {
            BlockPos at = bed.south(side);
            if (it.level().getBlockState(at).isAir() && it.level().getBlockState(at.above()).isAir()) return Vec3.atBottomCenterOf(at);
        }
        return null;
    }

    // ------------------------------------------------------------------ the lockers

    /** Their things are in whichever they open. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer who) || event.getHand() != InteractionHand.MAIN_HAND) return;
        Annex.Place place = Annex.place(who.level(), event.getPos());
        if (place == null || !Theme.of(place.floor()).trials() || !(who.level().getBlockState(event.getPos()).getBlock() instanceof Storage.Locker)) return;
        BlockPos corner = corner(place);
        if (!TrialRooms.LOCKERS.holds(event.getPos().getX() - corner.getX(), event.getPos().getZ() - corner.getZ())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        StorageEntity box = Lodgings.at(who.level(), event.getPos());
        if (box == null) return;
        who.swing(InteractionHand.MAIN_HAND, true);
        place.level().blockEvent(box.getBlockPos(), box.getBlockState().getBlock(), 1, 1);
        SHUT.add(new Shut(place.level(), box.getBlockPos(), place.level().getGameTime() + 70));
        place.level().playSound(null, box.getBlockPos(), ModSounds.LOCKER_OPEN.get(), SoundSource.BLOCKS, 0.8f, 1);
        if (Belongings.get(who.server).give(who)) {
            who.playNotifySound(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 1, 0.9f);
            check(who.getGameProfile().getName() + " has everything back");
        }
        if (!who.isCreative() && !place.finished()) finish(place);
    }

    /** It is over: every door stands open, and the one who ran it can be hurt like anybody else. */
    private static void finish(Annex.Place place) {
        place.mark(ALL);
        doors(place, corner(place));
        Run run = RUNS.get(place);
        if (run != null && run.hunter != null && run.hunter.isAlive()) {
            ServerPlayer near = (ServerPlayer) place.level().getNearestPlayer(run.hunter, 60);
            if (near != null) run.hunter.hear(near.position(), 1, near);
        }
        check("over");
    }

    // ------------------------------------------------------------------ for commands

    /** halcyon trial: how it stands. trial gear [PLAYERS]: gives them back what was taken, wherever they are. The others are for trying it out. */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("trial").executes(c -> report(c.getSource().getPlayerOrException()))
                .then(Commands.literal("gear").executes(c -> gear(List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> gear(EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("skip").executes(c -> skip(c.getSource().getPlayerOrException())))
                .then(Commands.literal("clock").then(Commands.argument("ticks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 6000)).executes(c -> {
                    c.getSource().getPlayerOrException().setData(ModAttachments.JAW_TRAP, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "ticks"));
                    return 1;
                })))
                .then(Commands.literal("goto").then(Commands.argument("x", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg()).then(Commands.argument("z", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg()).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Annex.Place place = at(p);
                    if (place == null) return 0;
                    BlockPos corner = corner(place);
                    p.teleportTo(corner.getX() + com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "x"), corner.getY(), corner.getZ() + com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "z"));
                    return 1;
                }))))
                .then(Commands.literal("find").executes(c -> find(c.getSource().getPlayerOrException())));
    }

    private static int gear(java.util.Collection<ServerPlayer> people) {
        int n = 0;
        for (ServerPlayer p : people) if (Belongings.get(p.server).give(p)) n++;
        return n;
    }

    /** The next thing they would have to do is done. */
    private static int skip(ServerPlayer p) {
        Annex.Place place = at(p);
        if (place == null) return 0;
        int done = place.done();
        if ((done & FREED) == 0) for (ServerPlayer other : place.level().players()) unlock(other);
        else place.mark((done & PAID) == 0 ? done | PAID : done | ORGANS);
        return 1;
    }

    /** Before the nearest body that has something in it, looking at it. */
    private static int find(ServerPlayer p) {
        Annex.Place place = at(p);
        Run run = place == null ? null : RUNS.get(place);
        if (run == null) return 0;
        BlockPos corner = corner(place);
        boolean ward = (place.done() & PAID) != 0;
        Iterator<BlockPos> all = run.holds.keySet().stream().filter(at -> ward == at.getX() - corner.getX() >= TrialRooms.HALL.x0()).sorted(java.util.Comparator.comparingDouble(at -> at.distSqr(p.blockPosition()))).iterator();
        while (all.hasNext()) {
            Fixture f = run.fixtures.get(all.next());
            if (f == null) continue;
            for (Vec3 off : new Vec3[] {new Vec3(0, 0, 1.3), new Vec3(0, 0, -1.3), new Vec3(1.3, 0, 0), new Vec3(-1.3, 0, 0)}) {
                Vec3 to = new Vec3(f.getX() + off.x, corner.getY(), f.getZ() + off.z), look = f.position().add(0, 0.25, 0).subtract(to.add(0, p.getEyeHeight(), 0));
                if (!place.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(to).deflate(0.01))) continue;
                p.connection.teleport(to.x, to.y, to.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
                return 1;
            }
        }
        return 0;
    }

    private static int report(ServerPlayer p) {
        Annex.Place place = at(p);
        Run run = place == null ? null : RUNS.get(place);
        Halcyon.LOGGER.info("CHECK trial done {} clock {} kept {} carries {} hunter {} holds {} doors {}", place == null ? "-" : Integer.toBinaryString(place.done()), p.getData(ModAttachments.JAW_TRAP), Belongings.get(p.server).count(p.getUUID()),
                p.getInventory().items.stream().filter(s -> !s.isEmpty()).count() + p.getInventory().armor.stream().filter(s -> !s.isEmpty()).count() + p.getInventory().offhand.stream().filter(s -> !s.isEmpty()).count(),
                run == null || run.hunter == null ? "none" : run.hunter.state() + " " + Math.round(run.hunter.distanceTo(p)) + " away, " + Math.round(run.hunter.getHealth()), run == null ? 0 : run.holds.size(),
                place == null ? "-" : opened(place));
        return 1;
    }

    private static String opened(Annex.Place place) {
        StringBuilder s = new StringBuilder();
        BlockPos corner = corner(place);
        for (BlockPos middle : new BlockPos[] {corner.offset(8, 0, 39), corner.offset(16, 0, 46), corner.offset(42, 0, 41), corner.offset(31, 0, 17), corner.offset(TrialRooms.W, 0, TrialRooms.D / 2)}) {
            char is = '?';
            for (BlockPos at : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) if (place.level().getBlockEntity(at) instanceof SlidingDoorEntity door) is = door.opening() ? 'o' : 'x';
            s.append(is);
        }
        return s.toString();
    }
}
