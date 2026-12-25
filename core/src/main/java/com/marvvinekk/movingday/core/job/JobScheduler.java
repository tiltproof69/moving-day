package com.marvvinekk.movingday.core.job;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.LongSupplier;

public final class JobScheduler {
    public interface Job {
        boolean step();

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
