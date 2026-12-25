package com.marvvinekk.movingday.core.plan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class PlanIndex {
    private final Plan plan;
    private final Map<String, LeavingEntry> byMod = new HashMap<>();
    private final Map<String, LeavingEntry> byItem = new HashMap<>();
    private final Map<String, LeavingEntry> byBlock = new HashMap<>();
    private final List<LeavingEntry> tags = new ArrayList<>();

    public PlanIndex(Plan plan) {
        this.plan = plan;
        for (LeavingEntry e : plan.leaving()) {
            switch (e.match().kind()) {
                case MOD:
                    byMod.putIfAbsent(e.match().value(), e);
                    break;
                case ITEM:
                    byItem.putIfAbsent(e.match().value(), e);
                    break;
                case BLOCK:
                    byBlock.putIfAbsent(e.match().value(), e);
                    break;
                case TAG:
                    tags.add(e);
                    break;
                default:
                    throw new IllegalStateException();
            }
        }
    }

    public Plan plan() {
        return plan;
    }

    public boolean isEmpty() {
        return plan.leaving().isEmpty();
    }

    public LeavingEntry forItem(String itemId, Predicate<String> hasTag) {
        LeavingEntry e = byItem.get(itemId);
        if (e == null) {
            e = byBlock.get(itemId);
        }
        return e != null ? e : fallback(itemId, hasTag);
    }

    public LeavingEntry forBlock(String blockId, Predicate<String> hasTag) {
        LeavingEntry e = byBlock.get(blockId);
        return e != null ? e : fallback(blockId, hasTag);
    }

    public LeavingEntry forNamespace(String namespace) {
        return byMod.get(namespace);
    }

    private LeavingEntry fallback(String id, Predicate<String> hasTag) {
        if (hasTag != null) {
            for (LeavingEntry t : tags) {
                if (hasTag.test(t.match().value())) {
                    return t;
                }
            }
        }
        return byMod.get(Match.namespaceOf(id));
    }
}
