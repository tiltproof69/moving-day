package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

public final class Permissions {
    public static final int OP = 2;

    private Permissions() {
    }

    public static boolean maySource(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state,
                                    boolean simulateBreak) {
        if (!vanilla(player, level, pos)) {
            return false;
        }
        return !simulateBreak || MovingDay.platform().simulateBreak(player, level, pos, state);
    }

    public static boolean mayCrate(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return vanilla(player, level, pos);
    }

    private static boolean vanilla(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return level.mayInteract(player, pos)
                && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer());
    }
}
