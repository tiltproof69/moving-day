package com.marvvinekk.movingday;

import com.marvvinekk.movingday.core.MovingDayCore;
import com.marvvinekk.movingday.platform.Platform;
import com.mojang.logging.LogUtils;
import net.minecraft.SharedConstants;
import org.slf4j.Logger;

/**
 * Loader-independent entry point for Minecraft 1.21.1.
 */
public final class MovingDay {
    public static final Logger LOG = LogUtils.getLogger();

    private static Platform platform;

    private MovingDay() {
    }

    public static void init(Platform loaderPlatform) {
        if (platform != null) {
            throw new IllegalStateException("Moving Day initialised twice");
        }
        platform = loaderPlatform;
        LOG.info("{} {} on {} (Minecraft {})", MovingDayCore.MOD_NAME, platform.modVersion(),
                platform.loaderName(), minecraftVersion());
    }

    public static Platform platform() {
        if (platform == null) {
            throw new IllegalStateException("Moving Day is not initialised");
        }
        return platform;
    }

    public static String minecraftVersion() {
        return SharedConstants.getCurrentVersion().getName();
    }

    /** One line identifying this build: "Moving Day 1.0.0 (NeoForge, Minecraft 1.21.1)". */
    public static String versionLine() {
        return MovingDayCore.MOD_NAME + " " + platform().modVersion()
                + " (" + platform().loaderName() + ", Minecraft " + minecraftVersion() + ")";
    }
}
