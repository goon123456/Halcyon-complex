package com.halcyon.infection;

import com.halcyon.Halcyon;
import com.halcyon.entity.Inkhound;
import com.halcyon.network.InfectionPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The slow way to lose: lacquer in the blood, growing until there is no room left for you. */
public final class Infection {
    /** Minutes from a first drop to the end, with no more bites. */
    private static final float MINUTES = 12f;
    /** From here on the hounds stop hunting you. They are waiting. */
    public static final float KIN = 0.85f;
    public static final ResourceKey<DamageType> TURNED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("turned"));
    public static final ResourceKey<DamageType> MAULED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("mauled"));

    private Infection() {}

    public static float get(Player player) {
        return player.getData(ModAttachments.INFECTION);
    }

    public static void set(ServerPlayer player, float level) {
        player.setData(ModAttachments.INFECTION, Mth.clamp(level, 0f, 1f));
        sync(player);
    }

    public static void add(ServerPlayer player, float amount) {
        if (immune(player)) return;
        set(player, get(player) + amount);
    }

    public static boolean immune(Player player) {
        return player.isCreative() || player.isSpectator();
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new InfectionPayload(get(player)));
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        float level = get(player);
        if (level <= 0f || player.tickCount % 20 != 0) return;
        if (!immune(player)) {
            level = Math.min(1f, level + 1f / (MINUTES * 60f));
            set(player, level);
            if (level >= 1f) {
                turn(player);
                return;
            }
        }
        if (level > 0.5f && player.tickCount % 400 == 0) player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 120, 0, false, false));
        if (level > 0.75f && player.getRandom().nextInt(25) == 0)
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, false));
    }

    /** The player is gone. Something that remembers them stands up in the same place. */
    public static void turn(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Inkhound hound = ModEntities.INKHOUND.get().create(level);
        if (hound != null) {
            hound.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0f);
            hound.wasPlayer(player.getGameProfile().getName());
            level.addFreshEntity(hound);
            hound.rise();
        }
        level.playSound(null, player.blockPosition(), ModSounds.TURN.get(), SoundSource.PLAYERS, 1.4f, 1f);
        player.hurt(new DamageSource(level.registryAccess().holderOrThrow(TURNED)), Float.MAX_VALUE);
        if (player.isAlive()) set(player, 0.9f); // a totem buys a little time
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
}
