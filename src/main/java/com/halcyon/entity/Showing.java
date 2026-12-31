package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import com.halcyon.lift.Escape;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Parting;
import com.halcyon.network.ShowingPayload;
import com.tacz.guns.api.event.common.GunShootEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The few seconds in which a boss shows itself for the first time, and those in which somebody finishes it. Everybody who is there sees it, whoever
 * comes in halfway sees the rest, and nothing can be done to any of them while they cannot do anything themselves.
 * Places are measured from where the boss stands: x to its left, y up, z out in front of it. What it looks like is in client/ShowingView.java.
 */
public final class Showing {
    public enum Kind {
        /** All the skins that stand about turn round, one after the other. */
        MOLT_WAKES(96, 0, 0),
        /** Its belly is pulled open, and what it was in the beginning is dragged out of there. */
        MOLT_ENDS(140, 94, 6.6),
        /** Somebody in there whistles, and they all get up at once. */
        LITTER_WAKES(96, 0, 0),
        /** The jaws of the big one are pulled apart, and then what is behind them is pulled out. */
        LITTER_ENDS(148, 92, 6.2),
        /** Every bed in the hall sits up. Then they are one. */
        WARD_WAKES(148, 0, 0),
        /** The thread that holds it together is pulled out of it. */
        WARD_ENDS(136, 62, 6.2),
        /** He stops behind the glass, and looks who that is. */
        LONGMAN_WAKES(92, 0, 0),
        /** As long as he is, his neck gets longer still. */
        LONGMAN_ENDS(126, 58, 3.4),
        /** It has an eye. */
        PAUNCH_WAKES(124, 0, 0),
        /** The belly is torn open, and whoever does that gets all that was in it. */
        PAUNCH_ENDS(160, 58, 6.2);

        /** How long, and when the boss itself falls down dead (0 if it does not), and how much room there has to be in front of it. */
        public final int length, falls;
        final double room;

        Kind(int length, int falls, double room) {
            this.length = length;
            this.falls = falls;
            this.room = room;
        }

        /** How far in front of the middle of it there is nothing of what it sits on any more. */
        double near() { return this == PAUNCH_ENDS ? 2.9 : 0; }

        public boolean ends() { return falls > 0; }

        /** When it gets dark again, if nobody finishes anything. */
        public int gone() { return length - 12; }
    }

    /** Something that can be in one. */
    public interface Staged {
        /** Every tick, on the server: what is heard, what bleeds, and what becomes of it. If it is broken off, what was still to happen at the fall happens then. */
        void staged(Kind kind, int t, @Nullable ServerPlayer lead);

        /** Once, on both sides, while it is dark: it lies here now, and that way. */
        default void put(Vec3 base, float yaw) {}
    }

    /** It is dark for them from the first to the second, and then for a moment longer: that is when everybody is put where they belong. */
    public static final int DARK = 6, LIGHT = 10;
    /** The Molt: the hands go in, have it open, take hold of what is in there, and have it out on the floor. Then its head. */
    public static final int IN = 20, OPEN = 42, GRIP = 50, OUT = 68;
    public static final int[] HITS = {76, 84, 92};
    /** The Molt again: the first of its skins turns its head, and it is dark. */
    public static final int TURNS = 52, GONE = 84;
    /** The Litter: they get up. Then the hands are in its mouth, pull three times (the last one breaks it), go down the throat, and pull again. */
    public static final int UP = 34, JAWS = 20, THROAT = 60;
    public static final int[] PRIES = {29, 39, 50}, ROPE = {68, 77, 87};
    /** The Ward: they all sit up, and go. Then somebody has hold of the thread, and pulls. */
    public static final int SIT = 24, RISES = 48, THREAD = 20;
    public static final int[] HEAVES = {31, 43, 56};
    /** The Long Man: he has got there, he looks round, and puts a hand on it. Then he is taken by the head, and it comes off. */
    public static final int THERE = 40, SLAPS = 62, HEAD = 20, OFF = 56, DROPS = 86;
    /** The Paunch: the lids come apart, it finds them, and then the rest of it wakes. The hands go in, it is torn, and it all comes out. */
    public static final int OPENS = 22, FINDS = 40, HEAVES_UP = 50, DIGS = 20;
    public static final int[] RIPS = {32, 44, 56};
    public static final int[] TUGS = {30, 40, 50};

