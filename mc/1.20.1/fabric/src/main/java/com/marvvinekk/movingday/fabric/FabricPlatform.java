package com.marvvinekk.movingday.fabric;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.platform.BlockInventory;
import com.marvvinekk.movingday.platform.Platform;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class FabricPlatform implements Platform {
    /** Client languages reported by players (captured by {@code ServerPlayerLanguageMixin}; keyed by UUID so a respawn keeps it). */
    private static final Map<UUID, String> LANGUAGES = new ConcurrentHashMap<>();

    public static void rememberLanguage(UUID player, String language) {
        LANGUAGES.put(player, language);
    }

    static void forgetLanguage(UUID player) {
        LANGUAGES.remove(player);
    }

    @Override
    @Nullable
    public String language(ServerPlayer player) {
        return LANGUAGES.get(player.getUUID());
    }

    /** Set while our own simulated break runs, so our own warning listener ignores it. */
    static boolean simulating;

    private final ArchitecturyBreak architectury = ArchitecturyBreak.find();

    @Override
    public String loaderName() {
        return "Fabric";
    }

    @Override
    public String modVersion() {
        return FabricLoader.getInstance().getModContainer(MovingDayCore.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public String modName(String namespace) {
        return FabricLoader.getInstance().getModContainer(namespace).map(c -> c.getMetadata().getName()).orElse(namespace);
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    @Nullable
    public BlockInventory findBlockInventory(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        Storage<ItemVariant> s = ItemStorage.SIDED.find(level, pos, state, be, null);
        return s == null ? null : new StorageInventory(s);
    }

    @Override
    @Nullable
    public List<ItemStack> itemInventoryContents(ItemStack stack) {
        // Fabric API 0.92 (1.20.1) has no item-held storage lookup (R2 A6): only vanilla shulker/bundle NBT is traversed.
        return null;
    }

    /** Fluids only: Fabric has no energy API of its own (Team Reborn Energy is a third-party library). */
    @Override
    public boolean hasFluidOrEnergy(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        return FluidStorage.SIDED.find(level, pos, state, be, null) != null;
    }

    /** R2 A10: Fabric's BEFORE invoker, and Architectury's BREAK when present (its own mixin path). */
    @Override
    public boolean simulateBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        simulating = true;
        try {
            BlockEntity be = level.getBlockEntity(pos);
            if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, be)) {
                return false;
            }
            return architectury == null || architectury.allows(level, pos, state, player);
        } finally {
            simulating = false;
        }
    }

    /**
     * {@code dev.architectury.event.events.common.BlockEvent.BREAK.invoker().breakBlock(level, pos, state, player,
     * null)} via reflection (no compile dependency). Signature verified against Architectury 13.0.12 sources.
     * If the call fails the block is treated as not allowed.
     */
    private record ArchitecturyBreak(Object event, Method invoker, Method breakBlock, Method isFalse) {
        @Nullable
        static ArchitecturyBreak find() {
            if (!FabricLoader.getInstance().isModLoaded("architectury")) {
                return null;
            }
            try {
                Class<?> blockEvent = Class.forName("dev.architectury.event.events.common.BlockEvent");
                Object event = blockEvent.getField("BREAK").get(null);
                Method invoker = Class.forName("dev.architectury.event.Event").getMethod("invoker");
                Class<?> breakType = Class.forName("dev.architectury.event.events.common.BlockEvent$Break");
                Method breakBlock = null;
                for (Method m : breakType.getMethods()) {
                    if (m.getName().equals("breakBlock") && m.getParameterCount() == 5) {
                        breakBlock = m;
                    }
                }
                Method isFalse = Class.forName("dev.architectury.event.EventResult").getMethod("isFalse");
                if (breakBlock == null) {
                    throw new NoSuchMethodException("BlockEvent.Break.breakBlock");
                }
                MovingDay.LOG.info("Moving Day: Architectury found; simulated break checks include its BlockEvent.BREAK");
                return new ArchitecturyBreak(event, invoker, breakBlock, isFalse);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                MovingDay.LOG.warn("Moving Day: Architectury is loaded but its break event could not be found; "
                        + "player-run 'pack here' will refuse every block", e);
                return new ArchitecturyBreak(null, null, null, null);
            }
        }

        boolean allows(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
            if (event == null) {
                return false;
            }
            try {
                Object listener = invoker.invoke(event);
                Object result = breakBlock.invoke(listener, level, pos, state, player, null);
                return result == null || !(Boolean) isFalse.invoke(result);
            } catch (ReflectiveOperationException | RuntimeException e) {
                MovingDay.LOG.warn("Moving Day: Architectury break check failed at {}; treating as not allowed", pos, e);
                return false;
            }
        }
    }
}
