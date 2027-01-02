package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.StorageEntity;
import com.halcyon.entity.Fallen;
import com.halcyon.entity.Surgery;
import com.halcyon.facility.Canvas;
import com.halcyon.facility.PracticeRooms;
import com.halcyon.facility.Underground;
import com.halcyon.hunt.Down;
import com.halcyon.lift.Lifts.Phase;
import com.halcyon.lift.Lifts.Shaft;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

/**
 * A floor that is an operator's own, for whoever wants to be the surgeon: see {@link PracticeRooms}. It is there only while they keep it: once they
 * have said so, and for as long as they are in this lift's Annex. Until then no lift knows of it. When they go, its lamps fail from the far end, and
 * everybody in it is back where they came from, with what they had; what lay on the floor lies before the lift above ground.
 * It has a world of its own that has always been there, and belongs to no layout, so it is the same one every time.
 */
public final class Practice {
    static final int STOP = -50;
    /** There are more worlds for floors than there are floors: this is the last of them. */
    static final int FLOOR = 31;
    /** Goes up if the rooms are drawn in another way and have to be built again. What is in the boxes is lost with that. */
    private static final int DRAWN = 2;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("halcyon_practice", Comparator.comparingLong(ChunkPos::toLong));
    private static final int NEAR = 5;
    /** As it ends: how long the lamps take, how long a surgery or a ride may hold it up at most, when everybody is out, and when it is gone. */
    private static final int DYING = 160, HELD = 1600, SWEPT = 30, GONE = 50;
    /** Of the way in the dark: when somebody is moved, when they see again, and when it is over. */
    private static final int MOVED = 20, SEES = 60, OVER = 70;
    private static final String FROM = "HalcyonPractice";

    private enum State { SHUT, MAKING, OPEN, CLOSING }

    private final Shaft shaft;
    private int drawn;

    // not kept: after a restart it is shut, and whoever wakes up in it is brought out
    private State state = State.SHUT;
    private int time, held;
    @Nullable private UUID host;
    private String name = "";
    /** The gate has been opened by whoever may, and stays open: until then nobody else leaves. */
    private boolean out;
    /** The next ride with somebody in it ends here, wherever it was sent. */
    private boolean admits;
    /** That is what the ride under way does, and where it was sent. */
    boolean lured;
    int next = Lifts.NONE;
    /** Where the car was before it came here, and in which layout. */
    private int home = Lifts.TOP, homeEpoch;
    private final Map<UUID, Passage> passages = new HashMap<>();
    @Nullable private Canvas canvas;

    /** Somebody on their way in or out, in the dark. to: null for wherever they came from. */
    private static final class Passage {
        int time;
        final boolean in;
        Passage(boolean in) { this.in = in; }
    }

    Practice(Shaft shaft) {
        this.shaft = shaft;
    }

    boolean open() { return state == State.OPEN; }
    /** Everybody is being brought out. */
    boolean clearing() { return state == State.CLOSING && time > DYING; }

    @Nullable
    private ServerLevel level(MinecraftServer server) { return server.getLevel(Lift.floor(FLOOR)); }

    @Nullable
    Lift car(MinecraftServer server) {
        ServerLevel level = level(server);
        return level == null ? null : new Lift(level, new BlockPos(Underground.middleX(shaft.id), Underground.LEVEL, Underground.middleZ(0)), shaft.facing);
    }

    List<ServerPlayer> people(MinecraftServer server) {
        ServerLevel level = level(server);
        return level == null ? List.of() : level.getPlayers(p -> p.isAlive() && !p.isSpectator() && Underground.id(p.getX()) == shaft.id);
    }

    public static boolean on(Level level) { return Lift.index(level) == FLOOR; }

    @Nullable
    private static Practice here(ServerPlayer who) { return on(who.level()) ? under(who) : null; }

    /** Whether they are what is to be killed there: they keep the floor, are on it, and can be hurt. */
    public static boolean mob(ServerPlayer who) {
        Practice it = here(who);
        return it != null && who.getUUID().equals(it.host) && (it.state == State.OPEN || it.state == State.CLOSING) && !who.isCreative() && !who.isSpectator();
    }

