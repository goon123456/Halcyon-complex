package com.halcyon.alive;

import com.halcyon.Config;
import com.halcyon.blood.Blood;
import com.halcyon.blood.BloodPayload;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lift;
import com.halcyon.network.FleshPayload;
import com.halcyon.network.WoundPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import com.tacz.guns.api.event.server.AmmoHitBlockEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** What the building feels. Shot or struck where it is alive, it bleeds, and everything in earshot hears it. */
public final class Living {
    /** The blocks of flesh that people have, where the building itself is not alive. */
    private static final Flesh NOWHERE = new Flesh(-1, List.of());
    /** What every player was last told, and what they are told next. */
    private static final Map<UUID, FleshPayload> TOLD = new HashMap<>();
    private static final Map<UUID, Long> STRUCK = new HashMap<>();
    private static final Map<UUID, Flesh> FLESH = new HashMap<>();

    private Living() {}

    public static boolean on() {
        return Config.LIVING_WALLS.get();
    }

    /** Tells someone what is alive round them. As often as you like: only what is new is sent. */
    public static void tell(ServerPlayer player, FleshPayload now) {
        if (now.equals(TOLD.get(player.getUUID()))) return;
        TOLD.put(player.getUUID(), now);
        FLESH.put(player.getUUID(), new Flesh(now.floor(), now.calm()));
        PacketDistributor.sendToPlayer(player, now);
    }

    public static void forget() {
        TOLD.clear();
        FLESH.clear();
        STRUCK.clear();
    }

    /** Their game has forgotten it, or never knew. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        TOLD.remove(event.getEntity().getUUID());
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TOLD.remove(event.getEntity().getUUID());
        FLESH.remove(event.getEntity().getUUID());
        STRUCK.remove(event.getEntity().getUUID());
    }

    // ---- hurting it
    /** Only the picture of a hole. */
    public static void wound(ServerLevel level, Vec3 at, float size) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 48, new WoundPayload(at, size));
    }

    /** @return whether it was alive there */
    private static boolean hurt(ServerLevel level, BlockPos pos, Direction side, Vec3 at, Vec3 dir, float amount, Entity by) {
        Flesh flesh = by == null ? NOWHERE : FLESH.getOrDefault(by.getUUID(), NOWHERE);
        if (flesh.floor != Lift.index(level)) flesh = NOWHERE;
        com.halcyon.deco.BoneDoorEntity door = ModBlocks.BONE_DOOR.get().entity(level, pos);
        if (door != null) door.hurt(by);
        if (!(door != null || level.getBlockState(pos).is(ModBlocks.FLESH_BLOCK) || on() && flesh.lives(level, pos, side, at))) return false;
        Vec3 out = Vec3.atLowerCornerOf(side.getNormal());
        Vec3 back = dir.subtract(out.scale(2 * dir.dot(out))).add(out).normalize(); // back out of the wall
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 64, new BloodPayload(-1, at.add(out.scale(0.22)), back, amount, Blood.Kind.RED, Blood.Style.CUT));
        if (door == null) wound(level, at, Math.min(1.5f, 0.6f + amount * 0.05f));
        level.playSound(null, at.x, at.y, at.z, ModSounds.ALIVE_WOUND.get(), SoundSource.BLOCKS, 0.8f, 0.85f + level.random.nextFloat() * 0.3f);
        return true;
    }

    public static void onShot(AmmoHitBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 dir = event.getAmmo().getDeltaMovement();
        if (dir.lengthSqr() < 1e-6) return;
        Entity by = event.getAmmo().getOwner();
        if (hurt(level, event.getHitResult().getBlockPos(), event.getHitResult().getDirection(), event.getHitResult().getLocation(), dir.normalize(), 9, by)) com.halcyon.facility.Alive.anger(level, event.getHitResult().getBlockPos());
    }

    public static void onStrike(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || event.getFace() == null) return;
        long now = player.level().getGameTime();
        if (now - STRUCK.getOrDefault(player.getUUID(), -100L) < 6) return;
        var hit = player.pick(player.blockInteractionRange() + 0.5, 1, false);
        Vec3 at = hit instanceof net.minecraft.world.phys.BlockHitResult b && b.getBlockPos().equals(event.getPos()) ? b.getLocation() : Vec3.atCenterOf(event.getPos()).add(Vec3.atLowerCornerOf(event.getFace().getNormal()).scale(0.5));
        if (!hurt(player.serverLevel(), event.getPos(), event.getFace(), at, player.getLookAngle(), 3, player)) return;
        STRUCK.put(player.getUUID(), now);
        Noise.emit(player.serverLevel(), at, 14, player);
    }
}
