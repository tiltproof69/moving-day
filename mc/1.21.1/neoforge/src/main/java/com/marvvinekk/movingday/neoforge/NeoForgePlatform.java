package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.platform.BlockInventory;
import com.marvvinekk.movingday.platform.Platform;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

final class NeoForgePlatform implements Platform {
    /** Set while Moving Day posts its own simulated break event, so its own listener ignores it. */
    static boolean simulating;

    private final ModContainer container;

    NeoForgePlatform(ModContainer container) {
        this.container = container;
    }

    @Override
    public String loaderName() {
        return "NeoForge";
    }

    @Override
    public String modVersion() {
        return container.getModInfo().getVersion().toString();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public String modName(String namespace) {
        return ModList.get().getModContainerById(namespace).map(c -> c.getModInfo().getDisplayName()).orElse(namespace);
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    @Nullable
    public BlockInventory findBlockInventory(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, null);
        if (h == null) {
            return null;
        }
        // Side handlers, for mods whose side-less handler is read-only (see ItemHandlerInventory).
        List<IItemHandler> sides = new ArrayList<>();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            IItemHandler s = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, d);
            if (s != null && s != h && sides.stream().noneMatch(x -> x == s)) {
                sides.add(s);
            }
        }
        return new ItemHandlerInventory(h, sides);
    }

    @Override
    @Nullable
    public List<ItemStack> itemInventoryContents(ItemStack stack) {
        IItemHandler h = stack.getCapability(Capabilities.ItemHandler.ITEM);
        if (h == null) {
            return null;
        }
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            if (!s.isEmpty()) {
                out.add(s.copy());
            }
        }
        return out;
    }

    @Override
    public boolean hasFluidOrEnergy(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, be, null) != null
                || level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, state, be, null) != null;
    }

    /** R2 A10: post our own {@code BlockEvent.BreakEvent}; never {@code CommonHooks.fireBlockBreak} (side effects). */
    @Override
    public boolean simulateBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        simulating = true;
        try {
            return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
        } finally {
            simulating = false;
        }
    }
}
