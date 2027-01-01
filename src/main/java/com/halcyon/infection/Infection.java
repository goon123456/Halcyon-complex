package com.halcyon.infection;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.entity.Outgrowth;
import com.halcyon.network.InfectionPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    /** What is left of every dose that a creature gives: as written there they made people ill too fast. */
    private static final float DOSE = 0.5f;
    /** From here on it has taken hold and grows by itself. Less than this the body gets rid of. The first cough comes at the same point, so nobody has it for long without knowing. */
    public static final float HOLD = 0.12f;
    /** Minutes for the body to get rid of just under that much. */
    private static final float CLEARS = 3f;
    /** From here on the hounds stop hunting you. They are waiting. */
    public static final float KIN = 0.85f;
    public static final ResourceKey<DamageType> TURNED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("turned"));
    public static final ResourceKey<DamageType> MAULED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("mauled"));

    private static final float STOPPED = 0.25f;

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
        float before = get(player);
        set(player, before + amount * DOSE * Config.INFECTION_DOSE.get().floatValue());
        if (before < HOLD && taken(player)) Halcyon.LOGGER.info("INFECTED {} by {}", player.getScoreboardName(), StackWalker.getInstance().walk(all -> all.map(StackWalker.StackFrame::getClassName)
                .filter(name -> !name.equals(Infection.class.getName())).findFirst().map(name -> name.substring(name.lastIndexOf('.') + 1)).orElse("?")));
    }

    /** Whether it has taken hold, and will not go away by itself. */
    public static boolean taken(Player player) {
        return get(player) >= HOLD;
    }

    /** How much is left in them to lose, taken before a bite for {@link #bite}. */
    public static float vigour(Player player) {
        return player.getHealth() + player.getAbsorptionAmount();
    }

    /** From teeth or claws. If armour stopped all of it, only a little gets in. */
    public static void bite(ServerPlayer player, float amount, float vigourBefore) {
        add(player, vigour(player) < vigourBefore ? amount : amount * STOPPED);
    }

    public static boolean immune(Player player) {
        return player.isCreative() || player.isSpectator();
    }

    /** Whom nothing hunts: those, whoever is down already, whoever is behind the door of a locker, and whoever is out of the building above ground. */
    public static boolean spared(Player player) {
        return immune(player) || com.halcyon.facility.Indoors.out(player) || com.halcyon.hunt.Down.is(player) || com.halcyon.entity.Hideout.hides(player) || com.halcyon.entity.Showing.has(player);
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new InfectionPayload(get(player)));
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        float level = get(player);
        if (level <= 0f || player.tickCount % 20 != 0) return;
        if (!immune(player) && !com.halcyon.lift.Escape.watching(player)) {
            level = level < HOLD ? Math.max(0f, level - HOLD / (CLEARS * 60f)) : Math.min(1f, level + 1f / (Config.INFECTION_MINUTES.get().floatValue() * 60f));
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
    @javax.annotation.Nullable
    public static Outgrowth turn(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Fits.stop(player);
        com.halcyon.entity.Hideout.leave(player);
        Outgrowth out = ModEntities.OUTGROWTH.get().create(level);
        if (out != null) { // it is there first, so that their game knows what to wait for
            out.inside(player);
            level.addFreshEntity(out);
        }
        player.hurt(new DamageSource(level.registryAccess().holderOrThrow(TURNED)), Float.MAX_VALUE);
        if (player.isAlive()) { // a totem buys a little time
            set(player, 0.9f);
            if (out != null) out.discard();
            return null;
        }
        if (out != null) out.comeOut(player);
        return out;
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
