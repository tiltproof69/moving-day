package com.marvvinekk.movingday.core.parcel;

import com.marvvinekk.movingday.core.io.AppendOnlyLog;
import com.marvvinekk.movingday.core.json.Json;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The parcel ledger: {@code <world>/movingday/parcels/ledger.jsonl} (SPEC 4.6, R2 A2).
 *
 * <p>Every parcel gets a SEALED record <em>before</em> its item exists. Unpacking is two-phase: OPENING is
 * written (and forced to disk) before the original item is given back; OPENED is written only after the next
 * successful world save. On startup any OPENING entry reverts to SEALED, because the world on disk may not
 * contain the unpack. OPENED parcels refuse to open again (creative copies of the same parcel).
 *
 * <p>The ledger is Moving Day's own file, not SavedData, so it is durable before the world can reference a parcel.
 */
public final class ParcelLedger implements Closeable {
    /** Current view of one parcel. */
    public record Entry(UUID uuid, ParcelState state, String itemId, int count, String batch, String sha256,
                        boolean external, Instant created, Instant changed) {
        Entry withState(ParcelState s, Instant at) {
            return new Entry(uuid, s, itemId, count, batch, sha256, external, created, at);
        }
    }

    public enum OpenCheck {
        OK, UNKNOWN, ALREADY_OPENING, ALREADY_OPENED
    }

    private final AppendOnlyLog log;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private final Set<UUID> pendingOpened = new LinkedHashSet<>();
    private final int revertedAtStartup;
    private final int skippedRecords;

    private ParcelLedger(AppendOnlyLog log, int reverted, int skipped) {
        this.log = log;
        this.revertedAtStartup = reverted;
        this.skippedRecords = skipped;
    }

    /** Opens (or creates) the ledger and reverts OPENING entries to SEALED. */
    public static ParcelLedger open(Path file) throws IOException {
        AppendOnlyLog.ReadResult read = AppendOnlyLog.read(file);
        Map<UUID, Entry> state = new LinkedHashMap<>();
        int skipped = read.corruptLines + read.tornTail;
        for (Map<String, Object> r : read.records) {
            if (!apply(state, r)) {
                skipped++;
            }
        }
        AppendOnlyLog log = AppendOnlyLog.open(file);
        List<UUID> toRevert = new ArrayList<>();
        for (Entry e : state.values()) {
            if (e.state() == ParcelState.OPENING) {
                toRevert.add(e.uuid());
            }
        }
        ParcelLedger ledger = new ParcelLedger(log, toRevert.size(), skipped);
        ledger.entries.putAll(state);
        for (UUID u : toRevert) {
            ledger.transition(u, ParcelState.SEALED, "startup-revert");
        }
        return ledger;
    }

    private static boolean apply(Map<UUID, Entry> state, Map<String, Object> r) {
        UUID uuid;
        try {
            uuid = UUID.fromString(String.valueOf(r.get("uuid")));
        } catch (IllegalArgumentException e) {
            return false;
        }
        ParcelState s = ParcelState.parse(r.get("state"));
        if (s == null) {
            return false;
        }
        Instant at = r.get("t") instanceof Long ? Instant.ofEpochMilli((Long) r.get("t")) : Instant.EPOCH;
        Entry existing = state.get(uuid);
        if (existing == null) {
            if (s != ParcelState.SEALED || !(r.get("id") instanceof String)) {
                return false; // first record of a parcel must be its full SEALED record
            }
            int count = r.get("count") instanceof Long ? ((Long) r.get("count")).intValue() : 0;
            state.put(uuid, new Entry(uuid, s, (String) r.get("id"), count,
                    r.get("batch") instanceof String ? (String) r.get("batch") : null,
                    r.get("sha256") instanceof String ? (String) r.get("sha256") : null,
                    Boolean.TRUE.equals(r.get("external")), at, at));
        } else {
            state.put(uuid, existing.withState(s, at));
        }
        return true;
    }

