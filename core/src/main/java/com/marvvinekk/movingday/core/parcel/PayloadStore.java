package com.marvvinekk.movingday.core.parcel;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.io.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Parcel payloads on disk: {@code <world>/movingday/parcels/<uuid>.nbt} (SPEC 4.6). Payloads bigger than the
 * inline limit live only here; inline payloads get a copy here too ("parcel insurance" for {@code parcel recover}).
 * Files are written temp → fsync → atomic rename <em>before</em> the parcel item is created, and never deleted
 * automatically. The bytes are opaque to core (serialized NBT produced by the Minecraft layer).
 */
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

    /** Writes durably and returns the SHA-256 of the bytes. Refuses to overwrite different existing content. */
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

    /** Thrown when a payload is missing or does not match its recorded hash. */
    public static final class PayloadException extends IOException {
        private static final long serialVersionUID = 1L;

        public PayloadException(String message) {
            super(message);
        }
    }

    /**
     * Reads a payload and checks it against {@code expectedSha256} (if not null).
     *
     * @throws PayloadException if missing or corrupt
     */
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

    /** Removes temp files from interrupted writes. */
    public int cleanup() throws IOException {
        return AtomicFiles.cleanupTemps(dir);
    }
}
