package com.marvvinekk.movingday.core.parcel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParcelLedgerTest {
    @TempDir
    Path dir;

    Path ledgerFile() {
        return dir.resolve("parcels/ledger.jsonl");
    }

    @Test
    void fullLifecycle() throws Exception {
        UUID u = UUID.randomUUID();
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            l.seal(u, "es:iron_chest", 3, "b1", "abc", false);
            assertSame(ParcelLedger.OpenCheck.OK, l.canOpen(u));
            assertTrue(l.beginOpen(u));
            assertFalse(l.beginOpen(u), "second open while OPENING refused");
            assertSame(ParcelLedger.OpenCheck.ALREADY_OPENING, l.canOpen(u));
            assertEquals(1, l.confirmAfterSave());
            assertSame(ParcelLedger.OpenCheck.ALREADY_OPENED, l.canOpen(u));
            assertSame(ParcelLedger.OpenCheck.UNKNOWN, l.canOpen(UUID.randomUUID()));
            assertThrows(IllegalStateException.class, () -> l.seal(u, "x:y", 1, null, null, false));
        }
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            assertSame(ParcelState.OPENED, l.get(u).state(), "state survives restart");
            assertEquals("es:iron_chest", l.get(u).itemId());
            assertEquals(3, l.get(u).count());
            assertTrue(l.reseal(u, "op override"));
            assertSame(ParcelLedger.OpenCheck.OK, l.canOpen(u));
        }
    }

    @Test
    void crashWhileOpeningRevertsToSealedOnStartup() throws Exception {
        UUID u = UUID.randomUUID();
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            l.seal(u, "es:chest", 1, "b", null, false);
            l.beginOpen(u);
            // crash: no world save, no confirm
        }
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            assertEquals(1, l.revertedAtStartup());
            assertSame(ParcelState.SEALED, l.get(u).state());
            assertTrue(l.beginOpen(u), "can be opened again because the world never saved the unpack");
        }
    }

    @Test
    void abortReturnsToSealed() throws Exception {
        UUID u = UUID.randomUUID();
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            l.seal(u, "es:chest", 1, "b", null, false);
            l.beginOpen(u);
            l.abortOpen(u, "decode failed");
            assertSame(ParcelState.SEALED, l.get(u).state());
            assertEquals(0, l.confirmAfterSave());
        }
    }

    @Test
    void tornAndCorruptRecordsAreSkippedSafely() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            l.seal(a, "es:a", 1, "b", null, false);
            l.seal(b, "es:b", 1, "b", null, false);
            l.beginOpen(b);
            l.confirmAfterSave();
        }
        // Truncate the last record in half: the OPENED for b is torn.
        long size = Files.size(ledgerFile());
        try (FileChannel ch = FileChannel.open(ledgerFile(), StandardOpenOption.WRITE)) {
            ch.truncate(size - 20);
        }
        Files.writeString(ledgerFile(), Files.readString(ledgerFile()), StandardCharsets.UTF_8);
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            assertEquals(1, l.skippedRecords());
            assertSame(ParcelState.SEALED, l.get(a).state());
            // b's last durable state was OPENING → reverted to SEALED; never silently OPENED.
            assertSame(ParcelState.SEALED, l.get(b).state());
            UUID c = UUID.randomUUID();
            l.seal(c, "es:c", 1, "b", null, false);
        }
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            assertEquals(3, l.entries().size(), "records after the torn line are readable");
        }
    }

    @Test
    void orphanStateChangesAreIgnored() throws Exception {
        Files.createDirectories(ledgerFile().getParent());
        Files.writeString(ledgerFile(), "{\"uuid\":\"" + UUID.randomUUID() + "\",\"state\":\"opened\"}\n"
                + "{\"uuid\":\"not-a-uuid\",\"state\":\"sealed\",\"id\":\"a:b\"}\n");
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            assertTrue(l.entries().isEmpty());
            assertEquals(2, l.skippedRecords());
        }
    }

    @Test
    void gcListsOnlyOldOpened() throws Exception {
        try (ParcelLedger l = ParcelLedger.open(ledgerFile())) {
            UUID u = UUID.randomUUID();
            l.seal(u, "a:b", 1, null, null, false);
            l.beginOpen(u);
            l.confirmAfterSave();
            l.seal(UUID.randomUUID(), "a:c", 1, null, null, false);
            assertEquals(0, l.openedOlderThan(Duration.ofDays(30), Instant.now()).size());
            assertEquals(1, l.openedOlderThan(Duration.ofDays(30), Instant.now().plus(Duration.ofDays(31))).size());
        }
    }

    @Test
    void payloadStoreRoundTripAndCorruption() throws Exception {
        PayloadStore store = new PayloadStore(dir.resolve("parcels"));
        UUID u = UUID.randomUUID();
        byte[] data = "payload-bytes".getBytes(StandardCharsets.UTF_8);
        String sha = store.write(u, data);
        assertEquals(sha, store.write(u, data), "idempotent for identical content");
        assertThrows(java.io.IOException.class, () -> store.write(u, new byte[] {1}));
        assertArrayEquals(data, store.read(u, sha));

        Files.write(store.fileFor(u), "tampered".getBytes(StandardCharsets.UTF_8));
        assertThrows(PayloadStore.PayloadException.class, () -> store.read(u, sha));
        assertThrows(PayloadStore.PayloadException.class, () -> store.read(UUID.randomUUID(), null));
    }

    @Test
    void interruptedPayloadWriteLeavesNoPayloadAndIsCleanedUp() throws Exception {
        PayloadStore store = new PayloadStore(dir.resolve("parcels"));
        UUID u = UUID.randomUUID();
        Files.createDirectories(store.dir());
        Files.write(store.dir().resolve(u + ".nbt" + AtomicFiles.TEMP_MARKER + "x"), new byte[] {1, 2});
        assertFalse(store.exists(u));
        assertEquals(1, store.cleanup());
    }
}
