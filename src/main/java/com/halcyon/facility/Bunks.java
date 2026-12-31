package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Meltdown;
import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The bunks of the safe rooms. Whoever uses one wakes beside it the next time they die, and no longer at their bed above. That holds
 * for as long as the underground it is in does: once that is gone or has been laid out anew, they wake where they did before.
 * Nothing is said about it on the screen; the bunk makes a sound.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Bunks {
    private static final String KEY = "HalcyonBunk";

    private Bunks() {}

    /** Whether a room is one where people are left alone, and can settle. */
    static boolean safe(String room) {
        return room != null && (room.equals("safe_room") || room.equals("shelter"));
    }

    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (!level.getBlockState(event.getPos()).is(ModBlocks.PRISON_BUNK.get())) return;
        Annex.Place place = Annex.place(level, event.getPos());
        if (place == null || !safe(place.plan().room(place.plan(event.getPos())))) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag t = kept.getCompound(KEY);
        if (!kept.contains(KEY)) { // where they woke until now
            BlockPos was = player.getRespawnPosition();
            t.putBoolean("Had", was != null);
            if (was != null) {
                t.putLong("Was", was.asLong());
                t.putString("WasIn", player.getRespawnDimension().location().toString());
                t.putFloat("WasAngle", player.getRespawnAngle());
                t.putBoolean("WasForced", player.isRespawnForced());
            }
        }
        t.putInt("Id", place.id());
        t.putInt("Epoch", place.epoch());
        kept.put(KEY, t);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        BlockPos beside = player.blockPosition().closerThan(event.getPos(), 4) ? player.blockPosition() : event.getPos().above();
        player.setRespawnPosition(level.dimension(), beside, player.getYRot(), true, false);
        level.playSound(null, event.getPos(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.BLOCKS, .7f, .8f);
        Halcyon.LOGGER.info("CHECK bunk used on floor {} of {}/{}", place.floor(), place.id(), place.epoch());
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!kept.contains(KEY)) return;
        CompoundTag t = kept.getCompound(KEY);
        Meltdown melt = Lifts.get(player.server).melt(t.getInt("Id"));
        boolean stands = melt != null && melt.epoch() == t.getInt("Epoch") && !melt.running() && Lift.below(player.server.getLevel(player.getRespawnDimension()));
        if (stands) return;
        if (Lift.below(player.server.getLevel(player.getRespawnDimension()))) { // it is theirs no longer
            if (t.getBoolean("Had")) player.setRespawnPosition(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("WasIn"))), BlockPos.of(t.getLong("Was")), t.getFloat("WasAngle"), t.getBoolean("WasForced"), false);
            else player.setRespawnPosition(Level.OVERWORLD, null, 0, false, false);
        }
        kept.remove(KEY);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }
}
