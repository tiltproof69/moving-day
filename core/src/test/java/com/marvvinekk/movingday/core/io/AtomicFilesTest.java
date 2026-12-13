package com.marvvinekk.movingday.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtomicFilesTest {
    @TempDir
    Path dir;

    @Test
    void writesAndReplaces() throws Exception {
        Path f = dir.resolve("sub/plan.json");
        AtomicFiles.writeString(f, "one", true);
        assertEquals("one", Files.readString(f));
        assertFalse(Files.exists(dir.resolve("sub/plan.json.bak")));
        AtomicFiles.writeString(f, "two", true);
        assertEquals("two", Files.readString(f));
        assertEquals("one", Files.readString(dir.resolve("sub/plan.json.bak")));
        try (Stream<Path> s = Files.list(dir.resolve("sub"))) {
            assertEquals(2, s.count(), "no temp files left behind");
        }
    }

    @Test
    void crashBeforeRenameLeavesOldContentAndTempIsCleanedUp() throws Exception {
        Path f = dir.resolve("data.bin");
        AtomicFiles.writeString(f, "complete-old", false);
        // Simulate a crash after the temp file was partially written but before the rename.
        Path tmp = dir.resolve("data.bin" + AtomicFiles.TEMP_MARKER + "crash");
        Files.write(tmp, "partial-ne".getBytes(StandardCharsets.UTF_8));
        assertEquals("complete-old", Files.readString(f));
        assertEquals(1, AtomicFiles.cleanupTemps(dir));
        assertFalse(Files.exists(tmp));
        assertTrue(Files.exists(f));
    }

    @Test
    void cleanupOnMissingDirIsNoop() throws Exception {
        assertEquals(0, AtomicFiles.cleanupTemps(dir.resolve("nope")));
    }
}
