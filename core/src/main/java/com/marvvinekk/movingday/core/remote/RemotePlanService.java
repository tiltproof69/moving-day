package com.marvvinekk.movingday.core.remote;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Runs {@link RemotePlanFetcher} on one background daemon thread: once at start, then every {@code refreshHours}.
 * Results are handed to {@code onResult}, which must move them to the server thread itself (no world access here).
 */
public final class RemotePlanService implements AutoCloseable {
    private final ScheduledExecutorService executor;

    public RemotePlanService(RemotePlanFetcher fetcher, String url, int refreshHours,
                             Consumer<RemotePlanFetcher.Outcome> onResult) {
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "MovingDay-RemotePlan");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            RemotePlanFetcher.Outcome outcome;
            try {
                outcome = fetcher.fetch(url);
            } catch (RuntimeException e) {
                outcome = fetcher.readCache(url, "unexpected error: " + e);
            }
            onResult.accept(outcome);
        }, 0, Math.max(1, refreshHours), TimeUnit.HOURS);
    }

    /** Fetch now (e.g. {@code /movingday plan reload}). */
    public void refreshNow(RemotePlanFetcher fetcher, String url, Consumer<RemotePlanFetcher.Outcome> onResult) {
        executor.execute(() -> onResult.accept(fetcher.fetch(url)));
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