    private static final double SEEN = 42;
    /** Ticks for which nothing can hurt them afterwards either. */
    private static final int AFTER = 30;
    private static final List<Showing> ALL = new ArrayList<>();
    /** Whoever cannot be hurt, and until which tick of the server. */
    private static final Map<UUID, Integer> SAFE = new HashMap<>();

    private final Kind kind;
    private final LivingEntity boss;
    private final ServerLevel level;
    private final Vec3 base;
    private final float yaw;
    @Nullable private final UUID lead;
    private final Set<UUID> watching = new HashSet<>(), told = new HashSet<>();
    private int time;

    private <T extends LivingEntity & Staged> Showing(Kind kind, T boss, Vec3 base, float yaw, @Nullable ServerPlayer lead) {
        this.kind = kind;
        this.boss = boss;
        this.level = (ServerLevel) boss.level();
        this.base = base;
        this.yaw = yaw;
        this.lead = lead == null ? null : lead.getUUID();
    }

    // ------------------------------------------------------------------ places

    public static Vec3 world(Vec3 base, float yaw, Vec3 at) {
        return base.add(at.yRot(-yaw * Mth.DEG_TO_RAD));
    }

    public static float ramp(float t, float a, float b) {
        return Parting.ramp(t, a, b);
    }

    /** Where the one who does it has their feet. They always face it. */
    public static Vec3 feet(Kind kind, float t) {
        return switch (kind) {
            case MOLT_ENDS -> new Vec3(0, 0, 1.72 - 0.10 * ramp(t, IN - 6, IN) + 1.30 * ramp(t, GRIP, OUT) + 2.7 * ramp(t, kind.falls + 5, kind.falls + 26));
            case LITTER_ENDS -> new Vec3(0, 0, 3.02 + 0.22 * steps(ROPE, t) + 1.5 * ramp(t, kind.falls + 5, kind.falls + 22));
            case WARD_ENDS -> new Vec3(0, 0, 1.62 + 0.42 * steps(HEAVES, t) + 2.4 * ramp(t, kind.falls + 4, kind.falls + 22));
            case LONGMAN_ENDS -> new Vec3(0, 0, 1.06 + 0.16 * steps(TUGS, t) + 0.35 * ramp(t, OFF - 1, OFF + 5));
            case PAUNCH_ENDS -> new Vec3(0, 0, 3.52 - 0.10 * ramp(t, DIGS - 6, DIGS) + 1.5 * ramp(t, RIPS[2] + 1, RIPS[2] + 14) + 0.9 * ramp(t, 112, 130));
            default -> Vec3.ZERO;
        };
    }

    /** How many of these it has been through, each of them in a few ticks. */
    public static float steps(int[] at, float t) {
        float n = 0;
        for (int a : at) n += ramp(t, a - 4, a);
        return n;
    }

    // ------------------------------------------------------------------ how one begins

    /** For the first time somebody gets near it. False if there is a reason not to: then it wakes the ordinary way. */
    public static <T extends LivingEntity & Staged> boolean intro(Kind kind, T boss, Vec3 base, float yaw) {
        if (!(boss.level() instanceof ServerLevel level) || busy(boss) || Lifts.hurried(level, boss.blockPosition())) return false;
        Showing s = new Showing(kind, boss, base, yaw, null);
        for (ServerPlayer p : level.players()) if (s.sees(p)) s.watching.add(p.getUUID());
        if (s.watching.isEmpty()) return false;
        s.start();
        return true;
    }

