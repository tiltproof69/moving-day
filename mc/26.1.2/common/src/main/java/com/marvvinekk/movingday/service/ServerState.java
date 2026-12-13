package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.config.Settings;
import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.job.JobScheduler;
import com.marvvinekk.movingday.core.parcel.ParcelLedger;
import com.marvvinekk.movingday.core.parcel.PayloadStore;
import com.marvvinekk.movingday.core.plan.Problem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/**
 * Everything Moving Day keeps for one running server. Created when the server starts, closed when it stops.
 * World data lives in {@code <world>/movingday/}, configuration in {@code config/movingday/}.
 */
public final class ServerState implements AutoCloseable {
    private static ServerState current;

    public final MinecraftServer server;
    public final Path dataDir;
    public final Path configDir;
    public final Path journalDir;
    public final Path reportsDir;
    public final PlanService plans;
    public final ParcelLedger ledger;
    public final PayloadStore store;
    public final JobScheduler scheduler;
    public final LoadedChunks loadedChunks = new LoadedChunks();
    public final Confirmations confirmations = new Confirmations();
    public final Warnings warnings = new Warnings();
    private Settings settings;
    private List<Problem> settingsProblems = List.of();
    private final Set<UUID> savedOnce = new HashSet<>();
    private final List<Delayed> delayed = new ArrayList<>();
    private long ticks;

    private record Delayed(long at, Runnable task) {
    }

    private ServerState(MinecraftServer server) throws IOException {
        this.server = server;
        this.dataDir = server.getWorldPath(LevelResource.ROOT).resolve("movingday").normalize();
        this.configDir = MovingDay.platform().configDir().resolve("movingday");
        this.journalDir = dataDir.resolve("journal");
        this.reportsDir = dataDir.resolve("reports");
        reloadSettings();
        Path parcels = dataDir.resolve("parcels");
        AtomicFiles.cleanupTemps(parcels);
        this.store = new PayloadStore(parcels);
        this.ledger = ParcelLedger.open(parcels.resolve("ledger.jsonl"));
        if (ledger.revertedAtStartup() > 0) {
            MovingDay.LOG.warn("Moving Day: {} parcel(s) were being opened when the server stopped; they are sealed again "
                    + "(the world did not save the unpack)", ledger.revertedAtStartup());
        }
        if (ledger.skippedRecords() > 0) {
            MovingDay.LOG.warn("Moving Day: skipped {} unreadable parcel ledger line(s)", ledger.skippedRecords());
        }
        this.scheduler = new JobScheduler(System::nanoTime, settings.tickBudgetMs() * 1_000_000L,
                settings.maxBlocksPerTick(), settings.minTps());
        this.plans = new PlanService(server, configDir);
    }

    /** Called when the server is starting (before spawn chunks load). */
    public static ServerState start(MinecraftServer server) {
        if (current != null) {
            current.close();
        }
        try {
            current = new ServerState(server);
        } catch (IOException e) {
            throw new UncheckedIOException("Moving Day cannot open its data folder", e);
        }
        return current;
    }

    public static ServerState get() {
        if (current == null) {
            throw new IllegalStateException("Moving Day: no server running");
        }
        return current;
    }

    @Nullable
    public static ServerState maybe() {
        return current;
    }

    public static void stop() {
        if (current != null) {
            current.close();
            current = null;
        }
    }

    public Settings settings() {
        return settings;
    }

    public List<Problem> settingsProblems() {
        return settingsProblems;
    }

    public void reloadSettings() throws IOException {
        Settings.Result r = Settings.loadOrCreate(configDir.resolve("settings.json"));
        settings = r.settings();
        settingsProblems = r.problems();
        for (Problem p : settingsProblems) {
            MovingDay.LOG.warn("Moving Day settings: {} {} {}", p.path(), p.key(), p.args());
        }
        if (scheduler != null) {
            scheduler.configure(settings.tickBudgetMs() * 1_000_000L, settings.maxBlocksPerTick(), settings.minTps());
        }
    }

    public void assertServerThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Moving Day world access off the server thread");
        }
    }

    public long ticks() {
        return ticks;
    }

    /** Runs {@code task} on the server thread after {@code delayTicks}. */
    public void later(int delayTicks, Runnable task) {
        delayed.add(new Delayed(ticks + delayTicks, task));
    }

    /** Current TPS, capped at the tick-rate target. */
    public double tps() {
        long nanos = server.getAverageTickTimeNanos();
        double target = server.tickRateManager().tickrate();
        if (nanos <= 0) {
            return target;
        }
        return Math.min(target, 1_000_000_000.0 / nanos);
    }

    public void tick() {
        ticks++;
        if (!delayed.isEmpty()) {
            List<Delayed> due = new ArrayList<>();
            for (Iterator<Delayed> it = delayed.iterator(); it.hasNext(); ) {
                Delayed d = it.next();
                if (d.at <= ticks) {
                    due.add(d);
                    it.remove();
                }
            }
            for (Delayed d : due) {
                try {
                    d.task.run();
                } catch (RuntimeException e) {
                    MovingDay.LOG.error("Moving Day: delayed task failed", e);
                }
            }
        }
        if (!scheduler.isIdle()) {
            try {
                scheduler.tick(tps());
            } catch (RuntimeException e) {
                MovingDay.LOG.error("Moving Day: job failed and was stopped", e);
            }
        }
    }

    /**
     * World saved (R2 A2: phase 2 of unpack). Autosaves hand chunks to an asynchronous writer, so a parcel opened
     * before save N is confirmed at save N+1; a final flushing save on shutdown confirms everything.
     */
    public void onWorldSaved(boolean flushed) {
        try {
            if (flushed) {
                ledger.confirmAfterSave();
                savedOnce.clear();
            } else {
                ledger.confirm(new ArrayList<>(savedOnce));
                savedOnce.clear();
                savedOnce.addAll(ledger.pending());
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot update the parcel ledger", e);
        }
    }

    /** Saves everything to shrink the crash window after a batch (R2 A11). */
    public void saveWorld() {
        assertServerThread();
        server.saveEverything(true, false, false);
    }

    @Override
    public void close() {
        scheduler.cancelAll();
        plans.close();
        try {
            ledger.close();
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot close the parcel ledger", e);
        }
    }
}
