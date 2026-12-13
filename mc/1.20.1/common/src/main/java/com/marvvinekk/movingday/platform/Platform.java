package com.marvvinekk.movingday.platform;

import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The few things only the mod loader knows. Each loader project passes its implementation to
 * {@link com.marvvinekk.movingday.MovingDay#init(Platform)}.
 */
public interface Platform {
    /** Human-readable loader name, e.g. "NeoForge" or "Fabric". */
    String loaderName();

    /** Moving Day's own version from the mod metadata. */
    String modVersion();

    boolean isModLoaded(String modId);

    /** Display name of a mod (falls back to the namespace). */
    String modName(String namespace);

    /** The game's {@code config} folder. */
    Path configDir();

    /**
     * The loader's item interface of a block (NeoForge item-handler capability, Fabric {@code ItemStorage.SIDED}),
     * queried with a {@code null} side. Null if the loader offers none; the caller then falls back to a vanilla
     * {@link net.minecraft.world.Container}.
     */
    @Nullable
    BlockInventory findBlockInventory(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be);

    /** Read-only view of an item's own inventory (backpacks etc.) for scans; null if none. */
    @Nullable
    java.util.List<ItemStack> itemInventoryContents(ItemStack stack);

    /** True if the block exposes fluid or energy storage (reported: "stays inside the block parcel"). */
    boolean hasFluidOrEnergy(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be);

    /**
     * Fires the loader's block-break permission event without breaking anything (SPEC 4.5 "Permissions").
     * Returns true if no listener cancelled it.
     */
    boolean simulateBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state);

    /**
     * The client language the player reported (R2 A8). On 1.20.1 vanilla does not keep it: Forge patches in
     * {@code ServerPlayer.getLanguage()}, Fabric captures it with a small mixin. Null if not reported yet.
     */
    @Nullable
    String language(ServerPlayer player);
}
