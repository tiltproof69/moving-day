package com.marvvinekk.movingday.forge;

import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.platform.BlockInventory;
import com.marvvinekk.movingday.platform.Platform;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

final class ForgePlatform implements Platform {
    /** Set while Moving Day posts its own simulated break event, so its own listener ignores it. */
    static boolean simulating;

    @Override
    public String loaderName() {
        return "Forge";
    }

    @Override
    public String modVersion() {
        return ModList.get().getModContainerById(MovingDayCore.MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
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

    /**
     * R2 A6: {@code be.getCapability(ForgeCapabilities.ITEM_HANDLER, null)}; only block entities carry capabilities.
     * The six side handlers are added for mods whose side-less handler is read-only (see ItemHandlerInventory).
     */
    @Override
    @Nullable
    public BlockInventory findBlockInventory(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        if (be == null) {
            return null;
        }
        IItemHandler h = be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null);
        if (h == null) {
            return null;
        }
        List<IItemHandler> sides = new ArrayList<>();
        for (Direction d : Direction.values()) {
            IItemHandler s = be.getCapability(ForgeCapabilities.ITEM_HANDLER, d).resolve().orElse(null);
            if (s != null && s != h && sides.stream().noneMatch(x -> x == s)) {
                sides.add(s);
            }
        }
        return new ItemHandlerInventory(h, sides);
    }

    @Override
    @Nullable
    public List<ItemStack> itemInventoryContents(ItemStack stack) {
        IItemHandler h = stack.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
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
        return be != null && (be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).isPresent()
                || be.getCapability(ForgeCapabilities.ENERGY, null).isPresent());
    }

    /**
     * R2 A10: post our own {@code BlockEvent.BreakEvent} (never {@code ForgeHooks.onBlockBreakEvent}, which sends a
     * block-update packet). Its constructor asks the block for its XP drop; that is why simulated breaks are only
     * fired for leaving block-entity blocks.
     */
    @Override
    public boolean simulateBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        simulating = true;
        try {
            return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
        } finally {
            simulating = false;
        }
    }

    /** Languages carried over to the new player object after a respawn (Forge does not copy the field). */
    private static final Map<ServerPlayer, String> INHERITED = Collections.synchronizedMap(new WeakHashMap<>());

    static void cloned(ServerPlayer original, ServerPlayer replacement) {
        INHERITED.put(replacement, language0(original));
    }

    private static String language0(ServerPlayer player) {
        String own = player.getLanguage();
        String inherited = INHERITED.get(player);
        return inherited != null && "en_us".equals(own) ? inherited : own;
    }

    /**
     * Forge 1.19.2 patches the client language into {@code ServerPlayer} (R2 A8). The field starts as "en_us" and is
     * not copied by {@code restoreFrom}, so after a respawn the language of the previous object is used until the
     * client reports a different one.
     */
    @Override
    @Nullable
    public String language(ServerPlayer player) {
        return language0(player);
    }
}
