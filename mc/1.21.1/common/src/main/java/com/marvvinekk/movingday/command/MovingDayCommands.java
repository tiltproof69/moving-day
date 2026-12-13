package com.marvvinekk.movingday.command;

import com.marvvinekk.movingday.MovingDay;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * Brigadier tree for {@code /movingday} (Minecraft 1.21.1 era: Brigadier argument types, {@code hasPermission(int)}).
 */
public final class MovingDayCommands {
    private MovingDayCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("movingday")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(MovingDay.versionLine()), false);
                    return 1;
                }));
    }
}
