package com.halcyon.deco;

import com.halcyon.Halcyon;
import com.halcyon.network.CrawlPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** People on their bellies in the ducts. In one, a person always lies flat. client/Vents.java moves them, and says when they push into an opening. */
public final class Crawl {
    private static final ResourceLocation FASTER = Halcyon.id("vents");
    /** On the client: when a duct was last clicked, for the view to follow the way in. */
    public static long clicked = -100;

    private Crawl() {}

    public static boolean duct(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof Duct;
    }

    /** The block their belly is in. */
    public static BlockPos cell(Player player) {
        return BlockPos.containing(player.getX(), player.getY() + 0.07, player.getZ());
    }

    public static boolean inside(Player player) {
        return duct(player.level(), cell(player));
    }

    /** Asked by both sides each tick, before the game picks a pose. */
    public static boolean flat(Player player) {
        if (player.isSpectator() || player.isPassenger() || player.isSleeping() || player.isFallFlying() || player.isInWater() || !player.isAlive()) return false;
        return inside(player) || player.getData(ModAttachments.PUSHING_IN) > player.level().getGameTime();
    }

    public static void push(Player player) {
        player.setData(ModAttachments.PUSHING_IN, player.level().getGameTime() + 10);
        if (flat(player)) player.setPose(Pose.SWIMMING);
    }

    /** The client is about to go in. Said before it moves, or the server would think that it walked into the metal. */
    public static void onPush(CrawlPayload payload, IPayloadContext context) {
        Player player = context.player();
        for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-1, 0, -1), player.blockPosition().offset(1, 2, 1)))
            if (duct(player.level(), pos)) {
                push(player);
                return;
            }
    }

    /** Pulls somebody who clicked on an opening up into it. */
    static boolean climbIn(Level level, BlockPos pos, Direction side, Player player) {
        if (player.isSpectator() || player.isPassenger() || player.getForcedPose() != null || inside(player) || player.isSecondaryUseActive()) return false;
        BlockState state = level.getBlockState(pos);
        BlockPos to = pos;
        if (!Duct.open(state, side)) {
            if (side != Direction.DOWN || !Duct.hole(state)) return false;
            to = null; // up through the hole, and on to sheet that still holds
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (Duct.open(state, d) && duct(level, pos.relative(d)) && !Duct.hole(level.getBlockState(pos.relative(d)))) to = pos.relative(d);
            if (to == null) return false;
        } else if (Duct.hole(state)) return false;
        Vec3 at = Vec3.atBottomCenterOf(to).add(0, Duct.SHEET + 0.001, 0);
        if (!level.noCollision(player, player.getDimensions(Pose.SWIMMING).makeBoundingBox(at).deflate(1.0E-4))) return false;
        if (level.isClientSide) clicked = level.getGameTime();
        else {
            push(player);
            player.teleportTo(at.x, at.y, at.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            level.playSound(null, to, ModSounds.VENT_COVER.get(), SoundSource.PLAYERS, 0.5f, 0.75f);
        }
        return true;
    }

    public static void onTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (inside(player) && !player.getAbilities().flying) { // the server lets everyone sink a little within its tick, and in a shaft that would be out of the duct
            player.setDeltaMovement(Vec3.ZERO);
            player.setData(ModAttachments.PUSHING_IN, Math.max(player.getData(ModAttachments.PUSHING_IN), player.level().getGameTime() + 2));
        }
        boolean in = flat(player);
        if (in && player.fallDistance < 4) player.resetFallDistance(); // they brace themselves against the sides
        AttributeInstance slow = player.getAttribute(Attributes.SNEAKING_SPEED);
        if (slow == null) return;
        boolean faster = in && !player.isShiftKeyDown(), was = slow.hasModifier(FASTER);
        if (faster && !was) slow.addTransientModifier(new AttributeModifier(FASTER, 0.22, AttributeModifier.Operation.ADD_VALUE));
        else if (!faster && was) slow.removeModifier(FASTER);
    }
}
