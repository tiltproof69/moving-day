package com.marvvinekk.movingday.platform;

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
}
