package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.command.MovingDayCommands;
import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.events.CommonEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** NeoForge 1.21.1 entry point: wires NeoForge events to {@link CommonEvents}. Registers nothing in registries. */
@Mod(MovingDayCore.MOD_ID)
public final class MovingDayNeoForge {
    public MovingDayNeoForge(IEventBus modBus, ModContainer container) {
        MovingDay.init(new NeoForgePlatform(container));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent e) -> MovingDayCommands.register(e.getDispatcher()));
        // AboutToStart runs before loadLevel(): ServerStartingEvent comes after the spawn and force-loaded chunks
        // have loaded (DedicatedServer.initServer l.191 vs l.230), and their load events would be missed.
        bus.addListener((ServerAboutToStartEvent e) -> CommonEvents.serverStarting(e.getServer()));
        bus.addListener((ServerStartedEvent e) -> CommonEvents.serverStarted(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> CommonEvents.serverStopping(e.getServer()));
        bus.addListener((ServerStoppedEvent e) -> CommonEvents.serverStopped(e.getServer()));
        bus.addListener((ServerTickEvent.Post e) -> CommonEvents.serverTick(e.getServer()));
        bus.addListener((LevelEvent.Save e) -> {
            // fired after the level's chunks were handed to the writer; once per level, react to the overworld
            if (e.getLevel() instanceof ServerLevel l && l.dimension() == Level.OVERWORLD) {
                CommonEvents.worldSaved(l.getServer(), false);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.playerJoined(p);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.playerLeft(p);
            }
        });
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel l) {
                CommonEvents.chunkLoaded(l.dimension(), e.getChunk().getPos());
            }
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel l) {
                CommonEvents.chunkUnloaded(l.dimension(), e.getChunk().getPos());
            }
        });
        bus.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide()) {
                CommonEvents.entityJoined(e.getEntity());
            }
        });
        bus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() instanceof ServerPlayer p && CommonEvents.useItem(p, e.getHand())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
        });
        bus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer p && CommonEvents.useBlock(p, e.getHand(), e.getPos())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
        });
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.blockPlacedOrBroken(p, e.getPlacedBlock());
            }
        });
        bus.addListener((BreakBlockEvent e) -> {
            if (!NeoForgePlatform.simulating && e.getPlayer() instanceof ServerPlayer p) {
                CommonEvents.blockPlacedOrBroken(p, e.getState());
            }
        });
        bus.addListener((ItemEntityPickupEvent.Post e) -> {
            if (e.getPlayer() instanceof ServerPlayer p) {
                CommonEvents.itemPickedUpOrCrafted(p, e.getOriginalStack());
            }
        });
        bus.addListener((PlayerEvent.ItemCraftedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.itemPickedUpOrCrafted(p, e.getCrafting());
            }
        });
    }
}
