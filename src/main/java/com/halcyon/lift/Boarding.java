package com.halcyon.lift;

import com.halcyon.hunt.Down;
import com.halcyon.network.BoardingPayload;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Somebody pushes the button beside a lift's doors, waits for them to part, steps in and turns round to the panel. Until then they are walked;
 * the way is worked out here, the same on the server and in their game, and what they see of it is in client/BoardingView.java.
 * Whatever hurts them meanwhile gives them their legs back at once. Places are those of {@link Parting}.
 */
public final class Boarding {
    /** The finger is on the button, and off it again. */
    public static final int PUSH = 9, PUSHED = 15;
    /** From where they can get through the doors: in the middle of the car, and turned round. */
    public static final int IN = 26, TURNED = 42;
    /** Where the button is, and where they stand to reach it. */
    public static final Vec3 BUTTON = new Vec3(-3, 1.5, 3.62);
    private static final Vec3 AT_BUTTON = new Vec3(-2.62, 0, 4.42), BEFORE = new Vec3(0, 0, 4.75);
    private static final double[][] ROOM = {{0, 0}, {0.95, -0.2}, {-0.95, -0.2}, {0, -1.05}, {0.95, -1.05}, {-0.95, -1.05}};

    private final ServerPlayer who;
    private final Lift car;
    private final Vec3 from, to;
    private final int pass;
    private final boolean push;
    private float health;
    private int time;

    private Boarding(ServerPlayer who, Lift car, Vec3 from, Vec3 to, int pass, boolean push) {
        this.who = who; this.car = car; this.from = from; this.to = to; this.pass = pass; this.push = push;
        health = who.getHealth() + who.getAbsorptionAmount();
    }

    /** Whether somebody can be walked in: on their own two feet, with nobody in their arms, and not sneaking, which only opens the doors. */
    static boolean can(ServerPlayer p, Lift car) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isShiftKeyDown() || Down.is(p) || Down.held(p) != null || Parting.has(p)) return false;
        Vec3 at = Parting.local(car.middle(), car.facing(), p.position());
        return p.level() == car.level() && at.z > 3.5 && at.z < 9 && Math.abs(at.x) < 4.9 && Math.abs(at.y) < 1.2;
    }

    /** @param push whether they are at the button, or have called the car before and it is there now */
    static Boarding begin(ServerPlayer p, Lift car, int opens, boolean push, List<Boarding> others) {
        Vec3 to = null;
        for (double[] r : ROOM) {
            Vec3 spot = new Vec3(r[0], 0, r[1]), world = Parting.world(car.middle(), car.facing(), spot);
            if (others.stream().anyMatch(b -> b.to.equals(spot)) || Lifts.players(car).stream().anyMatch(o -> o != p && !o.isPassenger() && o.position().distanceToSqr(world) < 0.7)) continue;
            to = spot;
            break;
        }
        if (to == null) to = Vec3.ZERO;
        Vec3 from = Parting.local(car.middle(), car.facing(), p.position());
        int start = push ? PUSHED : 0, walk = (int) Math.ceil((push ? AT_BUTTON : from).distanceTo(BEFORE) / 0.17);
        Boarding made = new Boarding(p, car, from, to, Math.max(start + walk, opens + 4), push);
        p.stopUsingItem();
        p.closeContainer();
        PacketDistributor.sendToPlayer(p, new BoardingPayload(p.getId(), car.middle(), car.facing(), from, to, made.pass, push));
        com.halcyon.Halcyon.LOGGER.info("BOARDING {} at {}, through the doors after {}", p.getScoreboardName(), car.middle().toShortString(), made.pass);
        return made;
    }

    /** Where their feet are, t ticks into it. */
    public static Vec3 feet(float t, Vec3 from, Vec3 to, int pass, boolean push) {
        Vec3 at = push ? from.lerp(AT_BUTTON, Parting.ramp(t, 0, PUSH - 1)) : from;
        double z = Mth.lerp(Parting.ramp(t, pass, pass + IN), 0, 1);
        at = at.lerp(BEFORE, Parting.ramp(t, push ? PUSHED : 0, pass)).lerp(to, z);
        return new Vec3(at.x, Math.max(0, at.y), at.z);
    }

    public static int ends(int pass) { return pass + TURNED; }

    boolean is(ServerPlayer p) { return who == p; }

    /** @return false once they are in there, or something came between */
    boolean tick() {
        int t = ++time;
        float now = who.getHealth() + who.getAbsorptionAmount();
        if (who.isRemoved() || !who.isAlive() || who.level() != car.level() || who.isPassenger() || Down.is(who) || Parting.has(who) || now < health - 0.01f) {
            stop();
            return false;
        }
        health = now;
        if (push && t == PUSH - 3) who.swing(InteractionHand.MAIN_HAND);
        Vec3 w = Parting.world(car.middle(), car.facing(), feet(t, from, to, pass, push));
        who.setPos(w.x, w.y, w.z);
        who.setDeltaMovement(Vec3.ZERO);
        who.fallDistance = 0;
        return t < ends(pass);
    }

    void stop() {
        PacketDistributor.sendToPlayer(who, new BoardingPayload(who.getId(), car.middle(), car.facing(), from, to, -1, push));
        com.halcyon.Halcyon.LOGGER.info("BOARDING {} is broken off at {}", who.getScoreboardName(), time);
    }
}
