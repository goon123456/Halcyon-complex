package com.halcyon.blood;

import com.halcyon.Halcyon;
import com.halcyon.entity.Seeper;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import javax.annotation.Nullable;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Who bleeds, how much, and which way. The server decides that; what it looks like is in client.blood. */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Blood {
    public enum Kind { RED, MIXED, LACQUER }
    /** SHOT goes in one side and out the other, CUT opens the near side, BURST goes everywhere. */
    public enum Style { SHOT, CUT, BURST }

    public static final TagKey<EntityType<?>> BLOODLESS = tag("bloodless"), BLACK = tag("bleeds_black"), MIXED = tag("bleeds_mixed");

    private Blood() {}

    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, Halcyon.id(name));
    }

    /** What this entity bleeds, or null for nothing. */
    @Nullable
    public static Kind of(Entity entity) {
        EntityType<?> type = entity.getType();
        if (!(entity instanceof LivingEntity) || type.is(BLOODLESS)) return null;
        return type.is(BLACK) ? Kind.LACQUER : type.is(MIXED) ? Kind.MIXED : Kind.RED;
    }

    /** Opens `entity` at a point. Amount is in health points; 6 is a solid hit, 20 is a lot. */
    public static void hit(Entity entity, Vec3 at, Vec3 dir, float amount, Style style) {
        Kind kind = of(entity);
        if (kind != null && amount > 0 && entity.level() instanceof ServerLevel)
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new BloodPayload(entity.getId(), at, dir, amount, kind, style));
    }

    /** Blood with no body behind it. */
    public static void burst(ServerLevel level, Vec3 at, Vec3 dir, float amount, Kind kind) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 64, new BloodPayload(-1, at, dir, amount, kind, Style.BURST));
    }

    private static int aimed = -1;
    private static Vec3 aimedAt = Vec3.ZERO;
    private static float aimedShare;

    /**
     * For creatures that work out themselves what a bullet hit, called from their shot(): the middle of that part,
     * and how freely it bleeds (0 for not at all). Holds for the bullet being dealt with now.
     */
    public static void aim(Entity entity, Vec3 part, Vec3 from, Vec3 dir, float share) {
        aimed = entity.getId();
        aimedAt = from.add(dir.scale(part.subtract(from).dot(dir) - 0.15)); // where the bullet passes it, on the near side
        aimedShare = share;
    }

    // ------------------------------------------------------------------ what makes things bleed

    @SubscribeEvent
    static void onGunHit(EntityHurtByGunEvent.Post event) {
        if (event.getLogicalSide() == LogicalSide.SERVER) shot(event.getHurtEntity(), event.getBullet(), event.getAttacker(), event.getAmount(), event.isHeadShot());
    }

    @SubscribeEvent
    static void onGunKill(EntityKillByGunEvent event) {
        if (event.getLogicalSide() == LogicalSide.SERVER) shot(event.getKilledEntity(), event.getBullet(), event.getAttacker(), event.getBaseDamage(), event.isHeadShot());
    }

    private static void shot(@Nullable Entity hurt, @Nullable Entity bullet, @Nullable Entity attacker, float damage, boolean head) {
        if (hurt instanceof PartEntity<?> part) hurt = part.getParent();
        if (hurt == null || bullet == null) return;
        Vec3 dir = bullet.getDeltaMovement();
        if (dir.lengthSqr() < 1e-6) dir = attacker != null ? attacker.getViewVector(1f) : new Vec3(0, 0, 1);
        dir = dir.normalize();
        Vec3 near = bullet.position().add(dir.scale(hurt.position().subtract(bullet.position()).dot(dir)));
        Vec3 at = hurt.getBoundingBox().inflate(0.35).clip(near.subtract(dir.scale(4)), near.add(dir.scale(4))).orElse(hurt.getBoundingBox().getCenter());
        float share = 1;
        if (aimed == hurt.getId()) {
            at = aimedAt;
            share = aimedShare;
        }
        aimed = -1;
        hit(hurt, at, dir, damage * share * (head ? 1.6f : 1f), Style.SHOT);
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity hurt = event.getEntity();
        DamageSource source = event.getSource();
        float damage = event.getNewDamage();
        if (damage < 0.5f || !(hurt.level() instanceof ServerLevel)) return;
        if (source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("tacz")).orElse(false)) return; // handled above, with the bullet's path
        if (hurt instanceof Seeper || source.is(Seeper.DISSOLVED)) return; // gel does not bleed, and what it dissolves stays in it
        if (source.is(DamageTypeTags.IS_FALL)) {
            if (damage > 3) hit(hurt, hurt.position().add(0, 0.15, 0), new Vec3(0, 0.2, 0), damage * 0.6f, Style.BURST);
        } else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            Vec3 from = source.getSourcePosition(), mid = hurt.getBoundingBox().getCenter();
            hit(hurt, mid, from == null ? new Vec3(0, 1, 0) : mid.subtract(from).normalize(), damage * 1.3f, Style.BURST);
        } else if (source.getDirectEntity() != null && source.getDirectEntity() != hurt && !source.is(DamageTypeTags.IS_FIRE)) {
            Entity by = source.getDirectEntity();
            Vec3 from = by instanceof LivingEntity l ? l.getEyePosition() : by.position().subtract(by.getDeltaMovement());
            Vec3 to = by instanceof LivingEntity ? hurt.position().add(0, hurt.getBbHeight() * (0.55 + hurt.getRandom().nextFloat() * 0.3), 0) : by.position();
            Vec3 dir = to.subtract(from).normalize();
            Vec3 at = hurt.getBoundingBox().clip(from.subtract(dir.scale(0.5)), to.add(dir)).orElse(to);
            hit(hurt, at, dir, damage, by instanceof LivingEntity ? Style.CUT : Style.SHOT);
        }
    }

    // ------------------------------------------------------------------ setup

    @EventBusSubscriber(modid = Halcyon.MODID)
    static final class Setup {
        @SubscribeEvent
        static void onPayloads(RegisterPayloadHandlersEvent event) {
            event.registrar("blood1").playToClient(BloodPayload.TYPE, BloodPayload.CODEC,
                    (p, c) -> c.enqueueWork(() -> com.halcyon.client.blood.BloodSim.open(p)));
        }
    }

    /** /halcyon blood AMOUNT: as if whatever you are looking at had been shot from where you stand. */
    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("halcyon").requires(s -> s.hasPermission(2))
                .then(Commands.literal("blood").then(Commands.argument("amount", FloatArgumentType.floatArg(0.5f, 60)).executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    float amount = FloatArgumentType.getFloat(c, "amount");
                    Vec3 eye = player.getEyePosition(), dir = player.getViewVector(1f), end = eye.add(dir.scale(24));
                    var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(player.level(), player, eye, end,
                            player.getBoundingBox().expandTowards(dir.scale(24)).inflate(1), e -> e instanceof LivingEntity, 0.1f);
                    if (hit != null) hit(hit.getEntity(), hit.getEntity().getBoundingBox().inflate(0.1).clip(eye, end).orElse(hit.getLocation()), dir, amount, Style.SHOT);
                    else PacketDistributor.sendToPlayersNear(player.serverLevel(), null, eye.x, eye.y, eye.z, 64,
                            new BloodPayload(-1, eye.add(dir.scale(1.5)), dir, amount, Kind.RED, Style.SHOT));
                    return 1;
                }))));
    }
}
