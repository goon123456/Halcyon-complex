package com.halcyon.client;

import com.halcyon.deco.Crawl;
import com.halcyon.deco.Duct;
import com.halcyon.network.CrawlPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Getting about in the ducts: walk or jump into an opening, hold jump to climb a shaft, sneak to slide down it. */
public final class Vents {
    private static final int GLIDE = 9;
    private static boolean up, forward;
    private static Vec3 eye = Vec3.ZERO, from;
    private static int age, told;

    private Vents() {}

    static void onInput(MovementInputUpdateEvent event) {
        up = event.getInput().jumping;
        forward = event.getInput().forwardImpulse > 0.01f;
        if (event.getEntity() instanceof LocalPlayer player && !player.getAbilities().flying && Crawl.flat(player) && Crawl.inside(player)) event.getInput().jumping = false; // there is no room to
    }

    static void onMove(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player != Minecraft.getInstance().player || player.getAbilities().flying || player.isSpectator() || player.isPassenger() || player.isInWater() || player.getForcedPose() != null) return;
        if (Crawl.inside(player) || climbingOut(player)) shaft(player);
        else if (forward && !player.isShiftKeyDown()) push(player);
    }

    private static boolean climbingOut(LocalPlayer player) {
        return up && Duct.open(player.level().getBlockState(BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ())), Direction.UP);
    }

    /** With a way up or down they hold on by their knees and elbows. */
    private static void shaft(LocalPlayer player) {
        BlockPos at = Crawl.inside(player) ? Crawl.cell(player) : BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ());
        BlockState state = player.level().getBlockState(at);
        boolean above = Duct.open(state, Direction.UP), below = Duct.open(state, Direction.DOWN);
        Vec3 v = player.getDeltaMovement();
        if (Duct.hole(state) && !forward && player.onGround() && Crawl.inside(player)) { // to stop on the torn piece is to go through it
            player.setDeltaMovement(towards(at.getX() + 0.5 - player.getX()), v.y, towards(at.getZ() + 0.5 - player.getZ()));
            return;
        }
        if (!above && !below || v.y < -0.7) return;
        boolean down = player.isShiftKeyDown() && !up && below, floor = !below && player.getY() < at.getY() + Duct.SHEET + 0.02;
        if (floor && !up) return;
        if (down) player.setDeltaMovement(towards(at.getX() + 0.5 - player.getX()), -0.16, towards(at.getZ() + 0.5 - player.getZ()));
        else player.setDeltaMovement(v.x, up ? 0.15 : 0, v.z);
    }

    private static double towards(double way) {
        return Mth.clamp(way * 0.5, -0.12, 0.12);
    }

    private static void push(LocalPlayer player) {
        Direction ahead = player.getDirection();
        Vec3 way = Vec3.atLowerCornerOf(ahead.getNormal()), look = Vec3.directionFromRotation(0, player.getYRot());
        if (look.dot(way) < 0.75) return;
        for (int i = 0; i < 6; i++) { // they get down a little before it, so that the eyes are low enough in time
            double reach = i < 3 ? 0.55 : player.onGround() ? 1.05 : 0.7;
            BlockPos at = BlockPos.containing(player.getX() + way.x * reach, player.getY() + 0.01 + i % 3, player.getZ() + way.z * reach);
            BlockState state = player.level().getBlockState(at);
            double lip = at.getY() + Duct.SHEET, rise = lip - player.getY();
            if (!Duct.open(state, ahead.getOpposite()) || Duct.hole(state) && i % 3 == 0 && player.onGround() && !Crawl.duct(player.level(), at.relative(ahead)) || rise > 0.62) continue;
            Vec3 off = Vec3.atBottomCenterOf(at).subtract(player.position());
            double aside = off.x * way.z + off.z * way.x; // how far to the side of the opening they are
            if (Math.abs(aside) > 0.6) continue;
            if (!player.level().noCollision(player, player.getDimensions(net.minecraft.world.entity.Pose.SWIMMING).makeBoundingBox(Vec3.atBottomCenterOf(at).subtract(way.scale(0.33)).add(0, Duct.SHEET + 0.001, 0)))) continue; // a cover is shut
            if (player.tickCount - told >= 4 || player.tickCount < told) {
                PacketDistributor.sendToServer(new CrawlPayload());
                told = player.tickCount;
            }
            Crawl.push(player);
            double nudge = Mth.clamp(aside * 0.35, -0.12, 0.12);
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(way.x != 0 ? v.x : nudge, !player.onGround() && rise > -0.02 ? Math.max(v.y, 0.18) : v.y, way.z != 0 ? v.z : nudge);
            return;
        }
    }

    /** After being pulled up into a duct the view goes there, and does not jump. */
    static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            from = null;
            return;
        }
        Vec3 now = player.getEyePosition();
        if (from != null && ++age >= GLIDE) from = null;
        if (Math.abs(player.level().getGameTime() - Crawl.clicked) < 20 && now.distanceTo(eye) > 0.6 && Crawl.inside(player)) {
            from = eye;
            age = 0;
            Crawl.clicked = -100;
        }
        eye = now;
    }

    /** Where the view is, or null if it is where the game has it. */
    public static Vec3 view(net.minecraft.world.entity.Entity who, Vec3 at, float partial) {
        if (from == null || who != Minecraft.getInstance().player) return null;
        float t = Mth.clamp((age + partial) / GLIDE, 0, 1);
        return from.lerp(at, t * t * (3 - 2 * t));
    }
}
