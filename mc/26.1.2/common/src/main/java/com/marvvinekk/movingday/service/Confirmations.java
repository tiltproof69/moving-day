package com.marvvinekk.movingday.service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class Confirmations {
    public static final String BACKUP_WORD = "i-have-a-backup";
    private static final long TTL_TICKS = 5 * 60 * 20;

    private record Pending(String command, String token, long created) {
    }

    private final Map<String, Pending> byActor = new HashMap<>();

    public String issue(String actor, String command, long now) {
        String token = String.format(Locale.ROOT, "%04x", ThreadLocalRandom.current().nextInt(0x10000));
        byActor.put(actor, new Pending(command, token, now));
        return token;
    }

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

    public boolean hasPending(String actor, String command, long now) {
        Pending p = byActor.get(actor);
        return p != null && now - p.created <= TTL_TICKS && p.command.equals(command);
    }
}