    /** Records a new parcel. Must return before the parcel item is created. */
    public synchronized Entry seal(UUID uuid, String itemId, int count, String batch, String sha256, boolean external)
            throws IOException {
        if (entries.containsKey(uuid)) {
            throw new IllegalStateException("parcel " + uuid + " already in the ledger");
        }
        Instant now = Instant.now();
        log.append(Json.obj("t", now.toEpochMilli(), "uuid", uuid.toString(), "state", ParcelState.SEALED.id(),
                "id", itemId, "count", (long) count, "batch", batch, "sha256", sha256,
                "external", external ? Boolean.TRUE : null));
        Entry e = new Entry(uuid, ParcelState.SEALED, itemId, count, batch, sha256, external, now, now);
        entries.put(uuid, e);
        return e;
    }

    public synchronized OpenCheck canOpen(UUID uuid) {
        Entry e = entries.get(uuid);
        if (e == null) {
            return OpenCheck.UNKNOWN;
        }
        switch (e.state()) {
            case SEALED:
                return OpenCheck.OK;
            case OPENING:
                return OpenCheck.ALREADY_OPENING;
            default:
                return OpenCheck.ALREADY_OPENED;
        }
    }

    /** Phase 1 of unpack: SEALED → OPENING, forced to disk. Returns false (nothing written) if not SEALED. */
    public synchronized boolean beginOpen(UUID uuid) throws IOException {
        if (canOpen(uuid) != OpenCheck.OK) {
            return false;
        }
        transition(uuid, ParcelState.OPENING, null);
        pendingOpened.add(uuid);
        return true;
    }

    /** Decode or give-back failed after {@link #beginOpen}: back to SEALED. */
    public synchronized void abortOpen(UUID uuid, String reason) throws IOException {
        Entry e = entries.get(uuid);
        if (e != null && e.state() == ParcelState.OPENING) {
            transition(uuid, ParcelState.SEALED, reason);
        }
        pendingOpened.remove(uuid);
    }

    /** Parcels opened since the ledger was opened and not yet confirmed. */
    public synchronized Set<UUID> pending() {
        return Set.copyOf(pendingOpened);
    }

    /** Phase 2: call after a successful world save. Marks every pending OPENING parcel OPENED. */
    public synchronized int confirmAfterSave() throws IOException {
        return confirm(new ArrayList<>(pendingOpened));
    }

    /**
     * Phase 2 for a subset: those that were already pending when an earlier save started (the Minecraft layer waits
     * for one more save, because autosaves hand chunks to an asynchronous writer).
     */
    public synchronized int confirm(Collection<UUID> uuids) throws IOException {
        int n = 0;
        for (UUID u : uuids) {
            if (!pendingOpened.contains(u)) {
                continue;
            }
            Entry e = entries.get(u);
            if (e != null && e.state() == ParcelState.OPENING) {
                transition(u, ParcelState.OPENED, null);
                n++;
            }
            pendingOpened.remove(u);
        }
        return n;
    }

    /** Op override: an OPENED parcel may be opened again (e.g. the original was lost). */
    public synchronized boolean reseal(UUID uuid, String reason) throws IOException {
        Entry e = entries.get(uuid);
        if (e == null || e.state() == ParcelState.SEALED) {
            return false;
        }
        transition(uuid, ParcelState.SEALED, reason);
        pendingOpened.remove(uuid);
        return true;
    }

    private void transition(UUID uuid, ParcelState to, String reason) throws IOException {
        Instant now = Instant.now();
        log.append(Json.obj("t", now.toEpochMilli(), "uuid", uuid.toString(), "state", to.id(), "reason", reason));
        entries.put(uuid, entries.get(uuid).withState(to, now));
    }

    public synchronized Entry get(UUID uuid) {
        return entries.get(uuid);
    }

    public synchronized Collection<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries.values()));
    }

    /** OPENED entries older than {@code age}: candidates for manual cleanup ({@code parcel gc}). Never deletes. */
    public synchronized List<Entry> openedOlderThan(Duration age, Instant now) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (e.state() == ParcelState.OPENED && e.changed().isBefore(now.minus(age))) {
                out.add(e);
            }
        }
        return out;
    }

    public int revertedAtStartup() {
        return revertedAtStartup;
    }

    /** Records that could not be used (corrupt line, torn tail, orphan state change). */
    public int skippedRecords() {
        return skippedRecords;
    }

    @Override
    public synchronized void close() throws IOException {
        log.close();
    }
}