    // ---- the gate
    /** Nobody rides away from there before the gate has been opened, except operators. */
    boolean leaves(@Nullable net.minecraft.world.entity.player.Player who) { return out || who != null && who.hasPermissions(2); }

    public static boolean passes(net.minecraft.world.entity.player.Player who) {
        return who.hasPermissions(2) || who.getInventory().hasAnyMatching(s -> s.is(ModItems.EXIT_KEYCARD));
    }

    /** Its terminal has been used by somebody who may. A keycard stays in it. */
    public static void gate(net.minecraft.world.entity.player.Player by, com.halcyon.deco.SlidingDoorEntity gate) {
        if (!(by instanceof ServerPlayer who) || !(here(who) instanceof Practice it) || it.state != State.OPEN) return;
        boolean keeps = who.hasPermissions(2);
        if (it.out && !keeps) return;
        it.out = !it.out;
        if (!keeps) {
            take(who, 1);
            if (who.server.getPlayerList().getPlayer(it.host) instanceof ServerPlayer host) host.displayClientMessage(say("out", who.getScoreboardName()), true);
        }
        gate.set(it.out);
        Halcyon.LOGGER.info("PRACTICE the gate of lift {} is {} by {}", it.shaft.id, it.out ? "opened" : "shut", who.getScoreboardName());
    }

    /** Takes keycards off them. */
    private static int take(ServerPlayer who, int most) {
        return who.getInventory().clearOrCountMatchingItems(s -> s.is(ModItems.EXIT_KEYCARD), most, who.inventoryMenu.getCraftSlots());
    }

    /** It lets in whoever comes from the lift, and nobody back out. */
    private void watch(Lift car) {
        com.halcyon.deco.SlidingDoorEntity gate = gateOf(car);
        if (gate == null) return;
        net.minecraft.world.phys.AABB before = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(real(car, new BlockPos(14, 0, 0)), real(car, new BlockPos(30, 3, PracticeRooms.GATE - 1)));
        boolean comes = !car.level().getEntitiesOfClass(ServerPlayer.class, before, p -> p.isAlive() && !p.isSpectator()).isEmpty();
        gate.set(out || comes);
    }

    @Nullable
    private static com.halcyon.deco.SlidingDoorEntity gateOf(Lift car) {
        for (int i = -1; i <= 1; i++) if (car.level().getBlockEntity(real(car, new BlockPos(PracticeRooms.MIDDLE + i, 0, PracticeRooms.GATE))) instanceof com.halcyon.deco.SlidingDoorEntity d) return d;
        return null;
    }

