package com.marvvinekk.movingday.fabric;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.command.MovingDayCommands;
import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.platform.Platform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;

public final class MovingDayFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        MovingDay.init(new FabricPlatform());
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> MovingDayCommands.register(dispatcher));
    }

    private static final class FabricPlatform implements Platform {
        @Override
        public String loaderName() {
            return "Fabric";
        }

        @Override
        public String modVersion() {
            return FabricLoader.getInstance().getModContainer(MovingDayCore.MOD_ID)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
        }

        @Override
        public boolean isModLoaded(String modId) {
            return FabricLoader.getInstance().isModLoaded(modId);
        }
    }
}
