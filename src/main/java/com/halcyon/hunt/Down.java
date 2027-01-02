package com.halcyon.hunt;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.entity.Fallen;
import com.halcyon.entity.Surgery;
import com.halcyon.infection.Fits;
import com.halcyon.infection.Infection;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Being down and not dead yet. While somebody is still on their feet nearby, what would have killed a person leaves them on their back
 * instead, bleeding, until a friend has dragged or carried them to a table and closed them up, or until there is no blood left. What
 * takes somebody apart is not held up by this: nobody gets up again from one of the deaths that can be watched.
 * How they lie and are moved is in entity/Fallen.java, and how they are patched up in entity/Surgery.java.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Down {
    public static final ResourceKey<DamageType> BLED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("bled_dry"));
    private static final ResourceLocation SLOWED = Halcyon.id("holding_somebody");
    /** How far away the one who is still up can be. */
    private static final double NEAR = 160;
    /** Of our own ways to be hurt, the ones that leave somebody in one piece. After all the others there is nothing to patch up. */
    private static final Set<String> SMALL = Set.of("burrowed", "stomach_acid", "venom", "mauled");
    /** Each time after the first leaves less blood, until they have been well for this many ticks. */
    private static final int LESS = 20 * 45, LEAST = 20 * 45, FORGOTTEN = 20 * 60 * 10;
    private static final String FALLS = "HalcyonFalls", FELL = "HalcyonFell";
    /** Who has been left with next to nothing by a creature, and goes down unless it has them in its grip. */
    private static final Map<ServerPlayer, Integer> SPENT = new WeakHashMap<>();

    private Down() {}

    /** Ticks from full to empty, lying still. */
    public static int full() {
        return Config.BLEED_SECONDS.get() * 20;
    }

    public static boolean is(@Nullable Entity who) {
        return who instanceof Player p && p.getData(ModAttachments.BLEEDING) > 0;
    }

    /** Down, or asleep: nothing that their hands do counts. */
    public static boolean out(@Nullable Entity who) {
        return is(who) || Fallen.asleep(who);
    }

    /** Whom they have hold of, or null. */
    @Nullable
    public static Fallen held(@Nullable Entity by) {
        return by instanceof Player p && p.getData(ModAttachments.HOLDING) != 0 && p.level().getEntity(p.getData(ModAttachments.HOLDING)) instanceof Fallen f && f.holder() == p ? f : null;
    }

    /** Both of their hands are under somebody's arms. Over a shoulder there is one left. */
    public static boolean drags(@Nullable Entity who) {
        Fallen f = held(who);
        return f != null && !f.lifted();
    }

    /** Somebody who is on their feet and could come. */
    public static boolean up(Player p) {
        return p.isAlive() && !p.isSpectator() && !is(p);
    }

    public static boolean hope(ServerPlayer who, double range) {
        for (ServerPlayer p : who.serverLevel().players()) if (p != who && up(p) && p.distanceToSqr(who) < range * range) return true;
        return false;
    }

    /** Whether this is the end, whoever is there. */
    public static boolean certain(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        return source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals(Halcyon.MODID) && !SMALL.contains(k.location().getPath())).orElse(false);
    }

    private static boolean can(ServerPlayer who) {
        return Config.REVIVING.get() && !com.halcyon.lift.Practice.mob(who) && !is(who) && !Infection.immune(who) && !com.halcyon.lift.Escape.watching(who) && !(who.getVehicle() instanceof LivingEntity) && hope(who, NEAR);
    }

    public static void go(ServerPlayer who) {
        go(who, null);
    }

    /** Down they go. by: whatever did it, which has to let go of them itself. */
    private static void go(ServerPlayer who, @Nullable Entity by) {
        if (is(who)) return;
        com.halcyon.entity.Hideout.leave(who);
        CompoundTag kept = who.getPersistentData();
        long now = who.level().getGameTime(), since = now - kept.getLong(FELL);
        int falls = kept.contains(FELL) && since >= 0 && since < FORGOTTEN ? kept.getInt(FALLS) + 1 : 0;
        kept.putInt(FALLS, falls);
        kept.putLong(FELL, now);
        Fallen held = held(who);
        if (held != null) held.release();
        Surgery.again(who);
        Fits.stop(who);
        who.stopUsingItem();
        who.clearFire();
        who.setHealth(1);
        who.setData(ModAttachments.BLEEDING, Math.max(Math.min(LEAST, full()), full() - falls * LESS));
        for (Mob m : who.level().getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(48), m -> m != by && m.getTarget() == who)) m.setTarget(null); // they look for somebody who still moves
        Fallen.lay(who, null);
        Fallen.voice(who, ModSounds.ENDING_SCREAM.get(), 2.6f, 0.95f);
        who.level().playSound(null, who.getX(), who.getY(), who.getZ(), ModSounds.GORE_DROP.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1.1f, 1.05f);
        Blood.burst(who.serverLevel(), who.position().add(0, 0.5, 0), new Vec3(0, 0.3, 0), 14, Blood.Kind.RED);
        Noise.emit(who.serverLevel(), who.position(), 26, null);
    }

    /** On their feet again, with this much of them left. */
    public static void end(ServerPlayer who, float health) {
        who.setData(ModAttachments.BLEEDING, 0);
        who.getPersistentData().putLong(FELL, who.level().getGameTime());
        who.setHealth(Math.min(who.getMaxHealth(), health));
        who.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 15, 0, false, false));
    }

    /** Nobody came. */
    public static void die(ServerPlayer who) {
        who.setData(ModAttachments.BLEEDING, 0);
        Fallen.voice(who, ModSounds.ENDING_BREATH.get(), 1.6f, 0.8f);
        who.invulnerableTime = 0;
        who.hurt(new DamageSource(who.level().registryAccess().holderOrThrow(BLED)), Float.MAX_VALUE);
        if (who.isAlive()) end(who, 1); // a totem, or whatever else would not have it
    }

    /** What somebody they hold does to how fast they walk. 0 for nobody. */
    public static void burden(Player who, double slower) {
        AttributeInstance speed = who.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(SLOWED);
        if (slower > 0) speed.addTransientModifier(new AttributeModifier(SLOWED, -slower, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // ------------------------------------------------------------------ what puts them there

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onDeath(LivingDeathEvent event) {
        if (com.halcyon.lift.Keeper.dies(event)) return;
        if (!(event.getEntity() instanceof ServerPlayer who) || certain(event.getSource()) || !can(who)) return;
        event.setCanceled(true);
        go(who, event.getSource().getEntity());
    }

    /** Creatures leave people half a heart, to finish them by hand. With a friend about, that is where they go down. */
    @SubscribeEvent
    static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer who)) return;
        Fallen held = held(who);
        if (held != null && event.getNewDamage() >= 1 && event.getSource().getEntity() != null) held.release();
        if (!event.getSource().is(DamageTypes.MOB_ATTACK) || !(event.getSource().getEntity() instanceof Mob by) || !ours(by)) return;
        if (who.isAlive() && who.getHealth() + who.getAbsorptionAmount() <= 1.01f && can(who)) SPENT.put(who, 2);
    }

    private static boolean ours(Mob by) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(by.getType()).getNamespace().equals(Halcyon.MODID);
    }

    /** Whether something has them, or is about to. Then it is between the two of them. */
    private static boolean gripped(ServerPlayer who) {
        return who.isPassenger() || who.getForcedPose() != null || !Prompts.calm(who);
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        for (ServerPlayer p : java.util.List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            Integer wait = SPENT.remove(p);
            if (wait != null && p.isAlive()) {
                if (wait > 0) SPENT.put(p, wait - 1);
                else if (!gripped(p) && p.getHealth() + p.getAbsorptionAmount() <= 2 && can(p)) go(p);
            }
            if (p.getData(ModAttachments.HOLDING) != 0 && held(p) == null) {
                p.setData(ModAttachments.HOLDING, 0);
                burden(p, 0);
            }
            if (!is(p)) continue;
            if (!p.isAlive() || p.isSpectator() || p.isCreative()) {
                p.setData(ModAttachments.BLEEDING, 0);
            } else if (!p.isPassenger()) Fallen.lay(p, null); // back in the game, or from another world
            else if (!(p.getVehicle() instanceof Fallen) && !(p.getVehicle() instanceof Surgery) && !(p.getVehicle() instanceof LivingEntity)) p.stopRiding();
        }
    }

    // ------------------------------------------------------------------ while they are there

    /** Whatever still hits them takes blood. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onHit(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer who) || !is(who) || certain(event.getSource())) return;
        event.setCanceled(true);
        if (who.getVehicle() instanceof Fallen f && !event.getSource().is(DamageTypes.IN_WALL)) f.hit(who, event.getAmount());
    }

    /** They have stopped moving, and there are others who have not. */
    @SubscribeEvent
    static void onTarget(LivingChangeTargetEvent event) {
        if (is(event.getNewAboutToBeSetTarget())) event.setCanceled(true);
    }

    /** Hands that cannot be lifted. */
    @SubscribeEvent
    static void onItem(PlayerInteractEvent.RightClickItem event) {
        if (!out(event.getEntity()) && !drags(event.getEntity())) return;
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onBlock(PlayerInteractEvent.RightClickBlock event) {
        if (out(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onDig(PlayerInteractEvent.LeftClickBlock event) {
        if (out(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onAttack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if (out(event.getEntity()) || drags(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onShoot(com.tacz.guns.api.event.common.GunShootEvent event) {
        if (out(event.getShooter()) || drags(event.getShooter())) event.setCanceled(true);
    }

    /** Whoever reaches for them may get the person and not what they lie in. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onReach(PlayerInteractEvent.EntityInteract event) {
        if (out(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        if (drags(event.getEntity()) && com.halcyon.entity.Surgery.past(event)) return; // whoever is dragged is always in between
        if (!(event.getTarget() instanceof Player p) || !out(p) || com.halcyon.surgeon.Tools.held(event.getEntity()) || !(p.getVehicle() instanceof com.halcyon.entity.Bound b)) return;
        event.setCanceled(true);
        event.setCancellationResult(b.interact(event.getEntity(), event.getHand()));
    }
}
