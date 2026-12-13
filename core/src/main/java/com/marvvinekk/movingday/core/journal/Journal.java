package com.marvvinekk.movingday.core.journal;

import com.marvvinekk.movingday.core.io.AppendOnlyLog;
import com.marvvinekk.movingday.core.json.Json;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Batch journal: {@code <world>/movingday/journal/<batchId>.jsonl} (SPEC 4.7). One record per step, forced to disk.
 * The journal is a <b>record, never replayed</b>: the world on disk is the only source of truth. Unfinished
 * batches are reconciled against the world ({@link Reconciler}) and reported; nothing is re-executed.
 */
public final class Journal implements Closeable {
    public static final String TYPE_START = "batch-start";
    public static final String TYPE_BLOCK = "block";
    public static final String TYPE_ITEMS = "items";
    public static final String TYPE_END = "batch-end";

    private static final DateTimeFormatter ID_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final String batchId;
    private final AppendOnlyLog log;

    private Journal(String batchId, AppendOnlyLog log) {
        this.batchId = batchId;
        this.log = log;
    }

    /** New batch id, e.g. {@code 20261213-021500-7f3a} (UTC time + random suffix). */
    public static String newBatchId(Instant now) {
        return ID_TIME.format(now) + "-" + String.format(Locale.ROOT, "%04x", ThreadLocalRandom.current().nextInt(0x10000));
    }

    public static Path fileFor(Path dir, String batchId) {
        return dir.resolve(batchId + ".jsonl");
    }

    /** Starts a batch: creates the file and writes the start record. */
    public static Journal start(Path dir, String batchId, String scope, String actor, Map<String, Object> extra)
            throws IOException {
        AppendOnlyLog log = AppendOnlyLog.open(fileFor(dir, batchId));
        Journal j = new Journal(batchId, log);
        Map<String, Object> rec = Json.obj("type", TYPE_START, "batch", batchId, "t", Instant.now().toEpochMilli(),
                "scope", scope, "actor", actor);
        if (extra != null) {
            rec.putAll(extra);
        }
        log.append(rec);
        return j;
    }

    public String batchId() {
        return batchId;
    }

    /** Appends a step record ({@code type} is required) and forces it to disk. */
    public void record(Map<String, Object> rec) throws IOException {
        if (!(rec.get("type") instanceof String)) {
            throw new IllegalArgumentException("record needs a type");
        }
        rec.putIfAbsent("batch", batchId);
        rec.putIfAbsent("t", Instant.now().toEpochMilli());
        log.append(rec);
    }

    public void end(Map<String, Object> summary) throws IOException {
        log.append(Json.obj("type", TYPE_END, "batch", batchId, "t", Instant.now().toEpochMilli(), "summary", summary));
    }

    @Override
    public void close() throws IOException {
        log.close();
    }

    /** A journal file as read back from disk. */
    public record Batch(String batchId, Path file, List<Map<String, Object>> records, boolean finished,
                        int unreadable) {
        public List<Map<String, Object>> blocks() {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : records) {
                if (TYPE_BLOCK.equals(r.get("type"))) {
                    out.add(r);
                }
            }
            return out;
        }

        public Map<String, Object> start() {
            for (Map<String, Object> r : records) {
                if (TYPE_START.equals(r.get("type"))) {
                    return r;
                }
            }
            return null;
        }

        @SuppressWarnings("unchecked")
        public Map<String, Object> summary() {
            for (Map<String, Object> r : records) {
                if (TYPE_END.equals(r.get("type")) && r.get("summary") instanceof Map) {
                    return (Map<String, Object>) r.get("summary");
                }
            }
            return null;
        }
    }

    public static Batch read(Path file) throws IOException {
        AppendOnlyLog.ReadResult r = AppendOnlyLog.read(file);
        String name = file.getFileName().toString();
        String id = name.endsWith(".jsonl") ? name.substring(0, name.length() - 6) : name;
        boolean finished = r.records.stream().anyMatch(rec -> TYPE_END.equals(rec.get("type")));
        return new Batch(id, file, r.records, finished, r.corruptLines + r.tornTail);
    }

    /** All batches in the folder, oldest first (ids sort by time). */
    public static List<Batch> readAll(Path dir) throws IOException {
        List<Batch> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.jsonl")) {
            for (Path p : ds) {
                files.add(p);
            }
        }
        files.sort(null);
        for (Path p : files) {
            out.add(read(p));
        }
        return out;
    }
}
