package com.halcyon.command;

import com.halcyon.infection.Infection;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /halcyon infection 0..100, for testing. */
public final class HalcyonCommand {
    private HalcyonCommand() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("halcyon").requires(s -> s.hasPermission(2))
                .then(Commands.literal("infection").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(c -> {
                            int percent = IntegerArgumentType.getInteger(c, "percent");
                            Infection.set(c.getSource().getPlayerOrException(), percent / 100f);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.infection", percent), false);
                            return percent;
                        }))));
    }
}
