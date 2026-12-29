package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A wolf made of midnight latex. It has always seen you first. It stands far off and watches; look back at it and it is gone,
 * and the next time it is nearer. The third time it does not go. It pulls people in half.
 */
public class Nocturnal extends Butcher {
    public static final ResourceKey<DamageType> TORN = damage("torn");
    private static final int[] RINGS = {24, 16, 10};

    private int ring, looked;

    public Nocturnal(EntityType<? extends Nocturnal> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 200).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    @Override public Tearing tearing() { return Tearing.PULL; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 7; }
    @Override protected double strikeReach() { return 1.45; }
    @Override protected ResourceKey<DamageType> death() { return TORN; }
    @Override protected SoundEvent strikeSound() { return ModSounds.NOCTURNAL_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.NOCTURNAL_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.NOCTURNAL_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.NOCTURNAL_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.NOCTURNAL_DEATH.get(); }

    /** Walls do not matter to it. It knows. */
    @Override
    protected void roam() {
        wander(0.6);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(56, false);
        if (p == null) return;
        setTarget(p);
        ring = 0;
        enter(State.STALK);
    }

    @Override
    protected void special(State state, @Nullable Player p) {
        if (p == null) {
            enter(State.ROAM);
            return;
        }
        double d = distanceTo(p);
        boolean seen = hasLineOfSight(p);
        if (seen && d < 6.5) { // too near for games
            attack();
            return;
        }
        switch (state) {
            case STALK -> {
                getLookControl().setLookAt(p, 40, 30);
                boolean near = d < RINGS[ring];
                if (seen && near || stateTicks > 60 && seen && watchedBy(p) && d < 40) {
                    looked = 0;
                    enter(State.WATCH);
                } else go(p.position(), Pursuit.pace(this, p, d > RINGS[ring] + 10 ? 7 : 5));
                if (stateTicks > 1200) attack();
            }
            case WATCH -> {
                getNavigation().stop();
                face(p.position(), 10);
                getLookControl().setLookAt(p, 40, 30);
                if (stateTicks == 20) playSound(ModSounds.NOCTURNAL_WATCH.get(), 2.2f, 0.95f + random.nextFloat() * 0.1f);
                if (watchedBy(p)) looked++;
                if (looked > 16) {
                    if (++ring >= RINGS.length) attack();
                    else {
                        Vec3 away = DefaultRandomPos.getPosAway(this, 16, 7, p.position());
                        if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.7);
                        enter(State.SLIP);
                    }
                } else if (!seen && stateTicks > 30) enter(State.STALK);
                else if (stateTicks > 40 && d > RINGS[ring] + 6) enter(State.STALK); // they are walking off
                else if (stateTicks > 120) { // nobody looks round. So much the better
                    if (++ring >= RINGS.length) attack();
                    else enter(State.STALK);
                }
            }
            case SLIP -> {
                if (stateTicks > 70 || getNavigation().isDone() && stateTicks > 12) enter(State.STALK);
            }
            default -> enter(State.CHASE);
        }
    }

    private void attack() {
        ring = 0;
        playSound(ModSounds.NOCTURNAL_HOWL.get(), 3f, 0.96f + random.nextFloat() * 0.08f);
        enter(State.CHASE);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 7.6), Pursuit.pace(this, target, 7.6));
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case CHASE, SLIP -> new Vec3(0, 1.84, 0.80);
            case STALK -> new Vec3(0, 1.99, 0.64);
            case WATCH -> new Vec3(0, 2.25, 0.39);
            case STRIKE, SNATCH -> new Vec3(0, 1.94, 0.70);
            case KILL -> stateTicks > 38 && stateTicks < 60 ? new Vec3(0, 2.38, -0.08) : new Vec3(0, 2.10, 0.50);
            default -> new Vec3(0, 2.09, 0.55);
        };
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.24;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, 1);
        return head ? 1.01f : 0.85f;
    }
}
