package com.marvvinekk.movingday.service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Dry-run → confirm tokens (SPEC 4.5). A pack command first shows the pre-report and a token; the same command
 * with {@code confirm <token>} runs it. Tokens expire after five minutes and are bound to the command text.
 */
public final class Confirmations {
    public static final String BACKUP_WORD = "i-have-a-backup";
    private static final long TTL_TICKS = 5 * 60 * 20;

    private record Pending(String command, String token, long created) {
    }

    private final Map<String, Pending> byActor = new HashMap<>();

    /** Issues a token for {@code actor} (player UUID or "console") and {@code command} (e.g. "pack here 6"). */
    public String issue(String actor, String command, long now) {
        String token = String.format(Locale.ROOT, "%04x", ThreadLocalRandom.current().nextInt(0x10000));
        byActor.put(actor, new Pending(command, token, now));
        return token;
    }

    /**
     * Consumes the confirmation if it matches the last dry-run of that command. Big operations
     * ({@code needsBackupWord}) must be confirmed by typing {@link #BACKUP_WORD} instead of the token.
     */
    public boolean consume(String actor, String command, String token, boolean needsBackupWord, long now) {
        Pending p = byActor.get(actor);
        if (p == null || now - p.created > TTL_TICKS || !p.command.equals(command)) {
            return false;
        }
        if (!(needsBackupWord ? BACKUP_WORD : p.token).equals(token)) {
            return false;
        }
        byActor.remove(actor);
        return true;
    }

    /** True if the actor has a fresh dry-run of that command (used by the backup-word confirmation). */
    public boolean hasPending(String actor, String command, long now) {
        Pending p = byActor.get(actor);
        return p != null && now - p.created <= TTL_TICKS && p.command.equals(command);
    }
}
