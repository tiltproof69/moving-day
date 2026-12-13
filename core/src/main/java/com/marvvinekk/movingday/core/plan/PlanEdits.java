package com.marvvinekk.movingday.core.plan;

import java.util.ArrayList;
import java.util.List;

/** {@code /movingday plan add mod} and {@code plan remove} (SPEC 4.8). Pure functions over {@link Plan}. */
public final class PlanEdits {
    private PlanEdits() {
    }

    /**
     * Adds {@code mod:<modId>} with default actions, or updates {@code removedIn} if the entry already exists.
     *
     * @return the new plan, or null if {@code modId} is not a valid namespace
     */
    public static Plan addMod(Plan plan, String modId, String removedIn) {
        Match match = Match.parse("mod:" + modId);
        if (match == null || (removedIn != null && !Versions.isValid(removedIn))) {
            return null;
        }
        List<LeavingEntry> list = new ArrayList<>();
        boolean replaced = false;
        for (LeavingEntry e : plan.leaving()) {
            if (e.match().equals(match) && !LeavingEntry.REMOTE.equals(e.source())) {
                list.add(new LeavingEntry(match, removedIn != null ? removedIn : e.removedIn(), e.reason(),
                        e.message(), e.blocks(), e.items(), e.replacement(), LeavingEntry.LOCAL));
                replaced = true;
            } else {
                list.add(e);
            }
        }
        if (!replaced) {
            list.add(new LeavingEntry(match, removedIn, null, null, null, null, null, LeavingEntry.LOCAL));
        }
        return plan.withLeaving(list);
    }

    /**
     * Removes the local entry with exactly this match.
     *
     * @return the new plan, or null if no local entry matched
     */
    public static Plan remove(Plan plan, String matchText) {
        Match match = Match.parse(matchText);
        if (match == null) {
            return null;
        }
        List<LeavingEntry> list = new ArrayList<>();
        boolean removed = false;
        for (LeavingEntry e : plan.leaving()) {
            if (e.match().equals(match) && !LeavingEntry.REMOTE.equals(e.source())) {
                removed = true;
            } else {
                list.add(e);
            }
        }
        return removed ? plan.withLeaving(list) : null;
    }
}
