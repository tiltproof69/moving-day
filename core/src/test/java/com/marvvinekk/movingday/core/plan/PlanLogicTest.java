package com.marvvinekk.movingday.core.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Merge, edits, index (specificity), validator, versions. */
class PlanLogicTest {
    static Plan read(String json, String source) {
        PlanReader.Result r = PlanReader.read(json, source);
        assertTrue(!r.hasErrors(), () -> r.problems().toString());
        return r.plan();
    }

    @Test
    void mergeLocalWinsAndRemoteCannotEnableAuto() {
        Plan local = read("{\"leaving\":[{\"match\":\"mod:a\",\"items\":\"keep\"}]}", LeavingEntry.LOCAL);
        Plan remote = read("{\"notice\":\"hi\",\"leaving\":[{\"match\":\"mod:a\",\"items\":\"parcel\"},{\"match\":\"mod:b\"}],"
                + "\"auto\":{\"packInventoriesOnJoin\":true},\"remote\":{\"url\":\"https://evil.example/x\"}}", LeavingEntry.REMOTE);
        Plan m = PlanMerger.merge(local, remote);
        assertEquals(2, m.leaving().size());
        assertSame(ItemAction.KEEP, m.leaving().get(0).items());
        assertEquals(LeavingEntry.LOCAL, m.leaving().get(0).source());
        assertEquals(LeavingEntry.REMOTE, m.leaving().get(1).source());
        assertEquals("hi", m.notice());
        assertEquals(Plan.Auto.DEFAULT, m.auto());
        assertNull(m.remote());
        assertSame(local, PlanMerger.merge(local, null));
    }

    @Test
    void addAndRemoveMod() {
        Plan p = PlanEdits.addMod(Plan.EMPTY, "expandedstorage", "6.0");
        assertEquals("mod:expandedstorage", p.leaving().get(0).match().toString());
        Plan again = PlanEdits.addMod(p, "expandedstorage", "7.0");
        assertEquals(1, again.leaving().size());
        assertEquals("7.0", again.leaving().get(0).removedIn());
        assertNull(PlanEdits.addMod(p, "Bad Id", null));
        assertNull(PlanEdits.addMod(p, "ok", "bad version!"));
        assertTrue(PlanEdits.remove(again, "mod:expandedstorage").leaving().isEmpty());
        assertNull(PlanEdits.remove(again, "mod:other"));
    }

    @Test
    void indexPrefersMostSpecific() {
        Plan p = read("""
                {"leaving":[
                  {"match":"mod:es","items":"parcel"},
                  {"match":"tag:c:chests","items":"keep"},
                  {"match":"item:es:iron_chest","items":"warn"},
                  {"match":"block:es:gold_chest","blocks":"seal"}
                ]}""", LeavingEntry.LOCAL);
        PlanIndex idx = new PlanIndex(p);
        assertSame(ItemAction.WARN, idx.forItem("es:iron_chest", t -> true).items());
        assertSame(ItemAction.KEEP, idx.forItem("es:wood_chest", t -> t.equals("c:chests")).items());
        assertSame(ItemAction.PARCEL, idx.forItem("es:wood_chest", t -> false).items());
        assertSame(BlockAction.SEAL, idx.forBlock("es:gold_chest", t -> false).blocks());
        assertEquals("block:es:gold_chest", idx.forItem("es:gold_chest", null).match().toString(),
                "a block entry also covers its item");
        assertNull(idx.forItem("minecraft:stone", t -> false));
        assertNull(idx.forBlock("other:block", t -> false));
        assertEquals("mod:es", idx.forNamespace("es").match().toString());
    }

    static final class View implements PlanValidator.RuntimeView {
        final Set<String> mods;
        final Set<String> ids;

        View(Set<String> mods, Set<String> ids) {
            this.mods = mods;
            this.ids = ids;
        }

        @Override
        public boolean isModLoaded(String namespace) {
            return mods.contains(namespace);
        }

        @Override
        public boolean itemExists(String id) {
            return ids.contains(id);
        }

        @Override
        public boolean blockExists(String id) {
            return ids.contains(id);
        }

        @Override
        public boolean tagExists(String id) {
            return ids.contains("#" + id);
        }
    }

    @Test
    void validatorFindsRuntimeProblemsAndFallsBack() {
        Plan p = read("""
                {"pack":{"version":"6.0"},"leaving":[
                  {"match":"mod:es","removedIn":"6.0"},
                  {"match":"mod:es"},
                  {"match":"mod:ghost"},
                  {"match":"item:es:ingot","items":"swap","replacement":"minecraft:nope"},
                  {"match":"item:es:nugget","items":"swap","replacement":"es:other"},
                  {"match":"item:es:dust","items":"swap","replacement":"minecraft:copper_ingot"},
                  {"match":"tag:c:missing"},
                  {"match":"block:es:missing"}
                ]}""", LeavingEntry.LOCAL);
        View view = new View(Set.of("es", "minecraft"),
                Set.of("es:ingot", "es:nugget", "es:dust", "es:other", "minecraft:copper_ingot"));
        PlanValidator.Result r = PlanValidator.validate(p, view);
        List<String> k = r.problems().stream().map(Problem::key).toList();
        assertTrue(k.contains("movingday.plan.problem.already_removed"));
        assertTrue(k.contains("movingday.plan.problem.duplicate_match"));
        assertTrue(k.contains("movingday.plan.problem.unknown_mod"));
        assertTrue(k.contains("movingday.plan.problem.replacement_unknown"));
        assertTrue(k.contains("movingday.plan.problem.replacement_leaving"));
        assertTrue(k.contains("movingday.plan.problem.unknown_tag"));
        assertTrue(k.contains("movingday.plan.problem.unknown_block"));
        assertTrue(r.hasErrors());
        // duplicate dropped; invalid swaps became parcel; the valid swap stays.
        List<LeavingEntry> eff = r.effectivePlan().leaving();
        assertEquals(7, eff.size());
        assertSame(ItemAction.PARCEL, eff.get(2).items());
        assertSame(ItemAction.PARCEL, eff.get(3).items());
        assertSame(ItemAction.SWAP, eff.get(4).items());
    }

    @Test
    void versionsCompareNaturally() {
        assertTrue(Versions.compare("5.3", "6.0") < 0);
        assertTrue(Versions.compare("6.10", "6.9") > 0);
        assertEquals(0, Versions.compare("6", "6.0"));
        assertTrue(Versions.compare("6.0-beta", "6.0") < 0);
        assertTrue(Versions.compare("6.0-beta.2", "6.0-beta.10") < 0);
        assertEquals(0, Versions.compare("1.0.0", "1.0.0+build.7"));
        assertTrue(Versions.compare("6.0-rc1", "6.0-beta") > 0);
        assertTrue(Versions.isValid("5.3.1-rc1"));
        assertTrue(!Versions.isValid("") && !Versions.isValid("-1") && !Versions.isValid("a b"));
    }

    @Test
    void defaultsMatchSpec() {
        LeavingEntry e = new LeavingEntry(Match.parse("mod:x"), null, null, null, null, null, null, LeavingEntry.LOCAL);
        assertSame(BlockAction.PACK, e.effectiveBlocks(true));
        assertSame(BlockAction.WARN, e.effectiveBlocks(false));
        assertSame(ItemAction.PARCEL, e.effectiveItems());
    }
}
