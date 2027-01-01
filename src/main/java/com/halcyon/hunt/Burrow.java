package com.halcyon.hunt;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.entity.VentRat;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A rat under somebody's skin. It gnaws about in there for a while, and then it wants out. Just before that it can be
 * dug out by hand. Solvent and the Cure kill it where it is. client/Lump.java draws where it has got to.
 */
public final class Burrow {
    /** How long it stays in. */
    public static final int LENGTH = 440;
    private static final int DIG = 26;
    public static final ResourceKey<DamageType> BURROWED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("burrowed"));
    /** Whose digging has been asked for, and for which rat. */
    private static final Map<Player, Long> ASKED = new WeakHashMap<>();

    private Burrow() {}

    public static boolean has(Player player) {
        return player.getData(ModAttachments.RAT_OUT) != 0;
    }

    /** Ticks until it comes out. */
    public static long left(Player player) {
        return player.getData(ModAttachments.RAT_OUT) - player.level().getGameTime();
    }

    public static void begin(ServerPlayer player) {
        player.setData(ModAttachments.RAT_OUT, player.level().getGameTime() + LENGTH);
    }

    private static void end(Player player) {
        player.setData(ModAttachments.RAT_OUT, 0L);
    }

    /** What is meant for the lacquer does for the rat too. */
    public static void poison(ServerPlayer player) {
        if (!has(player)) return;
        end(player);
        sound(player, ModSounds.RAT_DEATH.get(), 0.6f, 0.6f); // from inside
    }

    private static void sound(Player player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY() + player.getBbHeight() * 0.6, player.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static void harm(ServerPlayer player, float amount, boolean kills) {
        if (!kills) amount = Math.min(amount, player.getHealth() + player.getAbsorptionAmount() - 1);
        if (amount > 0) player.hurt(new DamageSource(player.level().registryAccess().holderOrThrow(BURROWED)), amount);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !has(player)) return;
        if (!player.isAlive()) return;
        if (Infection.immune(player) || player.level().getDifficulty() == Difficulty.PEACEFUL) {
            end(player);
            return;
        }
        long left = left(player);
        if (left > LENGTH) begin(player); // the clock was set back, or it is another world's
        RandomSource random = player.getRandom();
        if (left % 66 == 0) sound(player, ModSounds.RAT_GNAW.get(), 0.35f, 0.85f + random.nextFloat() * 0.3f);
        if (left % 55 == 0 && left > 0) {
            harm(player, 1, false);
            Infection.add(player, 0.004f);
            PacketDistributor.sendToPlayer(player, new GorePayload(0.14f));
        }
        if (left == DIG + 6 && Prompts.free(player)) {
            long which = player.getData(ModAttachments.RAT_OUT);
            ASKED.put(player, which);
            sound(player, ModSounds.RAT_SQUEAK.get(), 0.6f, 0.6f);
            Prompts.timing(player, player, Prompts.Action.ATTACK, DIG, 0.52f, 0.84f, "dig", ok -> {
                if (ok && player.isAlive() && player.getData(ModAttachments.RAT_OUT) == which) out(player, true);
            });
        }
        if (left <= 0) out(player, false);
    }

    /** Pulled out through a hole made with the fingers, or through one that it has made itself. */
    private static void out(ServerPlayer player, boolean dug) {
        end(player);
        ServerLevel level = player.serverLevel();
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()), at = player.position().add(0, player.getBbHeight() * 0.62, 0);
        sound(player, dug ? ModSounds.ENDING_SQUELCH.get() : ModSounds.RAT_BURST.get(), dug ? 0.9f : 1.1f, 1f);
        Blood.hit(player, at.add(ahead.scale(0.2)), ahead.scale(-1), dug ? 8 : 20, dug ? Blood.Style.CUT : Blood.Style.BURST);
        if (!dug) Blood.burst(level, at.add(ahead.scale(0.25)), ahead.add(0, 0.35, 0), 18, Blood.Kind.MIXED);
        PacketDistributor.sendToPlayer(player, new GorePayload(dug ? 0.25f : 0.6f));
        VentRat rat = ModEntities.VENT_RAT.get().create(level);
        if (rat != null) {
            Vec3 to = at.add(ahead.scale(0.3));
            rat.moveTo(level.noCollision(rat, rat.getDimensions(rat.getPose()).makeBoundingBox(to)) ? to.x : player.getX(), player.getY() + (player.getBbHeight() > 1 ? 0.9 : 0.1), level.noCollision(rat, rat.getDimensions(rat.getPose()).makeBoundingBox(to)) ? to.z : player.getZ(), player.getYRot(), 0);
            level.addFreshEntity(rat);
            rat.thrown(ahead);
            rat.leash.born(30);
            if (dug) rat.hurt(level.damageSources().playerAttack(player), 3);
        }
        if (!dug) Infection.add(player, 0.08f); // not enough to take hold by itself, but together with something else it is
        harm(player, dug ? 2 : 7, !dug);
    }
}
