package com.halcyon.hunt;

import com.halcyon.Config;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How creatures keep up with people. All speeds are in blocks a second. The rule they share: walking never gets anyone away.
 * Running does for as long as there is breath for it, and so does breaking their hold, a door, or not being heard.
 */
public final class Pursuit {
    /** How fast people are on their feet. */
    public static final double WALK = 4.32, SPRINT = 5.61;
    /** Slow things hunt at this. It gains on walkers, and loses ground to runners. */
    public static final double HEAVY = 5.4;
    /** How fast something still comes on while it winds up a blow. Running gets out of the way of it, walking does not. */
    public static final double PRESS = 5.2;
    /** How much faster they come at somebody who has run out of breath. */
    private static final double WINDED = 1.15;
    /** Speed on the ground, for each unit of the game's own speed squared. */
    private static final double GROUND = 0.98 / (1 - 0.546) * 20;

    private Pursuit() {}

    /** What to give the navigation so that it moves this fast. Wounds and effects still slow it. */
    public static double pace(Mob mob, double speed) {
        return Math.sqrt(speed * Config.CREATURE_SPEED.get() / GROUND) / mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
    }

    /** The same, coming at someone. It can hear when they have no run left in them. */
    public static double pace(Mob mob, LivingEntity target, double speed) {
        return pace(mob, target instanceof Player p && Stamina.winded(p) ? speed * WINDED : speed);
    }

    /** Where someone will be this many ticks from now if they keep going, or as far that way as nothing is in the way. */
    public static Vec3 ahead(LivingEntity target, double ticks) {
        Vec3 way = Pulse.velocity(target).multiply(1, 0, 1).scale(ticks);
        if (way.lengthSqr() < 0.01) return target.position();
        Vec3 from = target.position().add(0, 0.6, 0);
        HitResult hit = target.level().clip(new ClipContext(from, from.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        double clear = hit.getType() == HitResult.Type.MISS ? 1 : Math.max(0, hit.getLocation().distanceTo(from) - 0.5) / way.length();
        return target.position().add(way.scale(clear));
    }

    /** Where to run to so as to meet someone instead of ending up behind them. */
    public static Vec3 cutOff(Mob mob, LivingEntity target, double speed) {
        double d = mob.position().subtract(target.position()).horizontalDistance();
        return d < 3 ? ahead(target, 3) : ahead(target, Math.min(26, d / speed * 20));
    }

    /** One tick of coming on in the middle of something else, down to this much empty space between the two of them. */
    public static void press(Mob mob, LivingEntity target, double gap) {
        press(mob, target, gap, PRESS);
    }

    public static void press(Mob mob, LivingEntity target, double gap, double speed) {
        if (!mob.onGround() && !mob.isInWater()) return;
        Vec3 to = target.position().add(Pulse.velocity(target)).subtract(mob.position()).multiply(1, 0, 1);
        double far = to.length() - target.getBbWidth() / 2 - mob.getBbWidth() / 2 - gap;
        if (far <= 0.01 || Math.abs(target.getY() - mob.getY()) > 2) return;
        Vec3 step = to.normalize().scale(Math.min(far, speed * Config.CREATURE_SPEED.get() / 20));
        // not over an edge that it would not have walked over
        if (!mob.isInWater() && mob.level().noCollision(mob, mob.getBoundingBox().move(step.scale(2)).expandTowards(0, -2.5, 0))) return;
        Vec3 v = mob.getDeltaMovement();
        if (v.dot(step.normalize()) > step.length()) return; // already lunging
        mob.setDeltaMovement(step.x, v.y, step.z);
        mob.hasImpulse = true;
    }

    /** How fast someone is getting further away from it, in blocks a tick. Never less than nothing. */
    public static double leaving(Mob mob, LivingEntity target) {
        Vec3 out = target.position().subtract(mob.position()).multiply(1, 0, 1);
        return out.lengthSqr() < 0.01 ? 0 : Mth.clamp(Pulse.velocity(target).dot(out.normalize()), 0, 0.4);
    }
}
