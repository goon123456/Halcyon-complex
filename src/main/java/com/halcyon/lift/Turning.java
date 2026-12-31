package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Outgrowth;
import com.halcyon.hunt.Down;
import com.halcyon.infection.Infection;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * On the way up from an Annex that is going: whoever has taken it with them in their blood does not get out. They stand up in the middle of the car, look at
 * their own arm, and die of it in front of everybody else, who then has to deal with what comes out of them. The car waits for how that ends, but not for ever.
 * client/Daylight.java has what they see themselves and client/TurningView.java what the others see; from their death on it is {@link Ending.Kind#BIRTH}.
 */
public final class Turning {
    /** From when they stand up until they are dead. client/Daylight.java begins its scene at {@link #FROM} and has reached this many ticks more by then. */
    public static final int LASTS = 150, FROM = 56;
    /** How long the others have for it before the doors open all the same. */
    private static final int FIGHT = 20 * 40;
    /** Nobody has room to run in there, so there is less of it: this much of what it would have, shared by all of them. */
    private static final float SMALLER = 0.4f;
    /** Where they stand, as {@link Parting} measures it. They look into the car. */
    private static final double[][] SPOTS = {{0, 1.1}, {1.25, 0.9}, {-1.25, 0.9}, {0.6, -0.4}, {-0.6, -0.4}};
    /** Those that nobody rides in a lift with: from the command. */
    private static final List<Turning> LOOSE = new ArrayList<>();

    private record One(UUID who, Vec3 at, float yaw) {}

    private final ServerLevel level;
    @Nullable private final Lift car;
    private final List<One> all = new ArrayList<>();
    private final List<Outgrowth> out = new ArrayList<>();
    private int time;

    private Turning(ServerLevel level, @Nullable Lift car) {
        this.level = level;
        this.car = car;
    }

    /** Null if nobody in there has it. */
    @Nullable
    static Turning begin(Lift car) {
        List<ServerPlayer> ill = Lifts.players(car).stream().filter(p -> p.isAlive() && Infection.taken(p) && !Infection.immune(p) && !Down.is(p) && !Parting.has(p)).toList();
        if (ill.isEmpty()) return null;
        Turning made = new Turning(car.level(), car);
        Direction in = car.facing().getOpposite();
        for (int i = 0; i < ill.size(); i++) {
            double[] s = SPOTS[i % SPOTS.length];
            if (Seat.of(ill.get(i)) != null) Seat.of(ill.get(i)).discard();
            if (Down.held(ill.get(i)) != null) Down.held(ill.get(i)).release();
            made.add(ill.get(i), Parting.world(car.middle(), car.facing(), new Vec3(s[0], 0, s[1])), in.toYRot());
        }
        made.start();
        return made;
    }

    /** Where somebody stands, whether they have it or not. */
    public static void begin(ServerPlayer player) {
        Turning made = new Turning(player.serverLevel(), null);
        made.add(player, player.position(), player.getYRot());
        made.start();
        LOOSE.add(made);
    }

    static void tickLoose() { LOOSE.removeIf(t -> !t.tick()); }

    static void forget() { LOOSE.clear(); }

    private void add(ServerPlayer p, Vec3 at, float yaw) {
        all.add(new One(p.getUUID(), at, yaw));
        p.stopUsingItem();
        p.closeContainer();
    }

    private void start() {
        for (One one : all) {
            ServerPlayer p = player(one);
            put(p, one);
            Escape.turn(p, one.yaw);
            for (ServerPlayer o : level.players()) if (o != p && o.blockPosition().closerThan(p.blockPosition(), 48)) PacketDistributor.sendToPlayer(o, new AnnexEndPayload(AnnexEndPayload.Step.TURNS, p.getId()));
        }
        Halcyon.LOGGER.info("TURNING {} of {} aboard", all.size(), car == null ? all.size() : Lifts.players(car).size());
    }

    @Nullable
    private ServerPlayer player(One one) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(one.who);
        return p != null && p.isAlive() && p.level() == level ? p : null;
    }

    private static void put(ServerPlayer p, One one) {
        p.setPos(one.at.x, one.at.y, one.at.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.setYRot(one.yaw);
        p.setYBodyRot(one.yaw);
        p.setYHeadRot(one.yaw);
    }

    /** @return false once the lift can go on */
    boolean tick() {
        int t = ++time;
        if (t < LASTS) {
            for (One one : all) {
                ServerPlayer p = player(one);
                if (p == null) continue;
                put(p, one);
                if (t == 36 || t == 98) level.playSound(null, p.blockPosition(), ModSounds.ANNEX_TURNING.get(), SoundSource.PLAYERS, 1, t < 60 ? 1 : 0.86f);
                if (t == 118) level.playSound(null, p.blockPosition(), ModSounds.ENDING_BREATH.get(), SoundSource.PLAYERS, 1, 1.1f);
                if (t == LASTS - 6) level.playSound(null, p.blockPosition(), ModSounds.ENDING_GASP.get(), SoundSource.PLAYERS, 1, 1);
            }
            if (car != null) car.lamps(!(t < 3 || t > 5 && t < 9 || t > 96 && t < 99 || t > 104 && t < 106 || t > 138 && t < 141), true);
            return true;
        }
        if (t == LASTS) die();
        int since = t - LASTS;
        if (car != null && since > Ending.HOWL && since < Ending.BURST + 12) car.lamps(level.random.nextInt(5) > 0, true);
        if (car != null && since == Ending.BURST) Lifts.tell(Lifts.players(car), LiftPayload.Step.HIT);
        if (since < Ending.Kind.BIRTH.length + 10) return true;
        if (since == Ending.Kind.BIRTH.length + 10 && car != null) car.lamps(true, true);
        boolean lives = out.stream().anyMatch(o -> o.isAlive() && !o.isRemoved());
        boolean anyone = car != null && Lifts.players(car).stream().anyMatch(p -> p.isAlive() && !p.isSpectator() && !Down.is(p));
        if (lives && anyone && since < Ending.Kind.BIRTH.length + FIGHT) return true;
        Halcyon.LOGGER.info("TURNING is over after {}: alive {}, anyone left {}", t, lives, anyone);
        return false;
    }

    private void die() {
        for (One one : all) {
            ServerPlayer p = player(one);
            if (p == null) continue;
            Escape.stop(p);
            Outgrowth it = null;
            for (int i = 0; i < 3 && p.isAlive(); i++) { // nothing they hold in their hands helps them now
                for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).is(Items.TOTEM_OF_UNDYING)) p.setItemInHand(hand, ItemStack.EMPTY);
                it = Infection.turn(p);
            }
            if (it == null) continue;
            if (car != null) {
                it.getAttribute(Attributes.MAX_HEALTH).setBaseValue(it.getAttribute(Attributes.MAX_HEALTH).getBaseValue() * SMALLER / all.size());
                it.setHealth(it.getMaxHealth());
            }
            out.add(it);
            Halcyon.LOGGER.info("TURNING {} is dead: {}, health {}", p.getScoreboardName(), !p.isAlive(), it.getHealth());
        }
        if (car != null) for (ServerPlayer p : Lifts.players(car)) { // they had better get up
            if (Seat.of(p) != null) Seat.of(p).lock(false);
            Seat.stand(p);
        }
    }

    /** While it goes dark and everybody is moved, what is in there with them does nothing. */
    static void hold(Lift car, boolean still) {
        for (Outgrowth it : car.level().getEntitiesOfClass(Outgrowth.class, car.inside())) it.setNoAi(still);
    }
}
