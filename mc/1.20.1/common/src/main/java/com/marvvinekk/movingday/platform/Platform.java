package com.marvvinekk.movingday.platform;

import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public interface Platform {
    String loaderName();

    String modVersion();

    boolean isModLoaded(String modId);

    String modName(String namespace);

    Path configDir();

    @Nullable
    BlockInventory findBlockInventory(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be);

    @Nullable
    java.util.List<ItemStack> itemInventoryContents(ItemStack stack);

    boolean hasFluidOrEnergy(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be);

    boolean simulateBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state);

    @Nullable
    String language(ServerPlayer player);
}
