package com.marvvinekk.movingday.forge;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.command.MovingDayCommands;
import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.events.CommonEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;

/** Forge 1.20.1 entry point: wires Forge events to {@link CommonEvents}. Registers nothing in registries. */
@Mod(MovingDayCore.MOD_ID)
public final class MovingDayForge {
    public MovingDayForge() {
        MovingDay.init(new ForgePlatform());
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent e) -> MovingDayCommands.register(e.getDispatcher()));
        // AboutToStart runs before loadLevel(), so the load events of spawn and force-loaded chunks are seen.
        bus.addListener((ServerAboutToStartEvent e) -> CommonEvents.serverStarting(e.getServer()));
        bus.addListener((ServerStartedEvent e) -> CommonEvents.serverStarted(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> CommonEvents.serverStopping(e.getServer()));
        bus.addListener((ServerStoppedEvent e) -> CommonEvents.serverStopped(e.getServer()));
        bus.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) {
                CommonEvents.serverTick(e.getServer());
            }
        });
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
        bus.addListener((PlayerEvent.Clone e) -> {
            if (e.getOriginal() instanceof ServerPlayer o && e.getEntity() instanceof ServerPlayer p) {
                ForgePlatform.cloned(o, p);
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
        bus.addListener((BlockEvent.BreakEvent e) -> {
            if (!ForgePlatform.simulating && e.getPlayer() instanceof ServerPlayer p) {
                CommonEvents.blockPlacedOrBroken(p, e.getState());
            }
        });
        bus.addListener((PlayerEvent.ItemPickupEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.itemPickedUpOrCrafted(p, e.getStack());
            }
        });
        bus.addListener((PlayerEvent.ItemCraftedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CommonEvents.itemPickedUpOrCrafted(p, e.getCrafting());
            }
        });
    }
}
