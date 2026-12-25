package com.marvvinekk.movingday.core.plan;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PlanMerger {
    private PlanMerger() {
    }

    public static Plan merge(Plan local, Plan remote) {
        if (remote == null) {
            return local;
        }
        List<LeavingEntry> merged = new ArrayList<>();
        Set<Match> seen = new HashSet<>();
        for (LeavingEntry e : local.leaving()) {
            merged.add(e.withSource(LeavingEntry.LOCAL));
            seen.add(e.match());
        }
        for (LeavingEntry e : remote.leaving()) {
            if (seen.add(e.match())) {
                merged.add(e.withSource(LeavingEntry.REMOTE));
            }
        }
        return new Plan(local.formatVersion(),
                local.pack() != null ? local.pack() : remote.pack(),
                local.notice() != null ? local.notice() : remote.notice(),
                local.remote(), merged, local.auto(), local.reminders());
    }
}
