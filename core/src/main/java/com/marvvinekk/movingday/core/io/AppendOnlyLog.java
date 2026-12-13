package com.marvvinekk.movingday.core.io;

import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.json.JsonException;
import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Append-only JSON-lines file. Every {@link #append} is written and flushed with {@code FileChannel.force(true)}
 * before it returns, so a record that was acknowledged survives a crash or power loss.
 *
 * <p>A crash can leave a torn last line (no trailing newline). Readers ignore it; the writer terminates it with a
 * newline before appending, so the next record is never glued to the torn bytes.
 */
public final class AppendOnlyLog implements Closeable {
    private final Path file;
    private final FileChannel channel;

    private AppendOnlyLog(Path file, FileChannel channel) {
        this.file = file;
        this.channel = channel;
    }

    public static AppendOnlyLog open(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        FileChannel ch = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.READ);
        try {
            long size = ch.size();
            if (size > 0) {
                ByteBuffer last = ByteBuffer.allocate(1);
                ch.read(last, size - 1);
                if (last.get(0) != '\n') {
                    // Torn record from a crash: close it off so it stays a single unparseable line.
                    ch.write(ByteBuffer.wrap(new byte[] {'\n'}), size);
                    ch.force(true);
                }
            }
            ch.position(ch.size());
        } catch (IOException e) {
            ch.close();
            throw e;
        }
        return new AppendOnlyLog(file, ch);
    }

    public Path file() {
        return file;
    }

    /** Appends one record (serialized as a single JSON line) and forces it to disk. */
    public synchronized void append(Map<String, Object> record) throws IOException {
        String line = Json.write(record);
        if (line.indexOf('\n') >= 0) {
            throw new IllegalStateException("record serialized with a newline");
        }
        ByteBuffer buf = ByteBuffer.wrap((line + "\n").getBytes(StandardCharsets.UTF_8));
        while (buf.hasRemaining()) {
            channel.write(buf);
        }
        channel.force(true);
    }

    @Override
    public synchronized void close() throws IOException {
        channel.close();
    }

    /** Result of reading a log: the valid records plus counts of what had to be skipped. */
    public static final class ReadResult {
        public final List<Map<String, Object>> records;
        /** Lines that were complete but not valid JSON objects (corruption). */
        public final int corruptLines;
        /** 1 if the file ended with an unterminated record (crash during append), else 0. */
        public final int tornTail;

        ReadResult(List<Map<String, Object>> records, int corruptLines, int tornTail) {
            this.records = Collections.unmodifiableList(records);
            this.corruptLines = corruptLines;
            this.tornTail = tornTail;
        }
    }

    @SuppressWarnings("unchecked")
    public static ReadResult read(Path file) throws IOException {
        if (!Files.exists(file)) {
            return new ReadResult(new ArrayList<>(), 0, 0);
        }
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        List<Map<String, Object>> records = new ArrayList<>();
        int corrupt = 0;
        int torn = 0;
        int start = 0;
        while (start < text.length()) {
            int nl = text.indexOf('\n', start);
            if (nl < 0) {
                torn = text.substring(start).isBlank() ? 0 : 1;
                break;
            }
            String line = text.substring(start, nl).trim();
            start = nl + 1;
            if (line.isEmpty()) {
                continue;
            }
            try {
                Object v = Json.parse(line);
                if (v instanceof Map) {
                    records.add((Map<String, Object>) v);
                } else {
                    corrupt++;
                }
            } catch (JsonException e) {
                corrupt++;
            }
        }
        return new ReadResult(records, corrupt, torn);
    }
}
