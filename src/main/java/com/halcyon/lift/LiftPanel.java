package com.halcyon.lift;

import com.halcyon.deco.Fixture;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** The buttons of a lift, in the car and beside its doors. One that was put up by hand belongs to no lift and does nothing. */
public class LiftPanel extends Fixture implements EntityBlock {
    public LiftPanel(Properties properties) {
        super(properties, Shapes.box(0.1875, 0, 0.0625, 0.8125, 0.075, 0.9375), false);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        MinecraftServer server = level.getServer();
        if (server != null && level.getBlockEntity(pos) instanceof LiftPanelEntity panel) {
            boolean good = Lifts.get(server).press(panel, player);
            if (!good && Lifts.get(server).choked(panel)) player.displayClientMessage(Component.translatable("halcyon.lift.choked"), true);
            else if (!good && Lifts.get(server).unpowered(panel)) player.displayClientMessage(Component.translatable("halcyon.lift.unpowered"), true);
            if (panel.id() < 0) player.displayClientMessage(Component.translatable("halcyon.lift.dead"), true);
            level.playSound(null, pos, (good ? ModSounds.TERMINAL_YES : ModSounds.TERMINAL_NO).get(), SoundSource.BLOCKS, 0.6f, 0.9f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LiftPanelEntity(pos, state);
    }
}
