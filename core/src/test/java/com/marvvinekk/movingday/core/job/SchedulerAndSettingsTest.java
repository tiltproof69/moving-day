package com.marvvinekk.movingday.core.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.config.Settings;
import com.marvvinekk.movingday.core.plan.Problem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchedulerAndSettingsTest {
    static final class CountingJob implements JobScheduler.Job {
        final String id;
        int left;
        final List<String> log;
        Boolean cancelled;

        CountingJob(String id, int units, List<String> log) {
            this.id = id;
            this.left = units;
            this.log = log;
        }

        @Override
        public boolean step() {
            log.add(id);
            return --left > 0;
        }

        @Override
        public void finish(boolean c) {
            cancelled = c;
        }

        @Override
        public String id() {
            return id;
        }
    }

    @Test
    void respectsUnitLimitAndRoundRobin() {
        long[] now = {0};
        JobScheduler s = new JobScheduler(() -> now[0], 2_000_000, 3, 18);
        List<String> log = new ArrayList<>();
        CountingJob a = new CountingJob("a", 3, log);
        CountingJob b = new CountingJob("b", 1, log);
        s.submit(a);
        s.submit(b);
        assertSame(JobScheduler.TickResult.RAN, s.tick(20));
        assertEquals(List.of("a", "b", "a"), log);
        assertEquals(Boolean.FALSE, b.cancelled);
        s.tick(20);
        assertEquals(List.of("a", "b", "a", "a"), log);
        assertTrue(s.isIdle());
        assertSame(JobScheduler.TickResult.IDLE, s.tick(20));
    }

    @Test
    void respectsTimeBudgetAndLowTps() {
        long[] now = {0};
        JobScheduler s = new JobScheduler(() -> now[0], 2_000_000, 100, 18);
        List<String> log = new ArrayList<>();
        s.submit(new JobScheduler.Job() {
            @Override
            public boolean step() {
                log.add("x");
                now[0] += 1_000_000; // each unit takes 1 ms
                return true;
            }

            @Override
            public String id() {
                return "slow";
            }
        });
        assertSame(JobScheduler.TickResult.PAUSED_LOW_TPS, s.tick(15));
        assertTrue(log.isEmpty());
        s.tick(20);
        assertEquals(2, log.size(), "2 ms budget, 1 ms units");
        assertTrue(s.cancel("slow"));
        assertFalse(s.cancel("slow"));
    }

    @Test
    void settingsDefaultsAreWrittenAndClamped(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("config/movingday/settings.json");
        Settings.Result created = Settings.loadOrCreate(f);
        assertEquals(Settings.DEFAULTS, created.settings());
        assertTrue(Files.exists(f));
        assertEquals(Settings.DEFAULTS, Settings.loadOrCreate(f).settings(), "written file reads back identically");

        Settings.Result r = Settings.parse("""
                { // comment
                  "playerRadius": 500, "tickBudgetMs": "fast", "parcelInlineLimitBytes": 99999999,
                  "parcelBaseItem": "Not An Id", "minTps": 19.5, "debugLog": true, "mystery": 1,
                }""");
        Settings s = r.settings();
        assertEquals(32, s.playerRadius());
        assertEquals(2, s.tickBudgetMs());
        assertEquals(Settings.MAX_INLINE_LIMIT, s.parcelInlineLimitBytes());
        assertEquals("minecraft:structure_block", s.parcelBaseItem());
        assertEquals(19.5, s.minTps());
        assertTrue(s.debugLog());
        List<String> keys = r.problems().stream().map(Problem::key).toList();
        assertTrue(keys.contains("movingday.plan.problem.out_of_range"));
        assertTrue(keys.contains("movingday.plan.problem.wrong_type"));
        assertTrue(keys.contains("movingday.plan.problem.bad_id"));
        assertTrue(keys.contains("movingday.plan.problem.unknown_key"));

        assertEquals(Settings.DEFAULTS, Settings.parse("{broken").settings());
    }
}
