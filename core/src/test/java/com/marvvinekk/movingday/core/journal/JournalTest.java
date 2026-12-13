package com.marvvinekk.movingday.core.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.json.Json;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JournalTest {
    @TempDir
    Path dir;

    static Map<String, Object> block(String result, long x, List<Object> crates) {
        return Json.obj("type", Journal.TYPE_BLOCK, "dim", "minecraft:overworld", "pos", List.of(x, 64L, 0L),
                "block", "es:chest", "S", "hash-" + x, "result", result, "crates", crates);
    }

    @Test
    void batchIdsSortByTime() {
        String a = Journal.newBatchId(Instant.parse("2026-01-01T00:00:00Z"));
        String b = Journal.newBatchId(Instant.parse("2026-01-01T00:00:01Z"));
        assertTrue(a.compareTo(b) < 0);
        assertTrue(a.matches("20260101-000000-[0-9a-f]{4}"));
    }

    @Test
    void writesAndReadsBatches() throws Exception {
        try (Journal j = Journal.start(dir, "b1", "here", "op", Map.of("radius", 6L))) {
            j.record(block("packed", 1, List.of(List.of(1L, 65L, 0L))));
            j.end(Json.obj("itemsPacked", 10L));
        }
        try (Journal j = Journal.start(dir, "b2", "loaded", "console", null)) {
            j.record(block("packed", 2, List.of()));
            // crash: no end record
        }
        List<Journal.Batch> all = Journal.readAll(dir);
        assertEquals(2, all.size());
        assertTrue(all.get(0).finished());
        assertEquals(10L, all.get(0).summary().get("itemsPacked"));
        assertEquals(6L, all.get(0).start().get("radius"));
        assertFalse(all.get(1).finished());
        assertEquals(1, all.get(1).blocks().size());
    }

    @Test
    void tornRecordInUnfinishedBatchIsCountedNotFatal() throws Exception {
        try (Journal j = Journal.start(dir, "b", "here", "op", null)) {
            j.record(block("packed", 1, List.of()));
        }
        Files.write(Journal.fileFor(dir, "b"), "{\"type\":\"block\",\"po".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);
        Journal.Batch b = Journal.read(Journal.fileFor(dir, "b"));
        assertEquals(1, b.unreadable());
        assertEquals(1, b.blocks().size());
        assertNotNull(b.start());
    }

    /** Fake world: positions keyed by x. */
    static final class World implements Reconciler.WorldProbe {
        final Map<Long, Reconciler.SourceState> sources = new HashMap<>();
        final Map<Long, Boolean> crates = new HashMap<>();

        @Override
        public Reconciler.SourceState source(String dimension, List<Integer> pos, String blockId, String hash) {
            return sources.getOrDefault((long) pos.get(0), Reconciler.SourceState.UNLOADED);
        }

        @Override
        public Boolean cratePresent(String dimension, List<Integer> pos) {
            return crates.get((long) pos.get(0));
        }
    }

    @Test
    void reconcileClassifiesWithoutReplaying() throws Exception {
        try (Journal j = Journal.start(dir, "b", "here", "op", null)) {
            j.record(block("packed", 1, List.of(List.of(101L, 64L, 0L))));   // applied
            j.record(block("packed", 2, List.of(List.of(102L, 64L, 0L))));   // not applied
            j.record(block("packed", 3, List.of(List.of(103L, 64L, 0L))));   // crate missing → review
            j.record(block("packed", 4, List.of()));                          // unloaded → pending
            j.record(block("left", 5, List.of()));                            // no change
            j.record(block("packed", 6, List.of(List.of(106L, 64L, 0L))));   // crate chunk unloaded
            j.record(Json.obj("type", Journal.TYPE_BLOCK, "result", "packed", "pos", "garbage"));
        }
        World w = new World();
        w.sources.put(1L, Reconciler.SourceState.GONE);
        w.crates.put(101L, true);
        w.sources.put(2L, Reconciler.SourceState.ORIGINAL);
        w.sources.put(3L, Reconciler.SourceState.GONE);
        w.crates.put(103L, false);
        w.sources.put(6L, Reconciler.SourceState.CHANGED);

        List<Reconciler.StepResult> r = Reconciler.reconcile(Journal.read(Journal.fileFor(dir, "b")), w);
        assertEquals(List.of(Reconciler.Status.APPLIED, Reconciler.Status.NOT_APPLIED, Reconciler.Status.NEEDS_REVIEW,
                        Reconciler.Status.PENDING, Reconciler.Status.NO_CHANGE, Reconciler.Status.PENDING,
                        Reconciler.Status.NEEDS_REVIEW),
                r.stream().map(Reconciler.StepResult::status).toList());
    }
}
