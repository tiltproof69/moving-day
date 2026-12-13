package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.command.MovingDayCommands;
import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.platform.Platform;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(MovingDayCore.MOD_ID)
public final class MovingDayNeoForge {
    public MovingDayNeoForge(IEventBus modBus, ModContainer container) {
        MovingDay.init(new NeoForgePlatform(container));
        NeoForge.EVENT_BUS.addListener(MovingDayNeoForge::onRegisterCommands);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        MovingDayCommands.register(event.getDispatcher());
    }

    private record NeoForgePlatform(ModContainer container) implements Platform {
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
    }
}
