package com.marvvinekk.movingday.core.io;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/**
 * Crash-safe whole-file writes: write a temp file in the same folder → {@code force(true)} → atomic rename.
 * After a crash the target holds either the complete old content or the complete new content, never a mix.
 */
public final class AtomicFiles {
    /** Marker in temp file names; {@link #cleanupTemps} removes leftovers after a crash. */
    public static final String TEMP_MARKER = ".mdtmp-";

    private AtomicFiles() {
    }

    public static void writeString(Path target, String content, boolean keepBackup) throws IOException {
        write(target, content.getBytes(StandardCharsets.UTF_8), keepBackup);
    }

    /**
     * Replaces {@code target} atomically. With {@code keepBackup} the previous content (if any) is first copied,
     * also atomically, to {@code <target>.bak}.
     */
    public static void write(Path target, byte[] data, boolean keepBackup) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        if (keepBackup && Files.exists(target)) {
            Path bak = target.resolveSibling(target.getFileName() + ".bak");
            writeDurably(bak, Files.readAllBytes(target));
        }
        writeDurably(target, data);
    }

    private static void writeDurably(Path target, byte[] data) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        Path tmp = dir.resolve(target.getFileName() + TEMP_MARKER + UUID.randomUUID());
        try {
            try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer buf = ByteBuffer.wrap(data);
                while (buf.hasRemaining()) {
                    ch.write(buf);
                }
                ch.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            fsyncDirectory(dir);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Makes the rename itself durable where the OS allows it (POSIX). Silently skipped on Windows. */
    static void fsyncDirectory(Path dir) {
        try (FileChannel ch = FileChannel.open(dir, StandardOpenOption.READ)) {
            ch.force(true);
        } catch (IOException | UnsupportedOperationException ignored) {
            // Windows cannot open directories as channels; NTFS rename is journaled.
        }
    }

    /** Deletes temp files left by a crash in {@code dir}. Returns how many were removed. */
    public static int cleanupTemps(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        int removed = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            for (Path p : files) {
                if (p.getFileName().toString().contains(TEMP_MARKER) && Files.deleteIfExists(p)) {
                    removed++;
                }
            }
        }
        return removed;
    }
}
