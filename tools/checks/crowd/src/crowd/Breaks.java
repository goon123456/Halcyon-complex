package crowd;

import com.halcyon.entity.*;
import com.halcyon.hunt.*;
import com.halcyon.registry.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * /crowd breaks [all|WHICH-WHICH..][-WAY-WAY..]: everything that has hold of somebody, broken off in every way there is: a /tp, another world, leaving the game, a server that
 * crashes, a death, another game mode, what had them gone. Afterwards they have to be where they belong, on nothing, whole, with their things, and able
 * to walk and be hurt. Each that is not says WRONG in the log. Two stand-ins on "top".
 */
class Breaks {
    static final Vec3 HERE = new Vec3(0.5, 200, 0.5), FAR = new Vec3(200.5, 200, 200.5);
    interface Hold { Entity take(ServerPlayer p, ServerPlayer friend) throws Exception; }
    static final Map<String, Hold> HOLDS = new LinkedHashMap<>();
    static final List<String> WAYS = List.of("tp", "world", "quit", "stop", "crash", "kill", "spectator", "creative", "gone", "friend");
    static final int[] WHEN = {2, 30, 110};

    record Case(String hold, String way, int when) {}
    static final ArrayDeque<Case> CASES = new ArrayDeque<>();
    static Case now;
    static int t, wrong, done;
    static Entity holder;
    static byte[] saved;
    static boolean skipped, died;
    static float before;
    static Vec3 walked;