    /** The one who keeps it has been killed: what is left is the keycard. They are out of there, and can come back in. */
    void killed(ServerPlayer who) {
        ServerLevel level = who.serverLevel();
        card(level, who.position().add(0, 0.5, 0));
        com.halcyon.blood.Blood.burst(level, who.position().add(0, 1, 0), new Vec3(0, 0.4, 0), 40, com.halcyon.blood.Blood.Kind.RED);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, who.getX(), who.getY() + 1, who.getZ(), 24, 0.3, 0.6, 0.3, 0.02);
        level.playSound(null, who.blockPosition(), ModSounds.ENDING_SCREAM.get(), SoundSource.PLAYERS, 2.4f, 0.7f);
        who.removeAllEffects();
        who.clearFire();
        com.halcyon.infection.Infection.set(who, 0);
        tell(who, LiftPayload.Step.DARK);
        back(who.server, who);
        Passage way = new Passage(false);
        way.time = MOVED;
        passages.put(who.getUUID(), way);
        who.sendSystemMessage(say("killed"));
        Halcyon.LOGGER.info("PRACTICE {} has been killed on the floor of lift {}", who.getScoreboardName(), shaft.id);
    }

    private static void card(ServerLevel level, Vec3 at) {
        ItemEntity card = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(ModItems.EXIT_KEYCARD.get()));
        card.setDefaultPickUpDelay();
        card.setUnlimitedLifetime();
        card.setInvulnerable(true);
        level.addFreshEntity(card);
    }

    /** Whoever logs off there leaves the keycard to the others. */
    static void left(ServerPlayer who) {
        Practice it = here(who);
        if (it == null) return;
        int had = take(who, -1);
        if (had > 0 && it.state == State.OPEN) card(who.serverLevel(), who.position().add(0, 0.5, 0));
    }

    private Canvas canvas() {
        if (canvas == null) canvas = PracticeRooms.draw();
        return canvas;
    }

    /** From the drawing to the world. */
    private static BlockPos real(Lift car, Vec3i drawn) {
        return car.at(0, 0, 4).offset(new BlockPos(drawn).offset(-PracticeRooms.MIDDLE, 0, 0).rotate(Stray.turned(car.facing())));
    }

    // ---- what its keeper says
    /** The one of the lift whose Annex somebody is in, or null above ground. */
    @Nullable
    static Practice under(ServerPlayer player) {
        if (!Lift.below(player.level())) return null;
        Lifts all = Lifts.get(player.server);
        int id = Underground.id(player.getX());
        return id >= 0 && id < all.shafts.size() ? all.shafts.get(id).practice : null;
    }

    private static Component say(String what, Object... with) { return Component.translatable("halcyon.practice." + what, with); }

    /** @return what came of it, and whether it worked */
    public record Answer(boolean good, Component text) {}
    private static Answer yes(String what, Object... with) { return new Answer(true, say(what, with)); }
    private static Answer no(String what, Object... with) { return new Answer(false, say(what, with)); }

    public static Answer open(ServerPlayer by) {
        Practice it = under(by);
        if (it == null) return no("not_below");
        if (it.shaft.melt.running() || it.shaft.purge.running()) return no("ending");
        if (it.state == State.CLOSING) return no("closing");
        if (it.state != State.SHUT) return by.getUUID().equals(it.host) ? no("open") : no("kept", it.name);
        Lift car = it.car(by.server);
        if (car == null) return no("no_world");
        it.state = State.MAKING;
        it.time = 0;
        it.host = by.getUUID();
        it.name = by.getScoreboardName();
        it.admits = it.lured = it.out = false;
        it.next = Lifts.NONE;
        it.ticket(car, true);
        Halcyon.LOGGER.info("PRACTICE of lift {} is opened by {}", it.shaft.id, it.name);
        return yes("opened");
    }

    public static Answer close(ServerPlayer by) {
        Practice it = under(by);
        if (it == null) return no("not_below");
        if (it.state != State.OPEN) return no(it.state == State.SHUT ? "shut" : "closing");
        it.end("told to by " + by.getScoreboardName());
        return yes("closes");
    }

    public static Answer admit(ServerPlayer by) {
        Practice it = under(by);
        if (it == null) return no("not_below");
        if (it.state != State.OPEN) return no("shut");
        it.admits = !it.admits;
        return yes(it.admits ? "admits" : "admits_not");
    }

    /** Straight to the study, or back to where they were. */
    public static Answer go(ServerPlayer by) {
        Practice it = under(by);
        if (it == null) return no("not_below");
        if (it.state != State.OPEN) return no("shut");
        if (!by.isAlive() || by.isPassenger() || Down.is(by) || it.passages.containsKey(by.getUUID())) return no("not_now");
        boolean in = Lift.index(by.level()) != FLOOR;
        if (in) remember(by, by.serverLevel(), by.position());
        it.passages.put(by.getUUID(), new Passage(in));
        return yes(in ? "goes_in" : "goes_out");
    }

    // ---- rides
    /** Where a ride ends: where it was sent, or here. */
    int turn(MinecraftServer server, int to) {
        lured = false;
        if (shaft.at == STOP) return to;
        if (to == STOP) {
            next = Lifts.NONE;
            return to;
        }
        if (!admits || !open() || shaft.at == Lifts.TOP && !shaft.built) return to;
        List<ServerPlayer> aboard = Lifts.players(shaft.end(server, shaft.at));
        if (aboard.isEmpty() || aboard.stream().anyMatch(p -> p.getUUID().equals(host))) return to;
        admits = false;
        lured = true;
        next = to;
        if (server.getPlayerList().getPlayer(host) instanceof ServerPlayer p) {
            p.playNotifySound(ModSounds.LIFT_DING.get(), SoundSource.BLOCKS, 0.7f, 0.6f);
            p.displayClientMessage(say("comes", aboard.size()), true);
        }
        Halcyon.LOGGER.info("PRACTICE lift {} brings {} here on the way from {} to {}", shaft.id, aboard.size(), shaft.at, to);
        return STOP;
    }

    /** The car has just gone over, and is still said to be where it was. */
    void moved(MinecraftServer server, List<ServerPlayer> aboard) {
        if (shaft.at == STOP) {
            next = Lifts.NONE;
            aboard.forEach(p -> p.getPersistentData().remove(FROM));
            return;
        }
        home = shaft.at;
        homeEpoch = shaft.epoch;
        Lift from = shaft.end(server, shaft.at);
        for (ServerPlayer p : aboard) remember(p, from.level(), Vec3.atBottomCenterOf(from.at(0, 0, shaft.at == Lifts.TOP ? 7 : 6)));
    }

    // ---- where they came from. It is kept with them, so that it is known after a restart as well
    private static void remember(ServerPlayer who, ServerLevel level, Vec3 at) {
        CompoundTag t = new CompoundTag();
        t.putString("World", level.dimension().location().toString());
        t.putDouble("X", at.x);
        t.putDouble("Y", at.y);
        t.putDouble("Z", at.z);
        who.getPersistentData().put(FROM, t);
    }

    /** Back there, or before the lift above ground if that place is gone or nobody should be there now. */
    private void back(MinecraftServer server, ServerPlayer who) {
        CompoundTag t = who.getPersistentData().getCompound(FROM);
        who.getPersistentData().remove(FROM);
        take(who, -1);
        ResourceLocation world = ResourceLocation.tryParse(t.getString("World"));
        ServerLevel level = world == null || t.isEmpty() ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, world));
        Vec3 at = new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z"));
        if (level != null && Lift.below(level) && (Lift.index(level) >= Underground.FLOORS || Underground.id(at.x) != shaft.id || Underground.epoch(at.z) != shaft.epoch || shaft.melt.running() || shaft.purge.running())) level = null;
        Lift top = shaft.end(server, Lifts.TOP);
        if (level == null && top != null) {
            level = top.level();
            at = Vec3.atBottomCenterOf(top.at(0, 0, 7));
        }
        if (level == null) { // the world the lift was in is not there any more
            level = server.overworld();
            at = Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        }
        bring(who, level, at);
        Halcyon.LOGGER.info("PRACTICE {} is brought out, to {} {}", who.getScoreboardName(), level.dimension().location(), BlockPos.containing(at).toShortString());
    }

    /** Whatever they sit or lie on. Off a table in the middle of it they get up whole, and with the part they brought. */
    private static void bring(ServerPlayer who, ServerLevel level, Vec3 at) {
        who.closeContainer();
        boolean was = Seat.moving;
        Seat.moving = true;
        try {
            if (Down.is(who) && who.getVehicle() instanceof Surgery) Fallen.lay(who, null);
            Lifts.bring(who, level, at);
            if (!Down.is(who)) who.setPose(net.minecraft.world.entity.Pose.STANDING); // where there is little room, on a seat, the game leaves them lying
        } finally {
            Seat.moving = was;
        }
    }

    // ---- as time goes by
    void tick(MinecraftServer server, Lifts lifts) {
        if (host != null && server.getPlayerList().getPlayer(host) instanceof ServerPlayer p && Keeper.dead(p) && on(p.level())) killed(p);
        passages.entrySet().removeIf(e -> !pass(server, e.getKey(), e.getValue()));
        switch (state) {
            case SHUT -> { // whoever left the game in here, or got here in some other way
                if ((server.getTickCount() + shaft.id) % 20 == 0) for (ServerPlayer p : people(server)) passages.putIfAbsent(p.getUUID(), new Passage(false));
            }
            case MAKING -> {
                Lift car = car(server);
                if (car == null || why(server) != null) {
                    if (car != null) ticket(car, false);
                    state = State.SHUT;
                    return;
                }
                car.level().resetEmptyTime();
                if (!loaded(car)) return;
                make(car);
                ticket(car, false);
                state = State.OPEN;
                lifts.setDirty();
            }
            case OPEN -> {
                String why = why(server);
                if (why != null) end(why);
                else if (server.getTickCount() % 5 == 0 && car(server) instanceof Lift car && !car.level().players().isEmpty()) watch(car);
            }
            case CLOSING -> closing(server, lifts);
        }
    }

    /** What ends it, or null if nothing does. */
    @Nullable
    private String why(MinecraftServer server) {
        if (shaft.melt.running() || shaft.purge.running()) return "the Annex comes to its end";
        ServerPlayer p = host == null ? null : server.getPlayerList().getPlayer(host);
        if (p == null) return name + " has left the game";
        if (!p.hasPermissions(2)) return name + " is no operator any more";
        if (!Lift.below(p.level()) || Underground.id(p.getX()) != shaft.id) return name + " has left the Annex";
        return null;
    }

    private void end(String why) {
        state = State.CLOSING;
        time = held = 0;
        admits = false;
        Halcyon.LOGGER.info("PRACTICE of lift {} ends: {}", shaft.id, why);
    }

    private void ticket(Lift car, boolean on) {
        for (Lift end : new Lift[] {car, shaft.end(car.level().getServer(), Lifts.TOP)}) {
            if (end == null) continue;
            ChunkPos at = new ChunkPos(end.middle());
            if (on) end.level().getChunkSource().addRegionTicket(TICKET, at, NEAR, at);
            else end.level().getChunkSource().removeRegionTicket(TICKET, at, NEAR, at);
        }
    }

    /** All the ground it stands on. */
    private static boolean loaded(Lift car) {
        BlockPos a = real(car, new BlockPos(-1, 0, -8)), b = real(car, new BlockPos(PracticeRooms.W, 0, PracticeRooms.D));
        for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++)
            if (car.level().getChunkSource().getChunkNow(x, z) == null) return false;
        return true;
    }

    private void make(Lift car) {
        if (drawn != DRAWN) {
            long t = System.nanoTime();
            PracticeRooms.build(canvas(), car.level(), real(car, BlockPos.ZERO), Stray.turned(car.facing()));
            drawn = DRAWN;
            Halcyon.LOGGER.info("PRACTICE of lift {} is built, in {} ms", shaft.id, (System.nanoTime() - t) / 1000000);
        }
        for (BlockPos at : PracticeRooms.lamps(canvas())) Lamp.revive(car.level(), real(car, at));
        if (shaft.at != STOP) {
            car.room(shaft.id, true);
            if (car.door() != null) car.door().hold(false);
        }
        if (car.level().getBlockEntity(real(car, PracticeRooms.CRATE)) instanceof StorageEntity crate && crate.isEmpty()) {
            crate.setItem(0, new ItemStack(ModItems.TRAUMA_KIT.get(), 4));
            crate.setItem(1, new ItemStack(ModItems.ADRENALINE.get()));
            crate.setItem(2, new ItemStack(ModItems.ADRENALINE.get()));
        }
    }

    private void closing(MinecraftServer server, Lifts lifts) {
        Lift car = car(server);
        if (car == null) {
            state = State.SHUT;
            return;
        }
        ServerLevel level = car.level();
        level.resetEmptyTime();
        if (time == 0) ticket(car, true); // so that everything lying about in there is found
        if (time < DYING) {
            List<BlockPos> lamps = PracticeRooms.lamps(canvas());
            int was = lamps.size() * time / DYING, now = lamps.size() * ++time / DYING;
            for (int i = was; i < now; i++) {
                BlockPos at = real(car, lamps.get(i));
                if (!level.isLoaded(at)) continue;
                Lamp.kill(level, at);
                level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.6f, 0.5f);
            }
            return;
        }
        if (time == DYING) { // not under somebody's knife, and not out of a car that is on its way
            boolean rides = shaft.phase != Phase.IDLE && (shaft.at == STOP || shaft.to == STOP || shaft.left == STOP) || shaft.parting != null && shaft.at == STOP;
            boolean cut = held < HELD && people(server).stream().anyMatch(p -> p.getVehicle() instanceof Surgery s && s.cutOpen() && s.hands() != 0);
            held++;
            if (rides || cut || !loaded(car)) return;
            shaft.boarding.removeIf(b -> { if (shaft.at == STOP) b.stop(); return shaft.at == STOP; });
            for (ServerPlayer p : people(server)) if (!(passages.get(p.getUUID()) instanceof Passage way) || way.in) passages.put(p.getUUID(), new Passage(false));
        }
        time++;
        if (time == DYING + SWEPT) sweep(server, level);
        if (time < DYING + GONE) return;
        if (shaft.at == STOP && shaft.phase == Phase.IDLE) {
            if (car.door() != null) car.door().hold(false);
            shaft.at = shaft.to = shaft.left = homeEpoch == shaft.epoch && shaft.end(server, home) != null ? home : Lifts.TOP;
            shaft.want = next = Lifts.NONE;
            shaft.sat = shaft.open = 0;
            lifts.show(server, shaft);
        }
        if (shaft.want == STOP) {
            shaft.want = Lifts.NONE;
            lifts.show(server, shaft);
        }
        ticket(car, false);
        state = State.SHUT;
        host = null;
        lifts.setDirty();
        Halcyon.LOGGER.info("PRACTICE of lift {} is gone, the car is at {}", shaft.id, shaft.at);
    }

    /** What people dropped, and those who died with what they had: before the lift above ground, where nothing is ever cleared away. */
    private void sweep(MinecraftServer server, ServerLevel level) {
        Lift top = shaft.end(server, Lifts.TOP);
        if (top == null) return;
        List<Entity> all = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (Underground.id(e.getX()) == shaft.id && e instanceof ItemEntity i && i.getItem().is(ModItems.EXIT_KEYCARD)) all.add(e);
        all.forEach(Entity::discard);
        all.clear();
        for (Entity e : level.getAllEntities()) if (Underground.id(e.getX()) == shaft.id && !e.isRemoved() && (e instanceof ItemEntity || EntityType.getKey(e.getType()).getNamespace().equals("corpse"))) all.add(e);
        for (Entity e : all) {
            Vec3 to = Vec3.atBottomCenterOf(top.at(level.random.nextInt(3) - 1, 0, 6 + level.random.nextInt(3)));
            e.changeDimension(new DimensionTransition(top.level(), to, Vec3.ZERO, e.getYRot(), e.getXRot(), DimensionTransition.DO_NOTHING));
        }
        if (!all.isEmpty()) Halcyon.LOGGER.info("PRACTICE {} things that lay there are before the lift above ground", all.size());
    }

    /** @return false once they are there, or it makes no more sense */
    private boolean pass(MinecraftServer server, UUID id, Passage way) {
        ServerPlayer who = server.getPlayerList().getPlayer(id);
        if (who == null) return false;
        int t = ++way.time;
        if (t == 1) tell(who, LiftPayload.Step.DARK);
        if (t == MOVED && who.isAlive()) {
            if (!way.in) {
                if (Lift.index(who.level()) == FLOOR) back(server, who);
            } else if (open() && Lift.below(who.level()) && car(server) instanceof Lift car) bring(who, car.level(), Vec3.atBottomCenterOf(real(car, PracticeRooms.OWN)));
        }
        if (t == SEES) tell(who, LiftPayload.Step.LIGHT);
        if (t < OVER) return true;
        tell(who, LiftPayload.Step.STOP);
        return false;
    }

    private static void tell(ServerPlayer who, LiftPayload.Step step) { Lifts.tell(List.of(who), step); }

    // ---- kept with the world
    void load(CompoundTag tag) { drawn = tag.getInt("Practice"); }
    void save(CompoundTag tag) { tag.putInt("Practice", drawn); }
}
