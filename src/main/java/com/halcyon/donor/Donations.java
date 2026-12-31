package com.halcyon.donor;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.facility.Tasks;
import com.halcyon.hunt.Noise;
import com.halcyon.network.DonorPayload;
import com.halcyon.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * What happens at the machines that run on blood. An arm goes in, the needle finds it, and for as long as they hold still it drinks. The right blood fills it.
 * The wrong one clots: it chokes on that, loudly, and keeps a quarter, so that nobody is ever stuck for having been born with another. A bag from the floor
 * does as well as an arm. It never kills. It leaves a hole that drips for a while, and that can be smelled.
 */
public final class Donations {
    /** What a machine is for. Tasks has the ones of the Annex. */
    public interface Owner {
        boolean live();
        boolean finished();
        int wanted();
        /** Quarters of a health point of the right blood. */
        int need();
        void done(ServerPlayer player);
        /** Whoever lives here smells it. */
        void smell(ServerPlayer player);
    }

    /** Ticks until the needle is in, then for each health point, for a bag to run out, and between two that it calls everything for. */
    public static final int STAB = 14, SIP = 12, BAG = 80, SMELL = 400;
    private static final double REACH = 2.6;
    /** What it leaves them, and how much they need to have before it takes any more. */
    private static final float LEAST = 2, ENOUGH = 4;

    /** Until when the hole in somebody's arm drips. */
    private static final Map<UUID, Long> WOUNDS = new HashMap<>();

    private Donations() {}

    public static void onHold(DonorPayload hold, IPayloadContext context) {
        context.enqueueWork(() -> { if (context.player() instanceof ServerPlayer player) hold(player, hold.at(), hold.in()); });
    }

