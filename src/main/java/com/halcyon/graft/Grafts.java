package com.halcyon.graft;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Rime;
import com.halcyon.entity.Bound;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Foundling;
import com.halcyon.entity.Gob;
import com.halcyon.entity.Husk;
import com.halcyon.entity.Patient;
import com.halcyon.entity.Swallower;
import com.halcyon.hunt.Chill;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pulse;
import com.halcyon.hunt.Stamina;
import com.halcyon.infection.Infection;
import com.halcyon.network.GraftPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import io.netty.buffer.ByteBuf;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A piece of a boss in somebody: where it comes from, what it does for them, and what it does to them. One at a time, until they die. */
public final class Grafts {
    /** The last time it did something: when, for how long, what it has hold of or 0, and where to. */
    public record Use(long at, int ticks, int target, Vec3 to) {
        public static final Use NEVER = new Use(-100000, 0, 0, Vec3.ZERO);
        public static final StreamCodec<ByteBuf, Use> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Use::at, ByteBufCodecs.VAR_INT, Use::ticks, ByteBufCodecs.VAR_INT, Use::target,
                StreamCodec.composite(ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new), Use::to, Use::new);
    }

    /** How far the arm goes, how fast in blocks a tick, and how long it takes to close its hand. */
    public static final double REACH = 16, FAST = 1.5;
    public static final int CLOSES = 3;
    /** How long somebody breathes out, and how long they stand like iron. */
    public static final int BREATH = 14, BRACE = 90;
    /** How long the hands sew, how often they pull the thread tight, and how much that closes. */
    public static final int SEWS = 60;
    private static final int PULLS = 10;
    private static final float CLOSED = 2;
    private static final double BESIDE = 3.2;
    private static boolean sewing;
    private static final double GROWLS = 14, SMELT = 28, COLD = 7.5;
    /** Nothing bigger than this comes along when it is pulled. */
    private static final float HEAVY = 1.05f, STURDY = 150;
    /** What the Brood Mother's takes for each of them. */
    private static final float BIRTH = 4;
    /** What it costs to have somebody torn out, and how long somebody without a skin is rawer than they stay. */
    private static final float TORN = 5;
    private static final int RAW = 400;
    /** How long the dog is out, when its teeth meet, and how far off. */
    public static final int SNAP = 13, BITES = 5;
    private static final double JAWS = 3.1;

    private Grafts() {}

    public static Graft of(@Nullable Entity who) {
        return who instanceof Player p ? p.getData(ModAttachments.GRAFT) : Graft.NONE;
    }

    public static Use use(Player who) {
        return who.getData(ModAttachments.GRAFT_USE);
    }

    /** Ticks since it was last used. */
    public static long since(Player who) {
        return who.level().getGameTime() - use(who).at;
    }

    public static boolean braced(Player who) {
        return of(who) == Graft.LIVING_IRON && since(who) < BRACE;
    }

    /** In it goes. What was there before is given back. */
    public static void set(ServerPlayer who, Graft kind) {
        who.setData(ModAttachments.GRAFT, kind);
        who.setData(ModAttachments.GRAFT_USE, Use.NEVER);
        weigh(who);
    }

    // ------------------------------------------------------------------ where they come from

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player || !(event.getEntity().level() instanceof ServerLevel level)) return;
        Graft kind = Graft.of(event.getEntity().getType());
        if (kind != Graft.NONE) leave(level, event.getEntity(), kind, event.getSource().getEntity());
    }

    /** It comes off, and lands on the side of whoever did it, clear of the body. For any boss that comes later as well. */
    public static void leave(ServerLevel level, LivingEntity boss, Graft kind, @Nullable Entity by) {
        Player near = by instanceof Player p ? p : level.getNearestPlayer(boss, 60);
        Vec3 way = near == null ? Vec3.directionFromRotation(0, boss.getYRot()) : near.position().subtract(boss.position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : way.normalize();
        Vec3 from = boss.getBoundingBox().getCenter(), at = boss.position().add(0, 0.5, 0);
        for (double d = boss.getBbWidth() / 2 + 1.1; d > 0; d -= 0.4) {
            Vec3 to = boss.position().add(way.scale(d)).add(0, 0.5, 0);
            if (!level.noCollision(AABB.ofSize(to, 0.4, 0.4, 0.4)) || level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() != HitResult.Type.MISS) continue;
            at = to;
            break;
        }
        ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, kind.item(), way.x * 0.08, 0.22, way.z * 0.08);
        e.setDefaultPickUpDelay();
        e.setInvulnerable(true);
        level.addFreshEntity(e);
        Blood.burst(level, at, way.scale(0.2).add(0, 0.3, 0), 14, Blood.Kind.RED);
        level.playSound(null, at.x, at.y, at.z, ModSounds.GORE_TEAR.get(), boss.getSoundSource(), 1.6f, 0.8f);
    }

    /** It stays with what is left of them, and can be put in again. First of all, so that the Corpse mod finds it among the rest. */
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || of(p) == Graft.NONE || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemEntity e = new ItemEntity(p.level(), p.getX(), p.getY() + 0.6, p.getZ(), of(p).item());
        e.setDefaultPickUpDelay();
        event.getDrops().add(e);
        p.setData(ModAttachments.GRAFT, Graft.NONE);
    }

    public static void onClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && of(event.getOriginal()) != Graft.NONE) event.getEntity().setData(ModAttachments.GRAFT, of(event.getOriginal())); // only where everything is kept
    }

    // ------------------------------------------------------------------ when they want it to

    public static void onKey(GraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> { 
            if (!(context.player() instanceof ServerPlayer p)) return;
            if (payload.rude()) rude(p);
            else act(p);
        });
    }

    /** @return whether it did anything */
    public static boolean act(ServerPlayer who) {
        Graft kind = of(who);
        if (kind == Graft.NONE || !who.isAlive() || who.isSpectator() || Bound.of(who) != null || Down.is(who)) return false;
        boolean caught = Prompts.frozen(who) || who.getVehicle() instanceof LivingEntity;
        if (caught && kind != Graft.SHED_SKIN) return false;
        if (since(who) < kind.rest || kind == Graft.LONG_ARM && since(who) < use(who).ticks) return false;
        ServerLevel level = who.serverLevel();
        if (caught && !Prompts.slip(who)) return false; // before anything is spent on it
        switch (kind) {
            case LONG_ARM -> reach(level, who);
            case BILE_SAC -> {
                begin(who, 10, 0, Vec3.ZERO);
                Vec3 look = who.getLookAngle();
                Gob.spit(level, who, who.getEyePosition().add(look.scale(0.55)).add(0, -0.30, 0), look.scale(1.05).add(0, 0.10, 0), 0.6f);
                sound(who, ModSounds.PAUNCH_LOB.get(), 1.1f, 1.35f);
                Noise.emit(level, who.position(), 12, who);
            }
            case FROST_LUNGS -> {
                begin(who, BREATH, 0, Vec3.ZERO);
                sound(who, ModSounds.FROST_FREEZE.get(), 1.2f, 1.25f);
                sound(who, ModSounds.ENDING_BREATH.get(), 1, 0.8f);
                Noise.emit(level, who.position(), 12, who);
            }
            case LIVING_IRON -> {
                begin(who, BRACE, 0, Vec3.ZERO);
                sound(who, ModSounds.CAST_SET.get(), 1.3f, 1.1f);
                weigh(who);
                Noise.emit(level, who.position(), 14, who);
            }
            case BROOD_POUCH -> {
                if (who.getHealth() <= BIRTH + 1 && !who.isCreative()) return false; // there is not enough of them left for two
                begin(who, 14, 0, Vec3.ZERO);
                if (!who.isCreative()) who.setHealth(who.getHealth() - BIRTH);
                Vec3 look = who.getLookAngle(), from = who.position().add(0, 0.95, 0).add(look.multiply(1, 0, 1).normalize().scale(0.45));
                Foundling.bear(level, from, look.scale(0.72).add(0, 0.26, 0), who);
                sound(who, ModSounds.BROOD_LAY.get(), 1.1f, 1.25f);
                Blood.burst(level, from, look.scale(0.25), 12, Blood.Kind.RED);
            }
            case SEWING_HANDS -> {
                LivingEntity body = patient(who);
                if (body == null) return false;
                begin(who, SEWS, body == who ? 0 : body.getId(), body.position());
                sound(who, ModSounds.SURGEON_STRIKE.get(), 0.5f, 1.6f);
                Noise.emit(level, who.position(), 8, who);
            }
            case SEWN_PATIENT -> {
                if (who.getHealth() <= TORN + 1 && !who.isCreative()) return false;
                begin(who, 14, 0, Vec3.ZERO);
                if (!who.isCreative()) who.setHealth(who.getHealth() - TORN);
                Vec3 way = Vec3.directionFromRotation(0, who.getYRot());
                Patient.out(level, who, way);
                sound(who, ModSounds.WARD_RIP.get(), 1.1f, 1.2f);
                Blood.burst(level, who.position().add(0, 0.95, 0).add(way.scale(0.4)), way.scale(0.3), 18, Blood.Kind.RED);
                Noise.emit(level, who.position(), 14, who);
            }
            case SHED_SKIN -> {
                begin(who, 14, 0, Vec3.ZERO);
                Husk.shed(level, who);
                for (Mob m : level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(26), m -> m.getTarget() == who && m.getMaxHealth() < 500)) m.setTarget(null);
                Vec3 back = Vec3.directionFromRotation(0, who.getYRot()).scale(-0.55);
                who.setDeltaMovement(back.x, 0.18, back.z);
                who.hurtMarked = true;
                who.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 70, 1, false, false, false));
                sound(who, ModSounds.MOLT_PEEL.get(), 1.1f, 1.15f);
                Blood.burst(level, who.position().add(0, 1, 0), new Vec3(0, 0.25, 0), 26, Blood.Kind.RED);
            }
            case HOUND_HEAD -> {
                Mob at = ahead(who);
                Vec3 to = at == null ? null : at.getBoundingBox().getCenter().subtract(chest(who));
                begin(who, SNAP, at == null ? 0 : at.getId(), new Vec3(0, 0, to == null ? 1.45 : Mth.clamp(to.length() - at.getBbWidth() * 0.45 - 0.2, 0.25, 2.2))); // no further than its teeth have to go
                sound(who, ModSounds.DOG_GROWL.get(), 1, 1.25f);
                Noise.emit(level, who.position(), 10, who);
            }
            default -> {}
        }
        return true;
    }

    /** What the arm has hold of when it is only being rude, and for how long it is. */
    public static final int NOTHING = -1, RUDE = 46;

    /** It has one finger for anybody they look at. Only the arm has a hand big enough. */
    public static boolean rude(ServerPlayer who) {
        if (of(who) != Graft.LONG_ARM || !who.isAlive() || who.isSpectator() || Prompts.frozen(who) || Bound.of(who) != null || since(who) < Math.max(Graft.LONG_ARM.rest, use(who).ticks)) return false;
        begin(who, RUDE, NOTHING, who.position());
        sound(who, ModSounds.ENDING_BONES.get(), 0.7f, 1.7f);
        return true;
    }

    private static void begin(ServerPlayer who, int ticks, int target, Vec3 to) {
        who.setData(ModAttachments.GRAFT_USE, new Use(who.level().getGameTime(), ticks, target, to));
    }

    private static void sound(Player who, SoundEvent sound, float volume, float pitch) {
        who.level().playSound(null, who.getX(), who.getY() + 1.1, who.getZ(), sound, who.getSoundSource(), volume, pitch * (0.96f + who.getRandom().nextFloat() * 0.08f));
    }

    // ------------------------------------------------------------------ the arm

    /** Ticks it takes to get there, which are as many as it takes back. */
    public static int out(Vec3 from, Vec3 to) {
        return Math.max(3, Mth.ceil(from.distanceTo(to) / FAST));
    }

    /** Where it comes over their shoulder. */
    public static Vec3 root(Player who, float partial) {
        return who.getPosition(partial).add(0, who.isCrouching() ? 1.20 : 1.42, 0);
    }

    private static void reach(ServerLevel level, ServerPlayer who) {
        Vec3 eye = who.getEyePosition(), look = who.getLookAngle(), to = eye.add(look.scale(REACH));
        HitResult wall = level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
        Entity best = null;
        double nearest = 9e9, far = eye.distanceTo(to) + 0.6;
        for (Entity e : level.getEntities(who, new AABB(eye, to).inflate(1.2), e -> e.isAlive() && !e.isSpectator() && (e instanceof ItemEntity || e instanceof LivingEntity))) {
            Vec3 middle = e.getBoundingBox().getCenter(), on = eye.add(look.scale(Mth.clamp(middle.subtract(eye).dot(look), 0, far)));
            double off = Math.sqrt(e.getBoundingBox().distanceToSqr(on)), along = on.distanceTo(eye);
            if (off > (e instanceof ItemEntity ? 0.55 + along * 0.03 : 0.25) || !who.hasLineOfSight(e)) continue;
            double score = along + off * 6 - (e instanceof ItemEntity ? 1 : 0);
            if (score < nearest) {
                nearest = score;
                best = e;
            }
        }
        Vec3 at = best == null ? to : best.getBoundingBox().getCenter();
        begin(who, 2 * out(root(who, 1), at) + CLOSES, best == null ? 0 : best.getId(), at);
        sound(who, ModSounds.ENDING_BONES.get(), 0.9f, 1.35f);
        sound(who, ModSounds.GORE_STRETCH.get(), 0.8f, 1.2f);
    }

    /** What it has hold of comes back with it. */
    private static void arm(ServerLevel level, ServerPlayer who) {
        Use use = use(who);
        int t = (int) since(who), out = (use.ticks - CLOSES) / 2;
        if (use.target == NOTHING) return;
        if (use.target == 0 || t < out || t > use.ticks) {
            if (use.target == 0 && t == out && use.ticks > 0) level.playSound(null, use.to.x, use.to.y, use.to.z, ModSounds.VENT_CRAWL.get(), who.getSoundSource(), 0.6f, 1.3f);
            return;
        }
        Entity e = level.getEntity(use.target);
        if (e == null || !e.isAlive() || e.level() != level) return;
        if (t == out) {
            level.playSound(null, e.getX(), e.getY(), e.getZ(), ModSounds.GORE_GRAB.get(), who.getSoundSource(), 1, 1.2f);
            if (e instanceof LivingEntity body && !(e instanceof Player)) {
                body.hurt(who.damageSources().playerAttack(who), 5);
                Blood.hit(body, body.getBoundingBox().getCenter(), who.getLookAngle().scale(-0.4), 5, Blood.Style.CUT);
            }
        }
        if (t < out + CLOSES) return;
        if (e.distanceToSqr(root(who, 1)) > 40 * 40) return;
        Vec3 way = root(who, 1).subtract(e.getBoundingBox().getCenter());
        if (e instanceof ItemEntity item) {
            item.setDeltaMovement(way.length() < FAST ? way : way.normalize().scale(FAST));
            item.hasImpulse = true;
            item.fallDistance = 0;
            if (t >= use.ticks - 1 || way.length() < 1.6) {
                item.setNoPickUpDelay();
                item.playerTouch(who);
            }
        } else if (light(e) && way.length() > 1.7) {
            e.stopRiding();
            Vec3 v = way.normalize().scale(Math.min(1.15, way.length() * 0.4)).add(0, 0.10, 0);
            e.setDeltaMovement(v);
            e.hasImpulse = e.hurtMarked = true;
            e.resetFallDistance();
        }
    }

    /** Whether it can be pulled off its feet. People can, so that a friend can be got out of something. */
    private static boolean light(Entity e) {
        return e instanceof Player p ? Bound.of(p) == null : e instanceof LivingEntity body && body.getBbWidth() <= HEAVY && body.getMaxHealth() <= STURDY && body.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 1;
    }

    // ------------------------------------------------------------------ the breath

    private static void breathe(ServerLevel level, ServerPlayer who) {
        int t = (int) since(who);
        if (t >= BREATH) return;
        Vec3 mouth = who.getEyePosition().add(0, -0.18, 0).add(who.getLookAngle().scale(0.25)), look = who.getLookAngle();
        for (int i = 0; i < 9; i++) {
            Vec3 v = look.add(level.random.nextGaussian() * 0.16, level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.16);
            level.sendParticles(i < 4 ? ModParticles.FLAKE.get() : ModParticles.BREATH.get(), mouth.x + v.x * 0.4, mouth.y + v.y * 0.4, mouth.z + v.z * 0.4, 0, v.x, v.y, v.z, 0.42);
        }
        for (Entity e : level.getEntities(who, who.getBoundingBox().inflate(COLD), Entity::isAlive)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(mouth);
            if (to.length() - e.getBbWidth() / 2 > COLD || to.length() > 1.2 && to.normalize().dot(look) < 0.80 || !who.hasLineOfSight(e)) continue;
            e.clearFire();
            if (!(e instanceof LivingEntity body)) continue;
            if (e instanceof Player p) Chill.add(p, 0.05f);
            else {
                body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 110, 4, false, false), who);
                body.setTicksFrozen(Math.max(body.getTicksFrozen(), body.getTicksRequiredToFreeze() + 100));
                if (t % 5 == 2) body.hurt(body.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FREEZE, who), 4);
            }
        }
        for (int i = 0; i < 4; i++) {
            double d = 1 + level.random.nextDouble() * 5.5;
            Vec3 at = mouth.add(look.scale(d)).add(level.random.nextGaussian() * d * 0.14, 0, level.random.nextGaussian() * d * 0.14);
            BlockPos pos = BlockPos.containing(at);
            if (level.clip(new ClipContext(mouth, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() != HitResult.Type.MISS) continue;
            for (int down = 0; down < 3; down++) if (level.getBlockState(pos.below(down)).is(BlockTags.FIRE)) level.removeBlock(pos.below(down), false);
            for (int down = 0; down < 3; down++) if (!level.getBlockState(pos.below(down + 1)).isAir()) {
                Rime.freeze(level, pos.below(down), 0.6f);
                break;
            }
        }
    }

    // ------------------------------------------------------------------ the hands

    /** The one they look at, when that one is hurt and close enough. Otherwise themselves. Null when there is nothing to sew. */
    @Nullable
    private static Player patient(ServerPlayer who) {
        Vec3 eye = who.getEyePosition(), look = who.getLookAngle();
        Player best = null;
        double nearest = 9e9;
        for (Player p : who.level().getEntitiesOfClass(Player.class, who.getBoundingBox().inflate(BESIDE), p -> p != who && open(p) && who.distanceTo(p) < BESIDE && who.hasLineOfSight(p))) {
            double d = eye.distanceTo(p.getEyePosition());
            if (d < nearest && p.getBoundingBox().inflate(0.3).clip(eye, eye.add(look.scale(BESIDE + 1))).isPresent()) {
                nearest = d;
                best = p;
            }
        }
        return best != null ? best : open(who) ? who : null;
    }

    private static boolean open(Player p) {
        return p.isAlive() && !p.isSpectator() && p.getHealth() < p.getMaxHealth();
    }

    private static void sew(ServerLevel level, ServerPlayer who) {
        Use use = use(who);
        int t = (int) since(who);
        if (t <= 0 || t > use.ticks || t % PULLS != 0) return;
        Player body = use.target == 0 ? who : level.getEntity(use.target) instanceof Player p ? p : null;
        if (body == null || !open(body) || body.distanceTo(who) > BESIDE + 1) return;
        sewing = true;
        try {
            body.heal(CLOSED);
        } finally {
            sewing = false;
        }
        Vec3 at = body.position().add(0, 1.05, 0).add(Vec3.directionFromRotation(0, body.yBodyRot).scale(0.2));
        Blood.burst(level, at, new Vec3(0, 0.08, 0), 3, Blood.Kind.RED);
        level.playSound(null, at.x, at.y, at.z, ModSounds.GORE_STRETCH.get(), who.getSoundSource(), 0.5f, 1.5f + 0.2f * level.random.nextFloat());
    }

    /** They pick at whatever tries to close by itself: only a needle does it now, theirs or a friend's. */
    public static void onHeal(LivingHealEvent event) {
        if (!sewing && event.getEntity() instanceof Player p && of(p) == Graft.SEWING_HANDS) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ and all the time

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer who)) return;
        Graft kind = of(who);
        if (who.tickCount % 20 == 1) weigh(who);
        if (kind == Graft.NONE || !who.isAlive()) return;
        ServerLevel level = who.serverLevel();
        switch (kind) {
            case LONG_ARM -> arm(level, who);
            case SEWING_HANDS -> sew(level, who);
            case SEWN_PATIENT -> { // it is not happy there
                if (who.tickCount % 100 != 0 || since(who) < kind.rest || who.getRandom().nextInt(4) != 0) return;
                sound(who, ModSounds.PATIENT_CALL.get(), 0.9f, 1.05f);
                Noise.emit(level, who.position(), 14, who);
            }
            case SHED_SKIN -> {
                if (since(who) < RAW && who.tickCount % 12 == 0) Blood.burst(level, who.position().add(0, 0.7, 0), Vec3.ZERO, 1, Blood.Kind.RED);
            }
            case HOUND_HEAD -> hound(level, who);
            case BILE_SAC -> { if (who.tickCount % 40 == 0 && !Infection.immune(who)) smell(level, who); }
            case FROST_LUNGS -> {
                breathe(level, who);
                if (!Infection.immune(who) && who.isSprinting() && Pulse.moving(who) && !who.isPassenger()) Stamina.steal(who, 0.0035f);
                if (who.tickCount % 34 == 0) { // nobody else's can be seen in a warm room
                    Vec3 v = who.getLookAngle(), at = who.getEyePosition().add(v.scale(0.4)).add(0, -0.2, 0);
                    level.sendParticles(ModParticles.BREATH.get(), at.x, at.y, at.z, 0, v.x, v.y + 0.1, v.z, 0.05);
                }
            }
            case LIVING_IRON -> {
                if (since(who) == BRACE) {
                    weigh(who);
                    sound(who, ModSounds.CAST_CHIP.get(), 1, 0.9f);
                }
                if (who.isInWater() && !who.getAbilities().flying) {
                    who.setDeltaMovement(who.getDeltaMovement().add(0, -0.035, 0));
                    who.hurtMarked = true;
                }
                if (since(who) < BRACE && who.tickCount % 10 == 0) for (Mob m : level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(0.9))) m.hurt(who.damageSources().source(net.minecraft.world.damagesource.DamageTypes.HOT_FLOOR, who), 3); // too hot to hold
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ the dog

    private static void hound(ServerLevel level, ServerPlayer who) {
        if (since(who) == BITES) bite(level, who);
        who.causeFoodExhaustion(0.0075f);
        if (who.getFoodData().getFoodLevel() <= 6 && who.tickCount % 80 == 0 && who.getHealth() > 2 && !who.isCreative()) { // then it takes what there is
            sound(who, ModSounds.DOG_BITE.get(), 0.7f, 1.2f);
            who.hurt(who.damageSources().starve(), 1);
        }
        if (who.tickCount % 90 != 0 || Infection.immune(who)) return;
        for (Mob m : level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(GROWLS), m -> m.isAlive() && m instanceof net.minecraft.world.entity.monster.Enemy)) if (m.distanceTo(who) < GROWLS) {
            sound(who, ModSounds.DOG_GROWL.get(), 0.9f, 1);
            Noise.emit(level, who.position(), 12, who);
            return;
        }
    }

    /** The nearest thing in front of them. It lives on what it gets. */
    private static void bite(ServerLevel level, ServerPlayer who) {
        Mob best = ahead(who);
        sound(who, ModSounds.DOG_BITE.get(), best == null ? 0.7f : 1.3f, best == null ? 1.3f : 1);
        if (best == null) return;
        best.hurt(who.damageSources().playerAttack(who), 9);
        best.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 24, 2, false, false), who);
        Blood.hit(best, best.getBoundingBox().getCenter(), who.getLookAngle().scale(-0.4), 9, Blood.Style.CUT);
        who.getFoodData().eat(2, 0.3f);
    }

    private static Vec3 chest(Player who) {
        return who.position().add(0, 1.05, 0);
    }

    @Nullable
    private static Mob ahead(ServerPlayer who) {
        Vec3 from = chest(who), look = who.getLookAngle();
        Mob best = null;
        double nearest = JAWS;
        for (Mob m : who.level().getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(JAWS), m -> m.isAlive() && !m.isInvulnerable() && who.hasLineOfSight(m))) {
            Vec3 to = m.getBoundingBox().getCenter().subtract(from);
            double d = Math.sqrt(m.getBoundingBox().distanceToSqr(from));
            if (d >= nearest || d > 0.8 && to.multiply(1, 0.5, 1).normalize().dot(look.multiply(1, 0.5, 1).normalize()) < 0.55) continue;
            nearest = d;
            best = m;
        }
        return best;
    }

    /** However quiet they are. Something that sleeps is only woken by it from close by. */
    private static void smell(ServerLevel level, ServerPlayer who) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(SMELT), m -> m.isAlive() && ours(m)))
            if (m.distanceTo(who) < SMELT) Noise.tell(m, who.position(), 0.5f, who);
    }

    private static boolean ours(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(Halcyon.MODID);
    }

    /** What it weighs on them. */
    private static void weigh(ServerPlayer who) {
        Graft kind = of(who);
        boolean iron = kind == Graft.LIVING_IRON, stands = braced(who);
        put(who, Attributes.MOVEMENT_SPEED, "graft_weight", stands ? -0.92 : iron ? -0.14 : 0, Operation.ADD_MULTIPLIED_TOTAL);
        put(who, Attributes.JUMP_STRENGTH, "graft_stands", stands ? -1 : 0, Operation.ADD_MULTIPLIED_TOTAL);
        put(who, Attributes.KNOCKBACK_RESISTANCE, "graft_weight", stands ? 1 : iron ? 0.5 : 0, Operation.ADD_VALUE);
        put(who, Attributes.MAX_HEALTH, "graft_feeds", kind == Graft.BROOD_POUCH ? -6 : 0, Operation.ADD_VALUE);
        if (who.getHealth() > who.getMaxHealth()) who.setHealth(who.getMaxHealth());
    }

    private static void put(Player who, net.minecraft.core.Holder<Attribute> what, String name, double much, Operation how) {
        AttributeInstance a = who.getAttribute(what);
        if (a == null) return;
        if (much == 0) a.removeModifier(Halcyon.id(name));
        else a.addOrUpdateTransientModifier(new AttributeModifier(Halcyon.id(name), much, how));
    }

    /** How far off somebody's step is heard, for whoever carries iron: it does not matter how they put their feet. */
    public static double step(Player who, double radius) {
        return of(who) == Graft.LIVING_IRON ? Math.max(9, radius * 1.6) : radius;
    }

    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player who) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Graft kind = of(who);
        if (kind == Graft.FROST_LUNGS && event.getSource().is(DamageTypeTags.IS_FIRE)) event.setAmount(event.getAmount() * 2);
        else if (kind == Graft.SHED_SKIN) event.setAmount(event.getAmount() * (since(who) < RAW ? 1.6f : 1.2f));
        else if (kind == Graft.LIVING_IRON && event.getAmount() < 1000 && !event.getSource().is(DamageTypeTags.IS_DROWNING) && !event.getSource().is(DamageTypeTags.IS_FALL)) {
            event.setAmount(event.getAmount() * (braced(who) ? 0.12f : 0.70f));
            if (braced(who) && event.getAmount() > 0.2f) sound(who, ModSounds.CAST_CHIP.get(), 1, 1.2f);
        }
    }

    /** It is not after them any more, for as long as something else cries. Whoever has somebody in its hands does not let go for that, and a boss does not care. */
    public static void lure(Mob mob, Vec3 at) {
        if (mob.getMaxHealth() >= 500) return;
        if (mob instanceof Butcher b) b.lure(at);
        else if (mob instanceof Swallower s) s.lure(at);
    }
}
