package com.marvvinekk.movingday.core.plan;

import java.util.List;

/** {@code config/movingday/plan.json} (SPEC 4.1), already type-checked. */
public record Plan(int formatVersion, PackInfo pack, String notice, Remote remote, List<LeavingEntry> leaving,
                   Auto auto, Reminders reminders) {
    public static final int FORMAT_VERSION = 1;
    public static final String SCHEMA_URL =
            "https://raw.githubusercontent.com/tiltproof69/moving-day/main/schema/plan.schema.json";

    public static final Plan EMPTY = new Plan(FORMAT_VERSION, null, null, null, List.of(), Auto.DEFAULT,
            Reminders.DEFAULT);

    public Plan {
        leaving = List.copyOf(leaving);
        auto = auto == null ? Auto.DEFAULT : auto;
        reminders = reminders == null ? Reminders.DEFAULT : reminders;
    }

    public Plan withLeaving(List<LeavingEntry> newLeaving) {
        return new Plan(formatVersion, pack, notice, remote, newLeaving, auto, reminders);
    }

    public record PackInfo(String name, String version) {
    }

    /** Opt-in remote plan (HTTPS only). */
    public record Remote(String url, int refreshHours) {
        public static final int DEFAULT_REFRESH_HOURS = 6;
    }

    public record Auto(boolean packInventoriesOnJoin, boolean packBlocksOnChunkLoad) {
        public static final Auto DEFAULT = new Auto(false, false);
    }

    public record Reminders(boolean onLogin, int cooldownMinutes) {
        public static final Reminders DEFAULT = new Reminders(true, 60);
    }
}
