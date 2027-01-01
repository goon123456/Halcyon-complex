package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.resource.pojo.data.gun.Bolt;
import com.tacz.guns.resource.pojo.data.gun.BulletData;
import com.tacz.guns.resource.pojo.data.gun.FeedType;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * How strong a gun is, worked out from what its pack says about it, and how much of that our creatures feel. Everything here was made for
 * the guns TaCZ comes with, and those do what they always did. The guns of other packs range from toys to things that would end a boss in a
 * second: a strong one stays stronger than anything TaCZ has, but only so far, and a very weak one gets some help.
 * This is the only place for such a rule. Nothing but our own creatures is touched by it.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Firepower {
    private Firepower() {}

    /** What a gun does in ten seconds, reloading included. TaCZ's own go from about 100 to about 1000, and from here on it counts for less and less. */
    public static final float MOST = 1000;
    private static final float LEAST = 160;
    /** What one shot does. TaCZ's best rifle does 75 and its rocket 140. */
    private static final float SHOT = 150;
    /** How far over those a gun can get, however strong it is, and how much a weak one can be helped. */
    private static final float OVER = 0.4f, HELP = 3;
    /** The most a hit in the head can count for. */
    public static final float HEAD = 2.5f;

    /** Whatever else a pack does to its bullets, attachments and scripts included: what one player can take off something this large at once, and then for every second. */
    private static final float LARGE = 500, AT_ONCE = 1200, A_SECOND = 150, REST = 0.02f, ONE_HIT = 0.4f;

    private static float shot(GunData gun) {
        BulletData bullet = gun.getBulletData();
        if (bullet == null) return 0;
        var blast = bullet.getExplosionData();
        return Math.max(0, bullet.getDamageAmount()) + (blast != null && blast.isExplode() ? Math.max(0, blast.getDamage()) : 0);
    }

    /** What it does in ten seconds, if every bullet hits. */
    public static float strength(GunData gun) {
        float gap = 60f / Math.max(1, gun.getRoundsPerMinute()) + (gun.getBolt() == Bolt.MANUAL_ACTION ? Math.max(0, gun.getBoltActionTime()) : 0), reload = 0;
        var how = gun.getReloadData();
        boolean endless = gun.getAmmoAmount() <= 0 || how != null && (how.isInfinite() || how.getType() == FeedType.INVENTORY);
        if (!endless) {
            if (how != null && how.getCooldown() != null) reload = how.getCooldown().getEmptyTime();
            if (how != null && how.getFeed() != null) reload = Math.max(reload, how.getFeed().getEmptyTime());
            if (reload < 1) reload = 2.5f; // left to a script
        }
        int magazine = endless ? Integer.MAX_VALUE : gun.getAmmoAmount();
        double shots = 0, left = 10;
        while (left > 0) {
            double now = Math.min(magazine, Math.ceil(left / gap));
            shots += now;
            left -= now * gap + Math.max(0.1, reload);
        }
        return (float) (shot(gun) * shots);
    }

    /** Rises ever more slowly past a limit, and never by more than OVER. */
    private static float bend(float is, float limit) {
        return is <= limit ? is : limit * (1 + OVER * (1 - limit / is));
    }

    /** How much of its damage counts. */
    public static float share(ResourceLocation id, GunData gun) {
        if (id.getNamespace().equals("tacz")) return 1;
        float all = strength(gun), one = shot(gun);
        if (!(all > 0)) return 1;
        float share = all > MOST ? bend(all, MOST) / all : all < LEAST ? Math.min(HELP, Mth.sqrt(LEAST / all)) : 1;
        return share * bend(one * share, SHOT) / (one * share);
    }

    private static final Map<GunData, Float> SHARES = new WeakHashMap<>();

    public static float share(ResourceLocation gun) {
        return gun == null ? 1 : TimelessAPI.getCommonGunIndex(gun).map(index -> SHARES.computeIfAbsent(index.getGunData(), data -> share(gun, data))).orElse(1f);
    }

    public static boolean ours(Entity hurt) {
        if (hurt instanceof net.neoforged.neoforge.entity.PartEntity<?> part) hurt = part.getParent();
        return BuiltInRegistries.ENTITY_TYPE.getKey(hurt.getType()).getNamespace().equals(Halcyon.MODID);
    }

    /** What each player still may take off each of the large ones. */
    private static final Map<LivingEntity, Map<UUID, Left>> LEFT = new WeakHashMap<>();

    private static final class Left {
        float amount = AT_ONCE;
        long since;
    }

    /** Superb Warfare's guns, rockets and vehicles are not TaCZ's, and its rockets do several times what TaCZ's does. */
    private static boolean warfare(net.minecraft.world.damagesource.DamageSource source) {
        return source.typeHolder().unwrapKey().filter(type -> type.location().getNamespace().equals("superbwarfare")).isPresent();
    }

    /** Bullets have had their share taken in GunHits, where it is still known what they hit. Here are the explosions of those that explode, and the limit for the large ones. */
    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        LivingEntity hurt = event.getEntity();
        EntityKineticBullet bullet = event.getSource().getDirectEntity() instanceof EntityKineticBullet b ? b : null;
        if (hurt.level().isClientSide || bullet == null && !warfare(event.getSource()) || !ours(hurt)) return;
        float amount = event.getAmount();
        if (bullet != null && event.getSource().is(DamageTypeTags.IS_EXPLOSION)) amount *= share(bullet.getGunId());
        if (hurt.getMaxHealth() >= LARGE && event.getSource().getEntity() instanceof Player by) {
            Left left = LEFT.computeIfAbsent(hurt, h -> new HashMap<>()).computeIfAbsent(by.getUUID(), u -> new Left());
            long now = hurt.level().getGameTime();
            left.amount = Math.min(AT_ONCE, left.amount + Math.max(0, now - left.since) * A_SECOND / 20);
            left.since = now;
            amount = Math.min(amount, hurt.getMaxHealth() * ONE_HIT);
            float counts = Math.min(amount, left.amount);
            left.amount -= counts;
            amount = counts + (amount - counts) * REST;
        }
        event.setAmount(amount);
    }

    /** For a check: that many hits of so much damage each, all within one tick, on the nearest large one of ours. */
    public static int burst(net.minecraft.server.level.ServerPlayer by, int hits, float damage) {
        var stack = by.getMainHandItem();
        var gun = com.tacz.guns.api.item.IGun.getIGunOrNull(stack);
        LivingEntity at = by.serverLevel().getNearestEntity(LivingEntity.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight().selector(e -> ours(e) && e.getMaxHealth() >= LARGE), by, by.getX(), by.getY(), by.getZ(), by.getBoundingBox().inflate(40));
        if (gun == null || at == null) return 0;
        GunData data = TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).orElseThrow().getGunData();
        var bullet = new EntityKineticBullet(by.level(), by, stack, data.getAmmoId(), gun.getGunId(stack), false, data, data.getBulletData());
        float before = at.getHealth();
        for (int i = 0; i < hits; i++) {
            at.invulnerableTime = 0;
            at.hurt(com.tacz.guns.init.ModDamageTypes.Sources.bullet(by.registryAccess(), bullet, by, false), damage);
        }
        Halcyon.LOGGER.info("BURST {} hits of {} took {} off {}, tick {}", hits, damage, before - at.getHealth(), at.getType().toShortString(), at.level().getGameTime());
        return 1;
    }
}
