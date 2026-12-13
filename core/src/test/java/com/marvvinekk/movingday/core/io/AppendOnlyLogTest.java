package com.marvvinekk.movingday.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.marvvinekk.movingday.core.json.Json;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppendOnlyLogTest {
    @TempDir
    Path dir;

    @Test
    void appendsAndReadsBack() throws Exception {
        Path f = dir.resolve("a/log.jsonl");
        try (AppendOnlyLog log = AppendOnlyLog.open(f)) {
            log.append(Json.obj("n", 1L));
            log.append(Json.obj("n", 2L, "s", "x\ny"));
        }
        try (AppendOnlyLog log = AppendOnlyLog.open(f)) {
            log.append(Json.obj("n", 3L));
        }
        AppendOnlyLog.ReadResult r = AppendOnlyLog.read(f);
        assertEquals(3, r.records.size());
        assertEquals("x\ny", r.records.get(1).get("s"));
        assertEquals(0, r.corruptLines);
        assertEquals(0, r.tornTail);
    }

    @Test
    void tornTailIsIgnoredAndNextAppendStartsOnNewLine() throws Exception {
        Path f = dir.resolve("log.jsonl");
        try (AppendOnlyLog log = AppendOnlyLog.open(f)) {
            log.append(Json.obj("n", 1L));
        }
        // Crash in the middle of writing record 2.
        Files.write(f, "{\"n\":2,\"pay".getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        AppendOnlyLog.ReadResult torn = AppendOnlyLog.read(f);
        assertEquals(1, torn.records.size());
        assertEquals(1, torn.tornTail);

        try (AppendOnlyLog log = AppendOnlyLog.open(f)) {
            log.append(Json.obj("n", 3L));
        }
        AppendOnlyLog.ReadResult after = AppendOnlyLog.read(f);
        assertEquals(2, after.records.size());
        assertEquals(3L, after.records.get(1).get("n"));
        assertEquals(1, after.corruptLines, "the torn record is now a closed, unparseable line");
        assertEquals(0, after.tornTail);
    }

    @Test
    void corruptLinesAreCountedNotFatal() throws Exception {
        Path f = dir.resolve("log.jsonl");
        Files.writeString(f, "{\"n\":1}\nGARBAGE\n[1,2]\n\n{\"n\":2}\n");
        AppendOnlyLog.ReadResult r = AppendOnlyLog.read(f);
        assertEquals(2, r.records.size());
        assertEquals(2, r.corruptLines);
    }

    @Test
    void missingFileReadsEmpty() throws Exception {
        assertEquals(0, AppendOnlyLog.read(dir.resolve("none.jsonl")).records.size());
    }
}
