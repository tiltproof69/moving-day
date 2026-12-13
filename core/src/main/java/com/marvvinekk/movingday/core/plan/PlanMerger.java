package com.marvvinekk.movingday.core.plan;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Merges the local plan with a remote plan (SPEC 4.2). Remote {@code leaving} entries are added unless the local
 * plan has an entry with the same match (local wins). Only {@code leaving}, {@code pack} and {@code notice} are
 * taken from the remote plan, and pack/notice only when the local plan has none: a remote file can never switch
 * on auto mode, change reminders or point to another remote URL.
 */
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
