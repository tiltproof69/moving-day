package com.marvvinekk.movingday.core.parcel;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.io.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

public final class PayloadStore {
    private final Path dir;

    public PayloadStore(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    public Path fileFor(UUID uuid) {
        return dir.resolve(uuid + ".nbt");
    }

    public String write(UUID uuid, byte[] payload) throws IOException {
        String sha = Hashing.sha256(payload);
        Path f = fileFor(uuid);
        if (Files.exists(f)) {
            String existing = Hashing.sha256(Files.readAllBytes(f));
            if (existing.equals(sha)) {
                return sha;
            }
            throw new IOException("payload " + uuid + " already exists with different content");
        }
        AtomicFiles.write(f, payload, false);
        return sha;
    }

    public boolean exists(UUID uuid) {
        return Files.isRegularFile(fileFor(uuid));
    }

    public static final class PayloadException extends IOException {
        private static final long serialVersionUID = 1L;

        public PayloadException(String message) {
            super(message);
        }
    }

    public byte[] read(UUID uuid, String expectedSha256) throws IOException {
        byte[] data;
        try {
            data = Files.readAllBytes(fileFor(uuid));
        } catch (NoSuchFileException e) {
            throw new PayloadException("payload file missing: " + fileFor(uuid).getFileName());
        }
        if (expectedSha256 != null && !Hashing.sha256(data).equals(expectedSha256)) {
            throw new PayloadException("payload file corrupt (hash mismatch): " + fileFor(uuid).getFileName());
        }
        return data;
    }

    public int cleanup() throws IOException {
        return AtomicFiles.cleanupTemps(dir);
    }
}
