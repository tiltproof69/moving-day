package com.marvvinekk.movingday.fabric;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.command.MovingDayCommands;
import com.marvvinekk.movingday.events.CommonEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;

/**
 * Fabric 1.21.1 entry point: wires Fabric API events to {@link CommonEvents}. Fabric API has no pickup, craft or
 * place event and SPEC 7.3 allows no mixin for them on this version, so those warnings are NeoForge-only here;
 * Fabric players get the warning when they right-click with or on a leaving item/block.
 */
public final class MovingDayFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        MovingDay.init(new FabricPlatform());
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> MovingDayCommands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(CommonEvents::serverStarting);
        ServerLifecycleEvents.SERVER_STARTED.register(CommonEvents::serverStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(CommonEvents::serverStopping);
        ServerLifecycleEvents.SERVER_STOPPED.register(CommonEvents::serverStopped);
        // after MinecraftServer.saveEverything / saveAllChunks; flush=true only when the writes were awaited
        ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> CommonEvents.worldSaved(server, flush));
        ServerTickEvents.END_SERVER_TICK.register(CommonEvents::serverTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> CommonEvents.playerJoined(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CommonEvents.playerLeft(handler.getPlayer()));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> CommonEvents.chunkLoaded(level.dimension(), chunk.getPos()));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> CommonEvents.chunkUnloaded(level.dimension(), chunk.getPos()));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> CommonEvents.entityJoined(entity));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (player instanceof ServerPlayer sp && CommonEvents.useItem(sp, hand)) {
                return InteractionResultHolder.success(player.getItemInHand(hand));
            }
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer sp && CommonEvents.useBlock(sp, hand, hit.getBlockPos())) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (!FabricPlatform.simulating && player instanceof ServerPlayer sp) {
                CommonEvents.blockPlacedOrBroken(sp, state);
            }
        });
    }
}
