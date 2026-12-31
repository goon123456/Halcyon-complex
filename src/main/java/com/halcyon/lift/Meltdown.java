package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.facility.Klaxons;
import com.halcyon.facility.Ruin;
import com.halcyon.facility.Underground;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModSounds;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The end of what is under one lift. Somebody overloads the reactor, and then there is so much time to get back into the lift. When it runs out,
 * the lift leaves with whoever is in it, and nobody else down there lives. For a day the shaft is choked, and then it leads to another
 * underground, with more in it that is harder to kill. facility/Ruin.java has what it does to the place, and Escape what happens to those who got out.
 */
public final class Meltdown {
    public static final ResourceKey<DamageType> LOST = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("annex_lost"));
    /** Once somebody is out and nobody is left below, it does not wait any longer than this. */
    private static final int SOON = 60;
    /** From the blast until it has reached all of the floors. */
    private static final int REACHES = 50;
    /** How long nothing goes down there: a day. */
    private static final int CHOKED = 24000;
    private static final int ARMED = 200;
    private static final ResourceLocation TOUGHER = Halcyon.id("annex_returned");

    private final Lifts.Shaft shaft;
    /** Ticks left, ticks since the blast. Below nothing when it is not so far, or over. */
    private int left = -1, blast = -1;
    private int total, quake;
    /** How often this has happened, and the game time from which the lift goes down again. */
    private int times;
    private long opens;
    private boolean someoneOut;
    /** Who runs for the car just now, and who has done so already. */
    @javax.annotation.Nullable private Rush rush;
    private final java.util.Set<java.util.UUID> ran = new java.util.HashSet<>();
    private long armed = Long.MIN_VALUE / 2;

    Meltdown(Lifts.Shaft shaft) {
        this.shaft = shaft;
    }

    /** The time is up. */
    boolean over() { return blast >= 0; }
    public boolean running() { return left >= 0 || blast >= 0; }
    public int times() { return times; }
    public int epoch() { return shaft.epoch; }
    public boolean choked(MinecraftServer server) { return opens > server.overworld().getGameTime(); }

    /** For commands: as if the day were over. */
    public void open() { opens = 0; }

    /** True for the first of two times within ten seconds. */
    public boolean arm(long now) {
        boolean first = now - armed > ARMED || now < armed;
        armed = first ? now : Long.MIN_VALUE / 2;
        return first;
    }

    public void begin(MinecraftServer server, int ticks) {
        left = total = ticks;
        blast = -1;
        quake = 30;
        someoneOut = false;
        rush = null;
        ran.clear();
        Lifts.get(server).setDirty();
        Ruin.blackout(server, shaft.id, shaft.epoch);
        for (ServerPlayer player : below(server)) {
            count(player);
            sound(player, ModSounds.ANNEX_BLAST.get(), 0.55f, 1.35f);
        }
    }

    /** For commands: now. */
    public void hurry() {
        if (left > SOON) left = SOON;
    }

    private List<ServerPlayer> below(MinecraftServer server) {
        return shaft.under(server, p -> p.isAlive() && !p.isSpectator() && Ruin.under(p, shaft.id, shaft.epoch));
    }

    private void count(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.COUNT, left));
    }

    private static void sound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        player.playNotifySound(sound, SoundSource.AMBIENT, volume, pitch);
    }

    /** Those who can feel it above ground. */
    private List<ServerPlayer> above(MinecraftServer server) {
        ServerLevel level = server.getLevel(shaft.world);
        return level == null ? List.of() : level.getPlayers(p -> p.blockPosition().closerThan(shaft.top, 160));
    }

    void tick(MinecraftServer server, Lifts lifts) {
        if (!running()) return;
        ServerLevel under = server.getLevel(Lift.floor(Underground.FLOORS - 1));
        if (under == null) return;
        lifts.setDirty();
        List<ServerPlayer> below = below(server);
        if (left >= 0) {
            Lift here = shaft.end(server, shaft.at);
            if (rush != null) { // the clock waits for them
                if (rush.tick()) return;
                rush = null;
            }
            if (shaft.phase == Lifts.Phase.IDLE && shaft.below() && here != null) {
                if (left % 2 == 0 && (rush = Rush.begin(here, below, ran, left)) != null) {
                    shaft.boarding.forEach(Boarding::stop);
                    shaft.boarding.clear();
                    return;
                }
                List<ServerPlayer> aboard = Lifts.players(here);
                if (left < total - 40 && !aboard.isEmpty() && here.door() != null && here.door().opening() && !here.door().moving() && below.stream().allMatch(p -> aboard.contains(p) && in(here, p))) { // nobody is left to wait for
                    shaft.want = Lifts.NONE;
                    lifts.send(server, shaft, Lifts.TOP);
                }
            }
            int core = Underground.FLOORS - 1; // the car comes down for whoever set it off, if nobody is using it
            if (left % 40 == 0 && shaft.phase == Lifts.Phase.IDLE && shaft.at != core && shaft.end(server, shaft.at) != null && Lifts.players(shaft.end(server, shaft.at)).isEmpty()
                    && below.stream().anyMatch(p -> Lift.index(p.level()) == core)) lifts.send(server, shaft, core);
            if (left > SOON && someoneOut && below.isEmpty()) left = SOON;
            if (left % 20 == 0 || left == total) below.forEach(this::count);
            Klaxons.ring(server, shaft.id, shaft.epoch, 2, left < 600);
            float how = 1 - left / (float) Math.max(1, total);
            if (left % 6 == 0) Ruin.crumble(under, below, how);
            if (--quake <= 0) {
                quake = (int) (140 - 90 * how) + under.random.nextInt(40);
                Ruin.quake(under, below, how);
                for (ServerPlayer player : below) {
                    PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.QUAKE, (int) (35 + 65 * how)));
                    sound(player, ModSounds.ANNEX_QUAKE.get(), 0.6f + 0.5f * how, 0.9f + under.random.nextFloat() * 0.2f);
                }
            }
            if (--left < 0) {
                blast = 0;
                for (ServerPlayer player : below) {
                    PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.BLAST, inCar(server, player) ? 0 : REACHES));
                    sound(player, ModSounds.ANNEX_BLAST.get(), 1.2f, 1);
                }
                for (ServerPlayer player : above(server)) {
                    PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.QUAKE, 100));
                    sound(player, ModSounds.ANNEX_BLAST.get(), 0.9f, 0.7f);
                }
                Ruin.quiet(server, shaft.id);
            }
            return;
        }
        Lift car = shaft.end(server, shaft.below() ? shaft.at : 0);
        List<ServerPlayer> riders = Lifts.players(car).stream().filter(p -> p.isAlive() && !p.isSpectator()).toList();
        if (shaft.phase == Lifts.Phase.IDLE && shaft.below() && blast < 20 && (!riders.isEmpty() || Parting.anyoneNear(car)) || shaft.phase == Lifts.Phase.IDLE && shaft.below() && !riders.isEmpty()) lifts.send(server, shaft, Lifts.TOP); // it does not wait to be told
        if (blast % 5 == 0 && blast > 10) for (ServerPlayer player : riders) if (!in(car, player) && !Parting.has(player)) { // out of the doorway
            Vec3 to = Vec3.atBottomCenterOf(car.at(0, 0, 0));
            player.stopRiding();
            player.teleportTo(car.level(), to.x, to.y, to.z, player.getYRot(), player.getXRot());
        }
        if (blast == 12) Lifts.tell(riders, LiftPayload.Step.HIT);
        if (blast % 25 == 10 && blast < 120) Ruin.quake(under, below, 1);
        if (++blast >= REACHES) for (ServerPlayer player : below) if (!inCar(server, player) && !Parting.has(player)) player.hurt(new DamageSource(under.registryAccess().holderOrThrow(LOST)), Float.MAX_VALUE);
        if (blast < REACHES + 20 || shaft.phase != Lifts.Phase.IDLE || shaft.below() && !riders.isEmpty()) return;
        // nothing is left of it. The car is up here, whatever became of the one below
        left = blast = -1;
        times++;
        opens = server.overworld().getGameTime() + CHOKED;
        shaft.epoch++;
        shaft.built = false;
        shaft.at = shaft.to = shaft.left = Lifts.TOP;
        shaft.deepest = -1;
        shaft.dents.clear();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(player, new AnnexEndPayload(Step.OVER, 0));
        Halcyon.LOGGER.info("The underground of lift {} is gone, for the {}. time", shaft.id, times);
    }

    /** Right in it, and not in the doorway. */
    private static boolean in(Lift car, ServerPlayer player) {
        return net.minecraft.world.phys.AABB.encapsulatingFullBlocks(car.at(-2, 0, -2), car.at(2, 3, 2)).contains(player.position());
    }

    private boolean inCar(MinecraftServer server, ServerPlayer player) {
        Lift car = shaft.end(server, shaft.below() ? shaft.at : 0);
        return car.level() == player.level() && car.inside().intersects(player.getBoundingBox());
    }

    /** These have come up while it was going on. */
    void out(MinecraftServer server, List<ServerPlayer> players) {
        if (!running() || players.isEmpty()) return;
        someoneOut = true;
        for (ServerPlayer player : players) if (player.isAlive()) Escape.remember(player, shaft.id);
        Escape.morning(server);
    }

    // ---- and it comes back harder
    /** Half as much again in health the first time and in the end twice as much, and they hit up to 60% harder. */
    public static void toughen(Mob mob, int times) {
        if (times <= 0 || !EntityType.getKey(mob.getType()).getNamespace().equals(Halcyon.MODID)) return;
        boolean fresh = give(mob.getAttribute(Attributes.MAX_HEALTH), Math.min(1, 0.25 + 0.25 * times));
        give(mob.getAttribute(Attributes.ATTACK_DAMAGE), Math.min(0.6, 0.2 * times));
        if (fresh) mob.setHealth(mob.getMaxHealth());
    }

    private static boolean give(@javax.annotation.Nullable AttributeInstance attribute, double more) {
        if (attribute == null || attribute.hasModifier(TOUGHER)) return false;
        attribute.addPermanentModifier(new AttributeModifier(TOUGHER, more, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        return true;
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Lift.below(level) || !(event.getEntity() instanceof Mob mob)) return;
        Meltdown melt = Lifts.get(level.getServer()).melt(Underground.id(mob.getX()));
        if (melt != null) toughen(mob, melt.times);
    }

    void load(CompoundTag tag) {
        times = tag.getInt("Destroyed");
        opens = tag.getLong("Opens");
        if (!tag.contains("Melt")) return;
        CompoundTag t = tag.getCompound("Melt");
        left = t.getInt("Left");
        blast = t.getInt("Blast");
        total = t.getInt("Total");
        someoneOut = t.getBoolean("Out");
        quake = 40;
    }

    void save(CompoundTag tag) {
        tag.putInt("Destroyed", times);
        tag.putLong("Opens", opens);
        if (!running()) return;
        CompoundTag t = new CompoundTag();
        t.putInt("Left", left);
        t.putInt("Blast", blast);
        t.putInt("Total", total);
        t.putBoolean("Out", someoneOut);
        tag.put("Melt", t);
    }
}
