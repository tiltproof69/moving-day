package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.conservation.Multiset;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.journal.Journal;
import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.core.report.BatchSummary;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * One pack operation (SPEC 3 "Batch"): id, journal, per-batch handler dedupe, running totals for the report.
 */
public final class Batch implements AutoCloseable {
    public final ServerState st;
    public final String id;
    public final String scope;
    public final String actorName;
    @Nullable
    public final ServerPlayer player;
    public final boolean checkPermissions;
    public final Translations t;
    public final PlanIndex index;
    public final Instant started = Instant.now();
    private Journal journal;
    private final long planRevision;
    private final Set<Object> handlers = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Crates of non-block-entity blocks, one open crate per chunk (SPEC 4.5). */
    final Map<Long, BlockPos> plainCrates = new HashMap<>();

    long itemsPacked;
    int containers;
    int crates;
    int sealed;
    int left;
    int partial;
    int itemParcels;
    int itemSwaps;
    long keptInBlocks;
    boolean conservationOk = true;
    int blocksDone;
    final Multiset packed = Multiset.of();
    final Map<String, String> names = new HashMap<>();
    final List<BatchSummary.Place> places = new ArrayList<>();

    public Batch(ServerState st, String scope, @Nullable ServerPlayer player, String actorName, boolean checkPermissions,
                 Translations t) {
        this.st = st;
        this.id = Journal.newBatchId(started);
        this.scope = scope;
        this.player = player;
        this.actorName = actorName;
        this.checkPermissions = checkPermissions;
        this.t = t;
        this.index = st.plans.index();
        this.planRevision = st.plans.revision();
    }

    /** True the first time a handler instance is seen in this batch (R2 A1 step 0). */
    boolean firstUse(Object handler) {
        return handlers.add(handler);
    }

    void record(Map<String, Object> rec) {
        try {
            if (journal == null) {
                journal = Journal.start(st.journalDir, id, scope, actorName, Json.obj("planRevision", planRevision));
            }
            journal.record(rec);
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot write journal record for batch {}", id, e);
        }
    }

    void place(String kind, String dim, BlockPos pos, String block, String note) {
        if (places.size() < 500) {
            places.add(new BatchSummary.Place(kind, dim, pos.getX(), pos.getY(), pos.getZ(), block, note));
        }
    }

    public int blocksDone() {
        return blocksDone;
    }

    public BatchSummary summary(Instant finished) {
        List<BatchSummary.TopItem> top = new ArrayList<>();
        for (Map.Entry<String, Long> e : packed.top(8)) {
            top.add(new BatchSummary.TopItem(names.getOrDefault(e.getKey(), e.getKey()), e.getValue()));
        }
        return new BatchSummary(id, scope, actorName, started, finished, itemsPacked, containers, crates, sealed, left,
                partial, itemParcels, itemSwaps, 0, conservationOk, top, places, keptInBlocks);
    }

    /** Writes the end record (with the summary) and closes the journal. */
    public BatchSummary finish() {
        BatchSummary s = summary(Instant.now());
        try {
            if (journal != null) {
                journal.end(s.toJson());
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot finish journal of batch {}", id, e);
        }
        close();
        return s;
    }

    @Override
    public void close() {
        try {
            if (journal != null) {
                journal.close();
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot close journal of batch {}", id, e);
        }
    }
}