    static Field field(Class<?> c, String name) { for (; c != null; c = c.getSuperclass()) try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException e) { } throw new RuntimeException(name); }
    static Object call(Object on, String name, Object... with) throws Exception {
        for (Class<?> c = on instanceof Class<?> k ? k : on.getClass(); c != null; c = c.getSuperclass()) next: for (Method m : c.getDeclaredMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != with.length) continue;
            for (int i = 0; i < with.length; i++) if (with[i] != null && !m.getParameterTypes()[i].isPrimitive() && !m.getParameterTypes()[i].isInstance(with[i])) continue next;
            m.setAccessible(true);
            return m.invoke(on instanceof Class<?> ? null : on, with);
        }
        throw new RuntimeException("no " + name);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void data(Entity e, String key, Object value) throws Exception { Field f = field(e.getClass(), key); ((net.minecraft.network.syncher.SynchedEntityData) field(Entity.class, "entityData").get(e)).set((net.minecraft.network.syncher.EntityDataAccessor) f.get(null), value); }

    static Mob mob(ServerPlayer p, String id) {
        Mob m = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("halcyon", id)).create(p.serverLevel());
        m.moveTo(p.getX(), p.getY(), p.getZ() + 1.5, 180, 0);
        m.setPersistenceRequired();
        p.serverLevel().addFreshEntity(m);
        return m;
    }
    static BlockPos locker(ServerPlayer p) {
        BlockPos at = p.blockPosition().south(2);
        p.serverLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("halcyon", "locker"));
        var s = b.defaultBlockState().setValue(com.halcyon.deco.Prop.FACING, Direction.NORTH);
        p.serverLevel().setBlockAndUpdate(at, s);
        b.setPlacedBy(p.serverLevel(), at, s, p, new ItemStack(b));
        return at;
    }
    static Fallen asleep(ServerPlayer p) { Fallen.sedate(p, 500); return (Fallen) p.getVehicle(); }
    static Fallen down(ServerPlayer p) { Down.go(p); return (Fallen) p.getVehicle(); }

    static {
        for (String id : List.of("anaconda", "gullet", "glutton", "fathom", "nocturnal", "reef", "guise", "likeness", "surgeon", "outgrowth", "proctor", "frost", "cast", "brood_mother", "weaver", "callus", "echo"))
            HOLDS.put(id, (p, f) -> { Mob m = mob(p, id); m.setTarget(p); call(m, "take", p); return m; });
        HOLDS.put("hollow", (p, f) -> { Mob m = mob(p, "hollow"); call(m, "grab", p); return m; });
        HOLDS.put("lodger", (p, f) -> { call(Lodger.class, "take", p.serverLevel().getBlockEntity(locker(p)), p); return p.getVehicle(); });
        HOLDS.put("hideout", (p, f) -> { Hideout.climb(p, locker(p)); return p.getVehicle(); });
        HOLDS.put("web", (p, f) -> { Cocoon.web(p); return p.getVehicle(); });
        HOLDS.put("cocoon", (p, f) -> { call(Cocoon.class, "wrap", p, p.position(), 0f); return p.getVehicle(); });
        HOLDS.put("seat", (p, f) -> com.halcyon.lift.Seat.sit(p, p.position(), 0, true));
        HOLDS.put("taken", (p, f) -> { Taken.take(p, p.blockPosition(), false, false); return p.getVehicle(); });
        HOLDS.put("asleep", (p, f) -> asleep(p));
        HOLDS.put("strapped", (p, f) -> { Fallen a = asleep(p); call(a, "strap", p.position().add(0, 0.9, 0), 0f); return a; });
        HOLDS.put("asleep_dragged", (p, f) -> { Fallen a = asleep(p); near(f, p); if (!a.take(f, false)) throw new RuntimeException("not dragged"); return a; });
        HOLDS.put("down", (p, f) -> down(p));
        HOLDS.put("dragged", (p, f) -> { Fallen a = down(p); near(f, p); if (!a.take(f, false)) throw new RuntimeException("not dragged"); return a; });
        HOLDS.put("carried", (p, f) -> { Fallen a = down(p); near(f, p); if (!a.take(f, true)) throw new RuntimeException("not carried"); return a; });
        HOLDS.put("patched", (p, f) -> { Fallen a = down(p); near(f, p); a.operate(p.position(), 0, Surgery.Kind.TABLE, f); return p.getVehicle(); });
        HOLDS.put("eggs_cut", (p, f) -> { Clutch.begin(p); near(f, p); Surgery s = Surgery.lieDown(p, p.position(), 0); data(s, "CUT", 1f); call(s, "takeUp", f); return s; });
        HOLDS.put("graft_cut", (p, f) -> { near(f, p); Surgery s = Surgery.lieDown(p, p.position(), 0); data(s, "PART", 1); data(s, "CUT", 1f); call(s, "takeUp", f); return s; });
    }
    static void swap(ServerPlayer p) { for (var x : Crowd.BOTS) if (x.net == p.connection) x.net.player = p; }
    static void near(ServerPlayer f, ServerPlayer p) { f.teleportTo(p.getX() + 1, p.getY(), p.getZ()); }

    static void begin(String which) {
        CASES.clear(); wrong = done = 0; now = null; Crowd.hold = true;
        List<String> only = List.of(which.split("-"));
        for (String h : HOLDS.keySet()) if (only.contains("all") || only.contains(h)) for (String w : WAYS) if (only.contains(w) || WAYS.stream().noneMatch(only::contains)) for (int at : WHEN) CASES.add(new Case(h, w, at));
        Crowd.LOG.info("BREAKS {} to try", CASES.size());
    }
    static ServerPlayer p(MinecraftServer s, String name) { return s.getPlayerList().getPlayerByName(name); }
    static void floor(ServerLevel l, Vec3 at) { for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(at).offset(-8, -1, -8), BlockPos.containing(at).offset(8, 6, 8))) { var s = b.getY() < at.y - 0.5 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(); if (l.getBlockState(b) != s) l.setBlock(b, s, 2); } }
    static boolean ours(Entity e) { return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("halcyon"); }
    static void clear(MinecraftServer s) { for (ServerLevel l : s.getAllLevels()) { List<Entity> all = new ArrayList<>(); for (Entity e : l.getAllEntities()) if (!(e instanceof Player)) all.add(e); all.forEach(Entity::discard); } }
    static void cmd(MinecraftServer s, String c) { s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c); }
    static Path file(MinecraftServer s, ServerPlayer p) { return s.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(p.getStringUUID() + ".dat"); }
    static void leave(ServerPlayer p) { p.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("bye"))); Crowd.BOTS.removeIf(b -> b.p() == p); }

    static void say(String what) { wrong++; Crowd.LOG.info("BREAKS WRONG {} {} at {}: {}", now.hold, now.way, now.when, what); }

    static void tick(MinecraftServer s) {
        try { run(s); } catch (Throwable e) { if (e instanceof InvocationTargetException i) e = i.getCause(); Crowd.LOG.error("BREAKS WRONG {} threw", now, e); wrong++; end(s); }
    }
    static void end(MinecraftServer s) { done++; now = null; t = 0; }

    static void run(MinecraftServer s) throws Exception {
        if (now == null) {
            if (CASES.isEmpty()) return;
            now = CASES.poll(); t = 0; skipped = died = false; holder = null; saved = null;
        }
        t++;
        ServerPlayer a = p(s, "Ada"), f = p(s, "Ben");
        if (t == 1) {
            clear(s);
            if (a == null) Crowd.join(s, "Ada", "top"); if (f == null) Crowd.join(s, "Ben", "top");
            for (String n : List.of("Ada", "Ben")) { ServerPlayer p = p(s, n); if (p.isDeadOrDying()) { p = s.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED); swap(p); } p.ejectPassengers(); p.stopRiding(); }
            return;
        }
        if (t == 3) {
            floor(s.overworld(), HERE); floor(s.overworld(), FAR);
            for (ServerPlayer p : List.of(a, f)) {
                cmd(s, "gamemode survival " + p.getScoreboardName()); cmd(s, "effect clear " + p.getScoreboardName()); p.getInventory().clearContent(); p.setHealth(20); p.getFoodData().setFoodLevel(20);
                com.halcyon.infection.Infection.set(p, 0); Clutch.end(p); Burrow.end(p); p.setData(ModAttachments.BLEEDING, 0); p.setData(ModAttachments.JAW_TRAP, 0); p.setForcedPose(null);
                p.getPersistentData().getAllKeys().stream().filter(k -> k.toLowerCase().startsWith("halcyon")).toList().forEach(p.getPersistentData()::remove);
            }
            a.getInventory().add(new ItemStack(Items.DIAMOND, 5)); a.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            a.teleportTo(s.overworld(), HERE.x, HERE.y, HERE.z, 0, 0); f.teleportTo(s.overworld(), HERE.x + 5, HERE.y, HERE.z - 5, 0, 0);
            return;
        }
        if (t < 12) { a.setHealth(20); return; }
        if (t == 12) {
            s.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            holder = HOLDS.get(now.hold).take(a, f);
            if (holder == null || a.getVehicle() != holder) { Crowd.LOG.info("BREAKS skipped {}: nothing has them, {}", now.hold, a.getVehicle()); CASES.removeIf(c -> c.hold.equals(now.hold)); end(s); }
            return;
        }
        int b = t - 12 - now.when;
        if (b < 0) {
            if (!a.isAlive() || a.getVehicle() == null && a.tickCount > 0) { skipped = true; end(s); } // over before that
            return;
        }
        if (b == 0) {
            f.setHealth(20);
            if (!a.isAlive() || a.getVehicle() == null) { end(s); return; }
            holder = a.getVehicle();
            switch (now.way) {
                case "tp" -> cmd(s, "tp Ada 200.5 200 200.5");
                case "world" -> cmd(s, "execute in minecraft:the_end run tp Ada 0.5 200 0.5");
                case "quit" -> leave(a);
                case "crash" -> { call(s.getPlayerList(), "save", a); saved = Files.readAllBytes(file(s, a)); leave(a); Files.write(file(s, a), saved); }
                case "stop" -> { call(Away.class, "onStopping", new net.neoforged.neoforge.event.server.ServerStoppingEvent(s)); call(s.getPlayerList(), "save", a); saved = Files.readAllBytes(file(s, a)); leave(a); Files.write(file(s, a), saved); }
                case "kill" -> cmd(s, "kill Ada");
                case "spectator", "creative" -> cmd(s, "gamemode " + now.way + " Ada");
                case "gone" -> holder.discard();
                case "friend" -> leave(f);
                default -> {}
            }
            return;
        }
        boolean back = now.way.equals("quit") || now.way.equals("crash") || now.way.equals("stop");
        if (b == 10 && back) {
            CompoundTag d = NbtIo.readCompressed(file(s, new ServerPlayerRef(s).ada()), NbtAccounter.unlimitedHeap());
            if (d.contains("RootVehicle") && !d.getCompound("RootVehicle").getCompound("Entity").getString("id").isEmpty() && !now.way.equals("crash")) say("is saved on " + d.getCompound("RootVehicle").getCompound("Entity").getString("id"));
            if (!holder.isRemoved() && holder instanceof Mob && !now.hold.equals("hollow") && !now.hold.equals("lodger")) holder.discard();
            Crowd.join(s, "Ada", "stay");
            return;
        }
        if (b <= 10 && back) return;
        if (a == null) { say("is not there"); end(s); return; }
        if (b == 15 && back) for (Entity e : s.overworld().getAllEntities()) if (e instanceof Mob && a.getVehicle() != e) COLLECT.add(e);
        COLLECT.forEach(Entity::discard); COLLECT.clear();
        if (now.way.equals("tp") || now.way.equals("world")) { if (b == 5 && !at(a)) say("is at " + a.position() + " in " + a.level().dimension().location() + " on " + a.getVehicle()); }
        if (now.way.equals("creative") && b == 40) cmd(s, "gamemode survival Ada");
        if (now.way.equals("spectator") && b == 20) { if (a.isPassenger()) say("as a spectator is on " + a.getVehicle()); cmd(s, "tp Ada 200.5 200 200.5"); cmd(s, "gamemode survival Ada"); }
        if (now.way.equals("kill") && b == 3) { if (a.isAlive()) say("lives"); }
        if (now.way.equals("kill") && b == 20) { a = s.getPlayerList().respawn(a, false, Entity.RemovalReason.KILLED); swap(a); a.teleportTo(s.overworld(), FAR.x, FAR.y, FAR.z, 0, 0); }
        boolean own = List.of("down", "dragged", "carried", "patched").contains(now.hold) && !now.way.equals("kill"); // that goes on
        boolean goes = now.way.equals("friend") || now.way.equals("creative"); // what has them may keep them
        if (b == 55) { before = 0; if (a.isAlive()) check(s, a, own, goes); }
        if (b == 56 && a.isAlive() && !own && !a.isPassenger() && !goes) {
            field(ServerPlayer.class, "spawnInvulnerableTime").setInt(a, 0); a.invulnerableTime = 0; a.setHealth(20); a.hurt(a.damageSources().generic(), 3);
            if (a.getHealth() > 19.9f) say("cannot be hurt");
            walked = a.position();
            a.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(walked.x + 0.3, walked.y, walked.z, true));
        }
        if (b == 57 && walked != null && a.isAlive() && !own && !a.isPassenger() && !goes) { if (Math.abs(a.getX() - walked.x) < 0.1) say("cannot walk"); walked = null; }
        if (b >= 58) { walked = null; end(s); if (CASES.isEmpty()) { clear(s); Crowd.LOG.info("BREAKS done: {} tried, {} wrong", done, wrong); } }
    }
    static final List<Entity> COLLECT = new ArrayList<>();
    record ServerPlayerRef(MinecraftServer s) { ServerPlayer ada() { return new ServerPlayer(s, s.overworld(), new com.mojang.authlib.GameProfile(UUIDUtil.createOfflinePlayerUUID("Ada"), "Ada"), ClientInformation.createDefault()); } }
    static boolean at(ServerPlayer a) { return now.way.equals("world") ? a.level().dimension() == net.minecraft.world.level.Level.END : a.position().distanceTo(FAR) < 4; }

    static void check(MinecraftServer s, ServerPlayer a, boolean own, boolean goes) throws Exception {
        if ((now.way.equals("tp") || now.way.equals("world")) && !at(a)) say("later is at " + a.position() + " in " + a.level().dimension().location() + " on " + a.getVehicle());
        if (!own && !goes) {
            if (a.isPassenger()) say("is still on " + a.getVehicle() + (a.getVehicle() instanceof Mob m ? " doing " + state(m) : ""));
            if (a.getForcedPose() != null) say("is kept in pose " + a.getForcedPose());
            if (Prompts.frozen(a)) say("is frozen");
            if (!Prompts.calm(a)) say("still has a prompt");
            if (a.getData(ModAttachments.BLEEDING) != 0) say("bleeds " + a.getData(ModAttachments.BLEEDING));
            a.getAttributes().getSyncableAttributes().forEach(i -> i.getModifiers().forEach(m -> { if (m.id().getNamespace().equals("halcyon")) say("keeps " + m.id() + " " + m.amount()); }));
        }
        if (own && !(a.getVehicle() instanceof Bound) && Down.is(a)) say("is down and lies on " + a.getVehicle());
        if (a.isNoGravity() || a.noPhysics || a.isInvulnerable() || a.isInvisible() || a.getCamera() != a) say("gravity " + !a.isNoGravity() + " physics " + !a.noPhysics + " invulnerable " + a.isInvulnerable() + " invisible " + a.isInvisible() + " camera " + a.getCamera());
        if (a.getY() < 190 && !now.way.equals("crash") && !now.way.equals("world")) say("fell or went to " + a.position());
        if (!a.level().noCollision(a) && !a.isPassenger()) say("is stuck in a wall at " + a.position());
        if (!now.way.equals("kill")) {
            int d = a.getInventory().countItem(Items.DIAMOND), c = a.getInventory().countItem(Items.IRON_CHESTPLATE);
            if (d != 5 || c != 1) say("has " + d + " diamonds and " + c + " chestplates");
            int g = a.getInventory().countItem(com.halcyon.graft.Graft.values()[1].item().getItem());
            if (now.hold.equals("graft_cut") && !goes && g != 1) say("has " + g + " of the part that did not go in");
        }
        ServerPlayer f = p(s, "Ben");
        if (f != null && !goes) { if (f.getData(ModAttachments.HOLDING) != 0 && !(own && now.way.equals("gone"))) say("friend still holds " + f.getData(ModAttachments.HOLDING)); if (Prompts.frozen(f) && !(Prompts.keeper(f) instanceof Mob)) say("friend is frozen"); if (f.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("halcyon")) && f.getData(ModAttachments.HOLDING) == 0) say("friend is slowed"); }
        for (ServerLevel l : s.getAllLevels()) for (Entity e : l.getAllEntities()) if (ours(e) && !(e instanceof Mob) && e.getPassengers().isEmpty() && (e instanceof Bound || e instanceof Hideout || e instanceof Taken || e instanceof com.halcyon.lift.Seat)) say("left behind: " + e);
    }
    static Object state(Mob m) { try { return call(m, "state"); } catch (Exception e) { return "?"; } }
}
