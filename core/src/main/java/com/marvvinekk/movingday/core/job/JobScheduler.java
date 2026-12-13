package com.marvvinekk.movingday.core.job;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Throttled job queue (SPEC 4.5 "Throttling"), called once per server tick on the server thread. Work units of the
 * active jobs run round-robin until {@code tickBudgetNanos} or {@code maxUnitsPerTick} is used up. While TPS is
 * below {@code minTps} nothing runs. Zero cost when no job is queued.
 */
public final class JobScheduler {
    /** A unit of work is typically one block. */
    public interface Job {
        /** Runs one unit. Returns false when the job has nothing left to do. */
        boolean step();

        /** Called once when the job finished or was cancelled. */
        default void finish(boolean cancelled) {
        }

        String id();
    }

    public enum TickResult {
        IDLE, PAUSED_LOW_TPS, RAN
    }

    private final Deque<Job> jobs = new ArrayDeque<>();
    private final LongSupplier nanoClock;
    private long tickBudgetNanos;
    private int maxUnitsPerTick;
    private double minTps;

    public JobScheduler(LongSupplier nanoClock, long tickBudgetNanos, int maxUnitsPerTick, double minTps) {
        this.nanoClock = nanoClock;
        configure(tickBudgetNanos, maxUnitsPerTick, minTps);
    }

    public void configure(long budgetNanos, int maxUnits, double tps) {
        this.tickBudgetNanos = Math.max(100_000L, budgetNanos);
        this.maxUnitsPerTick = Math.max(1, maxUnits);
        this.minTps = tps;
    }

    public void submit(Job job) {
        jobs.addLast(job);
    }

    public boolean isIdle() {
        return jobs.isEmpty();
    }

    public List<Job> jobs() {
        return new ArrayList<>(jobs);
    }

    /** Cancels a job by id. Returns true if it was queued. */
    public boolean cancel(String id) {
        for (Job j : jobs) {
            if (j.id().equals(id)) {
                jobs.remove(j);
                j.finish(true);
                return true;
            }
        }
        return false;
    }

    public void cancelAll() {
        while (!jobs.isEmpty()) {
            jobs.pollFirst().finish(true);
        }
    }

    public TickResult tick(double currentTps) {
        if (jobs.isEmpty()) {
            return TickResult.IDLE;
        }
        if (currentTps < minTps) {
            return TickResult.PAUSED_LOW_TPS;
        }
        long start = nanoClock.getAsLong();
        int units = 0;
        while (!jobs.isEmpty() && units < maxUnitsPerTick && nanoClock.getAsLong() - start < tickBudgetNanos) {
            Job job = jobs.pollFirst();
            boolean more;
            try {
                more = job.step();
            } catch (RuntimeException e) {
                job.finish(true);
                throw e;
            }
            units++;
            if (more) {
                jobs.addLast(job);
            } else {
                job.finish(false);
            }
        }
        return TickResult.RAN;
    }
}
