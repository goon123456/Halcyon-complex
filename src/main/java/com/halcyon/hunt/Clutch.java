package com.halcyon.hunt;

import com.halcyon.blood.Blood;
import com.halcyon.entity.Surgery;
import com.halcyon.entity.Weaverling;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Eggs in somebody. In five minutes they hatch, and until then they can only be cut out, on a table with a surgeon's tray beside it. See entity/Surgery.java. */
public final class Clutch {
    /** How long they take. */
    public static final int LENGTH = 20 * 60 * 5;
    /** How much sooner they hatch if their mother finds whoever has them a second time. */
    private static final int SOONER = 20 * 90;
    private static final String LEFT = "HalcyonEggsLeft";

    private Clutch() {}

    public static boolean has(Player player) {
        return player.getData(ModAttachments.EGGS) != 0;
    }

    /** Ticks until they hatch. */
    public static long left(Player player) {
        return player.getData(ModAttachments.EGGS) - player.level().getGameTime();
    }

    /** 0 to 1: how big they have got. */
    public static float grown(Player player, float partial) {
        return has(player) ? Math.clamp(1 - (left(player) - partial) / LENGTH, 0, 1) : 0;
    }

    public static void begin(ServerPlayer player) {
        long left = has(player) ? Math.max(200, left(player) - SOONER) : LENGTH;
        set(player, left);
    }

    public static void set(ServerPlayer player, long left) {
        player.setData(ModAttachments.EGGS, player.level().getGameTime() + left);
    }

    public static void end(Player player) {
        player.setData(ModAttachments.EGGS, 0L);
    }

    private static void sound(Player player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY() + player.getBbHeight() * 0.6, player.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        if (player.tickCount % 10 == 0) sacs(player);
        if (!has(player)) return;
        if (Infection.immune(player) || player.level().getDifficulty() == Difficulty.PEACEFUL) {
            end(player);
            return;
        }
        long left = left(player);
        if (left > LENGTH) set(player, left = LENGTH); // the clock was set back
        if (player.getVehicle() instanceof Surgery s && s.cutOpen()) { // now it is only a matter of blood
            if (left % 20 == 0) set(player, left + 20);
            if (left < 40) set(player, 60);
            return;
        }
        if (left <= 0) {
            end(player);
            Weaverling.hatch(player);
            return;
        }
        int beat = left > 20 * 120 ? 180 : left > 20 * 45 ? 100 : left > 20 * 15 ? 50 : 24;
        if (left % beat != 0) return;
        float near = 1 - left / (float) LENGTH;
        sound(player, ModSounds.EGGS_SQUIRM.get(), 0.6f + 0.7f * near, 0.9f + 0.25f * near);
        PacketDistributor.sendToPlayer(player, new GorePayload(0.10f + 0.22f * near));
        if (left < 20 * 45) Blood.hit(player, player.position().add(0, player.getBbHeight() * 0.58, 0), player.getLookAngle().scale(-1), 3, Blood.Style.CUT);
    }

    public static String clock(long ticks) {
        long s = Math.max(0, (ticks + 19) / 20);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    /** What is in the sacs on the floor hears footsteps. */
    private static void sacs(ServerPlayer player) {
        if (Infection.immune(player) || player.isSpectator() || player.level().getDifficulty() == Difficulty.PEACEFUL) return;
        BlockPos at = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 1, 2)))
            if (player.level().getBlockState(pos).is(ModBlocks.EGG_SAC.get()) && player.getRandom().nextFloat() < (player.isShiftKeyDown() ? 0.04f : 0.3f)) {
                Weaverling.sac((ServerLevel) player.level(), pos.immutable());
                return;
            }
    }

    // ---- the time that goes by while they are not in the game does not count

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (has(event.getEntity())) event.getEntity().getPersistentData().putLong(LEFT, Math.max(100, left(event.getEntity())));
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long left = player.getPersistentData().getLong(LEFT);
        player.getPersistentData().remove(LEFT);
        if (has(player)) set(player, left > 0 ? left : Math.min(LENGTH, Math.max(100, left(player))));
    }

}
