package com.marvvinekk.movingday.core.conservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.pack.CratePlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ConservationTest {
    @Test
    void exactMoveIsOk() {
        Multiset s = Multiset.of().add("stone", 640).add("diamond{named}", 3);
        Multiset e = Multiset.of().add("stone", 600).add("diamond{named}", 3);
        Multiset r = Multiset.of().add("stone", 40);
        assertTrue(Conservation.check(s, e, r).ok());
    }

    @Test
    void lossAndDuplicationAreBothCaught() {
        Multiset s = Multiset.of().add("stone", 64);
        Conservation.Result lost = Conservation.check(s, Multiset.of().add("stone", 63), Multiset.of());
        assertFalse(lost.ok());
        assertEquals(1, lost.missing().count("stone"));

        Conservation.Result dup = Conservation.check(s, Multiset.of().add("stone", 64), Multiset.of().add("stone", 1));
        assertFalse(dup.ok());
        assertEquals(1, dup.extra().count("stone"));

        // Same total, different data: an NBT change is not conservation.
        Conservation.Result changed = Conservation.check(Multiset.of().add("sword{dmg:0}", 1),
                Multiset.of().add("sword{dmg:5}", 1), Multiset.of());
        assertFalse(changed.ok());
    }

    @Test
    void hashIsOrderIndependentAndContentSensitive() {
        Multiset a = Multiset.of().add("a", 1).add("b", 2);
        Multiset b = Multiset.of().add("b", 2).add("a", 1);
        assertEquals(a.hash(), b.hash());
        assertEquals(a, b);
        assertNotEquals(a.hash(), Multiset.of().add("a", 2).add("b", 1).hash());
        assertThrows(IllegalArgumentException.class, () -> a.add("x", -1));
        assertEquals(3, a.total());
        assertEquals("b", a.top(1).get(0).getKey());
    }

    @Test
    void stackSplittingNeverExceeds64() {
        assertEquals(List.of(64, 64, 2), StackSplitter.split(130, 64));
        assertEquals(List.of(16, 4), StackSplitter.split(20, 16));
        assertEquals(List.of(1, 1), StackSplitter.split(2, 1));
        assertEquals(List.of(64, 36), StackSplitter.split(100, 99), "1.20.5+ max 99 is capped at 64");
        assertEquals(List.of(64, 64), StackSplitter.split(128, 4096), "storage mods with huge stacks");
        assertTrue(StackSplitter.split(0, 64).isEmpty());
        assertEquals(3, StackSplitter.slots(130, 64));
    }

    @Test
    void randomizedSplitPreservesCounts() {
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            long count = rnd.nextInt(100_000);
            int max = 1 + rnd.nextInt(200);
            List<Integer> parts = StackSplitter.split(count, max);
            assertEquals(count, parts.stream().mapToLong(Integer::longValue).sum());
            assertTrue(parts.stream().allMatch(p -> p >= 1 && p <= Math.min(max, 64)));
        }
    }

    @Test
    void cratePlannerReservesSlipSlotAndRespectsBudget() {
        // 26 stacks fit in the first crate next to the slip.
        assertEquals(1, CratePlanner.crateCount(List.of(new CratePlanner.ItemGroup("stone", 26 * 64, 64, 50)), List.of()));
        assertEquals(2, CratePlanner.crateCount(List.of(new CratePlanner.ItemGroup("stone", 27 * 64, 64, 50)), List.of()));
        List<CratePlanner.Crate> crates = CratePlanner.plan(List.of(), List.of());
        assertEquals(1, crates.size(), "an empty container still gets one crate for the slip");
        assertTrue(crates.get(0).hasSlip());

        // Heavy NBT: 3 stacks of 600 KiB need 3 crates despite free slots.
        List<Integer> heavy = new ArrayList<>(List.of(600 * 1024, 600 * 1024, 600 * 1024));
        List<CratePlanner.Crate> h = CratePlanner.plan(List.of(), heavy);
        assertEquals(3, h.size());
        assertTrue(h.stream().allMatch(c -> c.bytes() <= CratePlanner.CRATE_BYTE_BUDGET));

        long placed = 0;
        for (CratePlanner.Crate c : CratePlanner.plan(List.of(new CratePlanner.ItemGroup("a", 10_000, 16, 10),
                new CratePlanner.ItemGroup("b", 3, 1, 10)), List.of(100))) {
            assertTrue(c.stacks().size() <= (c.hasSlip() ? 26 : 27));
            for (int[] st : c.stacks()) {
                placed += st[1];
            }
        }
        assertEquals(10_000 + 3 + 1, placed);
    }
}