    /** From its die(). False if there is nobody to do it or no room for it: then it falls down as it always did. */
    public static <T extends LivingEntity & Staged> boolean finish(Kind kind, T boss, DamageSource source, @Nullable SoundEvent cry) {
        if (!(boss.level() instanceof ServerLevel level) || busy(boss) || Lifts.hurried(level, boss.blockPosition())) return false;
        ServerPlayer lead = lead(boss, source);
        if (lead == null) return false;
        Vec3 floor = kind == Kind.PAUNCH_ENDS ? boss.position() : floor(level, boss.position()); // that one sits on something
        if (floor == null) return false;
        Vec3 to = lead.position().subtract(floor);
        float want = kind == Kind.LONGMAN_ENDS ? boss.getYRot() : (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, yaw = Float.NaN; // there is too much of him to turn round
        for (int i = 0; i < 24 && Float.isNaN(yaw); i++) { // towards whoever it is, or as near to that as there is room
            float way = want + (i + 1) / 2 * 15 * (i % 2 == 0 ? 1 : -1);
            if (room(level, floor, way, kind)) yaw = Mth.wrapDegrees(way);
        }
        if (Float.isNaN(yaw)) return false;
        if (cry != null) for (ServerPlayer p : level.players()) if (p.distanceToSqr(boss) < 64 * 64) p.connection.send(new ClientboundStopSoundPacket(cry.getLocation(), boss.getSoundSource())); // it is not dead yet
        new Showing(kind, boss, floor, yaw, lead).start();
        return true;
    }

    /** Whoever has just killed it, or else the nearest of those who could. */
    @Nullable
    private static ServerPlayer lead(LivingEntity boss, DamageSource source) {
        for (Entity e : new Entity[] {source.getEntity(), boss.getKillCredit(), boss.getLastAttacker()}) if (e instanceof ServerPlayer p && p.level() == boss.level() && able(p) && p.distanceToSqr(boss) < SEEN * SEEN) return p;
        if (!(source.getEntity() instanceof ServerPlayer) && !(boss.getKillCredit() instanceof ServerPlayer)) return null;
        return ((ServerLevel) boss.level()).players().stream().filter(p -> able(p) && p.distanceToSqr(boss) < 24 * 24).min(Comparator.comparingDouble(p -> p.distanceToSqr(boss))).orElse(null);
    }

    @Nullable
    private static Vec3 floor(ServerLevel level, Vec3 at) {
        var hit = level.clip(new ClipContext(at.add(0, 0.6, 0), at.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    private static boolean room(ServerLevel level, Vec3 base, float yaw, Kind kind) {
        for (double up : new double[] {0.7, 1.7}) for (double side : new double[] {-0.5, 0.5})
            if (level.clip(new ClipContext(world(base, yaw, new Vec3(side, up, kind.near())), world(base, yaw, new Vec3(side, up, kind.room)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() != HitResult.Type.MISS) return false;
        for (int t = 0; t <= kind.length; t += 6) {
            Vec3 at = world(base, yaw, feet(kind, t)), on = floor(level, at);
            if (on == null || Math.abs(on.y - at.y) > 0.1 || !level.noCollision(new AABB(at.x - 0.3, at.y + 0.1, at.z - 0.3, at.x + 0.3, at.y + 1.8, at.z + 0.3))) return false;
        }
        return true;
    }

    private void start() {
        ALL.add(this);
        tell();
        Halcyon.LOGGER.info("SHOWING {} begins at {}, lead {}, {} watch", kind, base, lead == null ? "-" : level.getPlayerByUUID(lead).getScoreboardName(), watching.size());
    }

    // ------------------------------------------------------------------ who is in it

    /** Somebody with nothing else going on. */
    private static boolean loose(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isSleeping() && (!p.isPassenger() || p.getVehicle() instanceof Fallen) && Prompts.calm(p) && !Parting.has(p) && !Escape.watching(p) && Taken.of(p) == null;
    }

    private static boolean able(ServerPlayer p) {
        return loose(p) && !p.isPassenger() && !com.halcyon.hunt.Down.drags(p) && com.halcyon.hunt.Down.held(p) == null && !has(p);
    }

    private boolean sees(ServerPlayer p) {
        if (!loose(p) || p.distanceToSqr(base) > SEEN * SEEN) return false;
        for (ServerPlayer w : level.players()) if (w != p && watching.contains(w.getUUID()) && w.distanceToSqr(p) < 7 * 7) return true; // they came together
        for (double up : new double[] {1.6, 3}) for (double z : new double[] {0, 3})
            if (level.clip(new ClipContext(p.getEyePosition(), world(base, yaw, new Vec3(0, up, z)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) return true;
        return false;
    }

    public static boolean busy(Entity boss) {
        for (Showing s : ALL) if (s.boss == boss) return true;
        return false;
    }

    /** They can do nothing just now, so nobody is to do anything to them. */
    public static boolean has(@Nullable Entity who) {
        if (!(who instanceof ServerPlayer)) return false;
        for (Showing s : ALL) if (s.watching.contains(who.getUUID())) return true;
        return false;
    }

    private boolean leads(ServerPlayer p) { return p.getUUID().equals(lead); }

    /** Everybody near enough hears of it once, and once more when they begin to see it themselves. */
    private void tell() {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(base) > 72 * 72) continue;
            boolean in = watching.contains(p.getUUID());
            if (!in && (leads(p) || sees(p) && kind.length - time > 26)) {
                watching.add(p.getUUID());
                in = true;
                p.stopUsingItem();
                p.closeContainer();
                told.remove(p.getUUID());
                if (time > 0) Halcyon.LOGGER.info("SHOWING {} joined by {} at {}", kind, p.getScoreboardName(), time);
            }
            if (time == 0 || told.add(p.getUUID())) {
                told.add(p.getUUID());
                PacketDistributor.sendToPlayer(p, new ShowingPayload(Optional.of(kind), boss.getId(), lead == null ? -1 : level.getPlayerByUUID(lead).getId(), base, yaw, time, in));
            }
        }
    }

    // ------------------------------------------------------------------ how it goes

    /** @return false once it is over */
    private boolean tick() {
        ServerPlayer one = lead == null ? null : level.getServer().getPlayerList().getPlayer(lead);
        if (lead != null && (one == null || !one.isAlive() || one.level() != level || one.isPassenger()) || boss.isRemoved() || !kind.ends() && !boss.isAlive()) {
            stop();
            return false;
        }
        watching.removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator());
        if (watching.isEmpty()) {
            stop();
            return false;
        }
        int t = ++time, until = level.getServer().getTickCount() + AFTER;
        for (UUID id : watching) SAFE.put(id, until);
        if (t % 5 == 0) tell();
        if (kind.ends()) hold();
        if (one != null) {
            Vec3 at = world(base, yaw, feet(kind, t));
            if (t == DARK) one.connection.teleport(at.x, at.y, at.z, yaw + 180, 0);
            if (t >= DARK) {
                one.setPos(at.x, at.y, at.z);
                one.setDeltaMovement(Vec3.ZERO);
                one.fallDistance = 0;
                one.setYRot(yaw + 180);
                one.setYHeadRot(yaw + 180);
                one.setYBodyRot(yaw + 180);
            }
        }
        ((Staged) boss).staged(kind, t, one);
        if (t < kind.length) return true;
        Halcyon.LOGGER.info("SHOWING {} is over, {} saw it", kind, watching.size());
        return false;
    }

    private void hold() {
        boss.setDeltaMovement(Vec3.ZERO);
        if (time < DARK) return;
        if (time == DARK) ((Staged) boss).put(base, yaw);
        boss.setPos(base);
        boss.setYRot(yaw);
        boss.setYBodyRot(yaw);
        boss.setYHeadRot(yaw);
    }

    /** Whoever it was about is gone. Everybody else goes on from where they are, and it falls down where it is. */
    private void stop() {
        for (ServerPlayer p : level.players()) if (told.contains(p.getUUID())) PacketDistributor.sendToPlayer(p, ShowingPayload.over(boss.getId()));
        Halcyon.LOGGER.info("SHOWING {} is broken off at {}", kind, time);
        if (!boss.isRemoved() && time < (kind.ends() ? kind.falls : kind.length)) ((Staged) boss).staged(kind, kind.ends() ? kind.falls : kind.length, null);
    }

    // ------------------------------------------------------------------ and meanwhile

    @EventBusSubscriber(modid = Halcyon.MODID)
    static final class Events {
        @SubscribeEvent
        static void onTick(ServerTickEvent.Post event) {
            int now = event.getServer().getTickCount();
            if (!SAFE.isEmpty()) SAFE.values().removeIf(until -> until < now);
            for (Showing s : List.copyOf(ALL)) if (!s.tick()) ALL.remove(s);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void onHurt(LivingIncomingDamageEvent event) {
            if (event.getEntity() instanceof Player p && SAFE.containsKey(p.getUUID()) && p instanceof ServerPlayer && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
            else if (event.getEntity().isAlive() && event.getEntity() instanceof Staged && busy(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true); // nor to it, while it shows itself
        }

        @SubscribeEvent
        static void onShoot(GunShootEvent event) {
            if (event.getLogicalSide().isServer() && has(event.getShooter())) event.setCanceled(true);
        }

        /** They come back beside it, and not in the middle of anything. */
        @SubscribeEvent
        static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
            for (Showing s : ALL) {
                s.watching.remove(event.getEntity().getUUID());
                s.told.remove(event.getEntity().getUUID());
            }
            SAFE.remove(event.getEntity().getUUID());
        }

        @SubscribeEvent
        static void onStop(ServerStoppedEvent event) {
            ALL.clear();
            SAFE.clear();
        }
    }
}
