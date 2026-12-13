package com.marvvinekk.movingday.core.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlanReaderTest {
    /** The example from SPEC 4.1, comments included. */
    static final String SPEC_EXAMPLE = """
            {
              "$schema": "https://raw.githubusercontent.com/tiltproof69/moving-day/main/schema/plan.schema.json",
              "formatVersion": 1,
              "pack": { "name": "My Pack", "version": "5.3" },
              "notice": "Optional one-line message shown with the leaving-soon card.",
              "remote": { "url": "https://raw.githubusercontent.com/me/mypack/main/movingday.json", "refreshHours": 6 },
              // comments are tolerated
              "leaving": [
                { "match": "mod:expandedstorage", "removedIn": "6.0",
                  "reason": "Replaced by Sophisticated Storage",
                  "blocks": "pack", "items": "parcel",
                  "message": "Expanded Storage leaves in 6.0. Pack your chests now." },
                { "match": "item:oldmetals:copper_ingot", "removedIn": "6.0",
                  "replacement": "minecraft:copper_ingot", "items": "swap" },
                { "match": "tag:c:storage_blocks/tin", "removedIn": "6.0", "blocks": "warn" }
              ],
              "auto": { "packInventoriesOnJoin": false, "packBlocksOnChunkLoad": false },
              "reminders": { "onLogin": true, "cooldownMinutes": 60 }
            }
            """;

    static List<String> keys(PlanReader.Result r) {
        return r.problems().stream().map(Problem::key).toList();
    }

    @Test
    void readsSpecExample() {
        PlanReader.Result r = PlanReader.read(SPEC_EXAMPLE, LeavingEntry.LOCAL);
        assertTrue(r.problems().isEmpty(), () -> r.problems().toString());
        Plan p = r.plan();
        assertEquals("My Pack", p.pack().name());
        assertEquals("5.3", p.pack().version());
        assertEquals(6, p.remote().refreshHours());
        assertEquals(3, p.leaving().size());
        LeavingEntry es = p.leaving().get(0);
        assertEquals(new Match(Match.Kind.MOD, "expandedstorage"), es.match());
        assertSame(BlockAction.PACK, es.blocks());
        assertSame(ItemAction.PARCEL, es.items());
        assertEquals(LeavingEntry.LOCAL, es.source());
        assertSame(ItemAction.SWAP, p.leaving().get(1).items());
        assertEquals("minecraft:copper_ingot", p.leaving().get(1).replacement());
        assertEquals(Match.Kind.TAG, p.leaving().get(2).match().kind());
        assertNull(p.leaving().get(2).items());
        assertTrue(p.reminders().onLogin());
    }

    @Test
    void emptyObjectIsAValidEmptyPlan() {
        PlanReader.Result r = PlanReader.read("{}", LeavingEntry.LOCAL);
        assertFalse(r.hasErrors());
        assertTrue(r.plan().leaving().isEmpty());
        assertEquals(Plan.Reminders.DEFAULT, r.plan().reminders());
    }

    @Test
    void syntaxErrorGivesEmptyPlanAndOneError() {
        PlanReader.Result r = PlanReader.read("{\"leaving\": [", LeavingEntry.LOCAL);
        assertTrue(r.hasErrors());
        assertEquals(List.of("movingday.plan.problem.json_syntax"), keys(r));
        assertSame(Plan.EMPTY, r.plan());
    }

    @Test
    void badEntriesAreDroppedGoodOnesKept() {
        String text = """
                {"leaving": [
                  {"match": "mod:Bad Mod"},
                  {"removedIn": "1"},
                  "not an object",
                  {"match": "item:ok:thing", "items": "explode"},
                  {"match": "block:ok:block", "blocks": "seal", "removedIn": "6 .0"},
                  {"match": "mod:fine", "surprise": 1}
                ]}
                """;
        PlanReader.Result r = PlanReader.read(text, LeavingEntry.LOCAL);
        List<String> k = keys(r);
        assertTrue(k.contains("movingday.plan.problem.bad_match"));
        assertTrue(k.contains("movingday.plan.problem.missing"));
        assertTrue(k.contains("movingday.plan.problem.wrong_type"));
        assertTrue(k.contains("movingday.plan.problem.bad_enum"));
        assertTrue(k.contains("movingday.plan.problem.bad_version"));
        assertTrue(k.contains("movingday.plan.problem.unknown_key"));
        assertEquals(3, r.plan().leaving().size());
        assertNull(r.plan().leaving().get(0).items(), "invalid enum falls back to the default");
    }

    @Test
    void swapWithoutReplacementFallsBackToParcel() {
        PlanReader.Result r = PlanReader.read("{\"leaving\":[{\"match\":\"item:a:b\",\"items\":\"swap\"}]}",
                LeavingEntry.LOCAL);
        assertTrue(keys(r).contains("movingday.plan.problem.swap_without_replacement"));
        assertSame(ItemAction.PARCEL, r.plan().leaving().get(0).items());
    }

    @Test
    void remoteMustBeHttps() {
        for (String url : new String[] {"http://example.com/p.json", "ftp://x/y", "https://user:pw@host/x", "nope"}) {
            PlanReader.Result r = PlanReader.read("{\"remote\":{\"url\":\"" + url + "\"}}", LeavingEntry.LOCAL);
            assertTrue(keys(r).contains("movingday.plan.problem.not_https"), url);
            assertNull(r.plan().remote(), url);
        }
        PlanReader.Result ok = PlanReader.read("{\"remote\":{\"url\":\"https://example.com/p.json\"}}", LeavingEntry.LOCAL);
        assertNotNull(ok.plan().remote());
        assertEquals(Plan.Remote.DEFAULT_REFRESH_HOURS, ok.plan().remote().refreshHours());
    }

    @Test
    void newerFormatIsAnError() {
        PlanReader.Result r = PlanReader.read("{\"formatVersion\": 2}", LeavingEntry.LOCAL);
        assertTrue(keys(r).contains("movingday.plan.problem.format_newer"));
    }

    @Test
    void outOfRangeNumbersAreReportedAndDefaulted() {
        PlanReader.Result r = PlanReader.read("{\"reminders\":{\"cooldownMinutes\":0},\"remote\":{\"url\":\"https://a.b/c\",\"refreshHours\":999}}",
                LeavingEntry.LOCAL);
        assertEquals(2, keys(r).stream().filter("movingday.plan.problem.out_of_range"::equals).count());
        assertEquals(60, r.plan().reminders().cooldownMinutes());
        assertEquals(6, r.plan().remote().refreshHours());
    }

    @Test
    void tagWithHashIsNormalised() {
        PlanReader.Result r = PlanReader.read("{\"leaving\":[{\"match\":\"tag:#c:ingots/tin\"}]}", LeavingEntry.LOCAL);
        assertEquals("tag:c:ingots/tin", r.plan().leaving().get(0).match().toString());
    }

    @Test
    void writerRoundTripsAndKeepsBackup(@TempDir Path dir) throws Exception {
        Plan p = PlanReader.read(SPEC_EXAMPLE, LeavingEntry.LOCAL).plan();
        Path f = dir.resolve("plan.json");
        PlanWriter.write(f, p);
        PlanReader.Result back = PlanReader.read(Files.readString(f), LeavingEntry.LOCAL);
        assertTrue(back.problems().isEmpty(), () -> back.problems().toString());
        assertEquals(p, back.plan());
        PlanWriter.write(f, Plan.EMPTY);
        assertTrue(Files.exists(dir.resolve("plan.json.bak")));
        assertEquals(p, PlanReader.read(Files.readString(dir.resolve("plan.json.bak")), LeavingEntry.LOCAL).plan());
    }

    @Test
    void writerSkipsRemoteEntries() {
        Plan remote = PlanReader.read("{\"leaving\":[{\"match\":\"mod:r\"}]}", LeavingEntry.REMOTE).plan();
        Plan merged = PlanMerger.merge(Plan.EMPTY, remote);
        assertEquals(1, merged.leaving().size());
        Plan back = PlanReader.read(PlanWriter.toText(merged), LeavingEntry.LOCAL).plan();
        assertTrue(back.leaving().isEmpty());
    }

    @Test
    void templateIsValid() {
        PlanReader.Result r = PlanReader.read(PlanWriter.template(), LeavingEntry.LOCAL);
        assertTrue(r.problems().isEmpty(), () -> r.problems().toString());
    }
}