    public static void hold(ServerPlayer player, BlockPos at, boolean in) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof DonorEntity machine)) return;
        if (!in) {
            if (machine.who == player) letGo(level, machine, false);
            return;
        }
        if (machine.who != null || machine.bag >= 0 || machine.finished || !able(player, machine)) return;
        if (!machine.live) {
            sound(level, at, ModSounds.LAMP_TICK.get(), 1, .5f);
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof BloodBag) {
            machine.bag = machine.card = BloodBag.type(held);
            machine.bagTicks = 0;
            machine.who = null;
            machine.last = player;
            held.consume(1, player);
            sound(level, at, ModSounds.CURE_STAB.get(), .8f, .7f);
            machine.changed();
            return;
        }
        if (player.getHealth() < ENOUGH && !player.isCreative()) { // nothing left to take: the needle does not even come down
            sound(level, at, ModSounds.LAMP_TICK.get(), 1, .4f);
            return;
        }
        machine.who = machine.last = player;
        machine.donor = player.getId();
        machine.ticks = 0;
        machine.changed();
        sound(level, at, ModSounds.GORE_GRAB.get(), .5f, 1.3f);
    }

    private static boolean able(Player player, DonorEntity machine) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.level() == machine.getLevel() && player.getEyePosition().closerThan(Vec3.atCenterOf(machine.getBlockPos()), REACH);
    }

    private static Owner owner(ServerLevel level, BlockPos at, DonorEntity machine) {
        Owner task = Tasks.vein(level, at);
        if (task != null) return task;
        return new Owner() { // one that a player put up themselves
            @Override public boolean live() { return true; }
            @Override public boolean finished() { return machine.finished; }
            @Override public int wanted() { return BloodType.ASKED[Math.floorMod(at.hashCode(), BloodType.ASKED.length)]; }
            @Override public int need() { return 48; }
            @Override public void done(ServerPlayer player) {}
            @Override public void smell(ServerPlayer player) {}
        };
    }

    static void tick(ServerLevel level, BlockPos at, DonorEntity machine) {
        boolean busy = machine.who != null || machine.bag >= 0;
        if (!busy && (level.getGameTime() + at.hashCode()) % 20 != 0) return;
        Owner owner = owner(level, at, machine);
        if (machine.live != owner.live() || machine.need != owner.need() || machine.finished != owner.finished()) {
            machine.live = owner.live();
            machine.need = owner.need();
            if (machine.finished && !owner.finished()) machine.blood = 0; // whatever it was for has been undone
            machine.finished = owner.finished();
            machine.changed();
        }
        if (machine.finished || !machine.live) {
            if (machine.who != null) letGo(level, machine, false);
            return;
        }
        if (machine.bag >= 0) bag(level, at, machine, owner);
        else if (machine.who instanceof ServerPlayer player) arm(level, at, machine, owner, player);
    }

    private static void bag(ServerLevel level, BlockPos at, DonorEntity machine, Owner owner) {
        boolean suits = BloodType.suits(machine.bag, owner.wanted());
        if (++machine.bagTicks % 10 == 0) take(level, at, machine, suits, suits ? 3 : machine.bagTicks % 20 == 0 ? 2 : 0);
        if (machine.bagTicks == 20 && !suits) choke(level, at, machine, null);
        if (machine.bagTicks % 16 == 0) sound(level, at, ModSounds.HEARTBEAT.get(), .8f, 1.1f);
        if (machine.bagTicks >= BAG || machine.blood >= machine.need) {
            machine.bag = -1;
            machine.bad = false;
            machine.changed();
            full(level, at, machine, owner);
        }
    }

    private static void arm(ServerLevel level, BlockPos at, DonorEntity machine, Owner owner, ServerPlayer player) {
        boolean struck = player.hurtTime > 0 && player.hurtTime == player.hurtDuration && machine.ticks > 0;
        if (struck || !able(player, machine)) {
            letGo(level, machine, machine.ticks >= STAB); // torn out
            return;
        }
        int t = ++machine.ticks, type = BloodType.of(player);
        if (t < STAB) return;
        boolean suits = BloodType.suits(type, owner.wanted());
        Vec3 vein = machine.vein();
        if (t == STAB) {
            Halcyon.LOGGER.info("CHECK donor {} has {}, wanted {}", player.getScoreboardName(), BloodType.NAMES[type], BloodType.NAMES[owner.wanted()]);
            sound(level, at, ModSounds.CURE_STAB.get(), 1, .75f);
            sound(level, at, ModSounds.CURE_FLOW.get(), .9f, .7f);
            Blood.burst(level, vein, new Vec3(machine.facing().getStepX() * .4, .5, machine.facing().getStepZ() * .4), 2, Blood.Kind.RED);
            Noise.emit(level, vein, 16, player);
            if (level.getGameTime() - machine.smelt > SMELL) {
                machine.smelt = level.getGameTime();
                owner.smell(player);
            }
            return;
        }
        if (t % 14 == 0) sound(level, at, ModSounds.HEARTBEAT.get(), .9f, suits ? 1.15f : 1.5f);
        if (t == STAB + SIP * 2) {
            machine.card = type;
            if (!suits) choke(level, at, machine, player);
        } else if (!suits && (t - STAB) % (SIP * 5) == 0) choke(level, at, machine, player);
        if ((t - STAB) % SIP != 0) return;
        if (!player.isCreative()) {
            player.setHealth(Math.max(LEAST, player.getHealth() - 1)); // no armour helps against that
            player.causeFoodExhaustion(.4f);
        }
        WOUNDS.put(player.getUUID(), Math.min(level.getGameTime() + 1800, Math.max(level.getGameTime(), WOUNDS.getOrDefault(player.getUUID(), 0L)) + 200));
        take(level, at, machine, suits, suits ? 4 : 1);
        Noise.emit(level, vein, 14, player);
        if (machine.blood >= machine.need) {
            letGo(level, machine, false);
            full(level, at, machine, owner);
        } else if (player.getHealth() <= LEAST && !player.isCreative()) { // drunk dry: they sink down in front of it
            letGo(level, machine, false);
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 90, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 2, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, false, false, false));
            Halcyon.LOGGER.info("CHECK donor {} has nothing left", player.getScoreboardName());
        }
    }

    private static void take(ServerLevel level, BlockPos at, DonorEntity machine, boolean suits, int quarters) {
        machine.blood = Math.min(machine.need, machine.blood + quarters);
        machine.bad = !suits;
        machine.changed();
    }

    private static void full(ServerLevel level, BlockPos at, DonorEntity machine, Owner owner) {
        if (machine.blood < machine.need || machine.finished) return;
        machine.finished = true;
        machine.changed();
        sound(level, at, ModSounds.TERMINAL_YES.get(), 1, .6f);
        sound(level, at, ModSounds.CURE_RELIEF.get(), 1.2f, .5f);
        Halcyon.LOGGER.info("CHECK donor machine at {} is full", at);
        if (machine.last != null) owner.done(machine.last);
    }

    /** It gets blood that clots in it, and brings some of that up again. */
    private static void choke(ServerLevel level, BlockPos at, DonorEntity machine, @Nullable ServerPlayer player) {
        Vec3 out = machine.vein().add(0, .15, 0);
        sound(level, at, ModSounds.FIT_VOMIT_BLOOD.get(), 1.3f, .6f);
        Blood.burst(level, out, new Vec3(machine.facing().getStepX(), .25, machine.facing().getStepZ()), 7, Blood.Kind.MIXED);
        Noise.emit(level, out, 34, player == null ? machine.last : player);
        machine.bad = true;
    }

    private static void letGo(ServerLevel level, DonorEntity machine, boolean torn) {
        Player player = machine.who;
        machine.who = null;
        machine.donor = -1;
        machine.bad = false;
        machine.changed();
        if (player == null || machine.ticks < STAB) return;
        sound(level, machine.getBlockPos(), torn ? ModSounds.GORE_TEAR.get() : ModSounds.CURE_PULL.get(), torn ? .8f : .9f, torn ? 1.3f : .8f);
        if (!torn || !player.isAlive()) return;
        Blood.burst(level, machine.vein(), new Vec3(machine.facing().getStepX(), .4, machine.facing().getStepZ()), 6, Blood.Kind.RED);
        if (!player.isCreative() && player.getHealth() > LEAST + 1) player.setHealth(player.getHealth() - 1);
    }

    /** Whether the hole in their arm is still open. The Director asks: that is as good as being badly hurt. */
    public static boolean drips(Player player) {
        Long until = WOUNDS.get(player.getUUID());
        return until != null && player.level().getGameTime() < until;
    }

    public static void onPlayer(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || WOUNDS.isEmpty() || player.tickCount % 30 != 0 || !WOUNDS.containsKey(player.getUUID())) return;
        if (!player.isAlive() || !drips(player)) {
            WOUNDS.remove(player.getUUID());
            return;
        }
        Vec3 left = new Vec3(Math.cos(Math.toRadians(player.yBodyRot)), 0, Math.sin(Math.toRadians(player.yBodyRot)));
        Blood.hit(player, player.position().add(left.scale(.38)).add(0, .75, 0), new Vec3(0, -1, 0), .7f, Blood.Style.CUT);
    }

    public static void onStop(ServerStoppedEvent event) {
        WOUNDS.clear();
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent sound, float loud, float pitch) {
        level.playSound(null, at, sound, SoundSource.BLOCKS, loud, pitch);
    }
}
