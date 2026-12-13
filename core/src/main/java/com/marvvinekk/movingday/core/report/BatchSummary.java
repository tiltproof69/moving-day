package com.marvvinekk.movingday.core.report;

import com.marvvinekk.movingday.core.json.Json;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Outcome of one batch, built from per-block results. {@code lost} must always be 0 (conservation guarantees it);
 * it is carried explicitly so the card can never claim "0 items lost" unless that was checked.
 *
 * @param itemsPacked     items moved into crates
 * @param containers      source blocks packed (contents moved)
 * @param crates          Moving Crates placed
 * @param sealed          blocks kept whole in a block parcel (no extraction)
 * @param leftInPlace     blocks not touched because a check failed or they drop on removal
 * @param partial         blocks partially packed and left in place (IItemHandler re-insert remainder)
 * @param itemParcels     leaving item stacks wrapped into parcels
 * @param itemSwaps       leaving item stacks swapped for their replacement
 * @param conservationOk  every block passed {@code S == E + R}
 * @param topItems        (display name, count), largest first
 * @param places          notable positions: crates, sealed, left in place
 * @param keptInBlocks    items a packed block would not release: they stay inside its block parcel (conservation
 *                        counted them), so the card says so instead of only "0 items lost"
 */
public record BatchSummary(String batchId, String scope, String actor, Instant started, Instant finished,
                           long itemsPacked, int containers, int crates, int sealed, int leftInPlace, int partial,
                           int itemParcels, int itemSwaps, long lost, boolean conservationOk,
                           List<TopItem> topItems, List<Place> places, long keptInBlocks) {
    /** Without {@code keptInBlocks} (0): summaries saved by older builds, and tests. */
    public BatchSummary(String batchId, String scope, String actor, Instant started, Instant finished,
                        long itemsPacked, int containers, int crates, int sealed, int leftInPlace, int partial,
                        int itemParcels, int itemSwaps, long lost, boolean conservationOk,
                        List<TopItem> topItems, List<Place> places) {
        this(batchId, scope, actor, started, finished, itemsPacked, containers, crates, sealed, leftInPlace, partial,
                itemParcels, itemSwaps, lost, conservationOk, topItems, places, 0L);
    }

    public record TopItem(String name, long count) {
    }

    /** {@code kind}: crate, sealed, left, partial. {@code dimension} like {@code minecraft:overworld}. */
    public record Place(String kind, String dimension, int x, int y, int z, String block, String note) {
    }

    /** "0 items lost" may only be printed when this is true (SPEC principle 7). */
    public boolean clean() {
        return conservationOk && lost == 0 && sealed == 0 && leftInPlace == 0 && partial == 0;
    }

    public Map<String, Object> toJson() {
        List<Object> top = new ArrayList<>();
        for (TopItem t : topItems) {
            top.add(Json.obj("name", t.name(), "count", t.count()));
        }
        List<Object> pl = new ArrayList<>();
        for (Place p : places) {
            pl.add(Json.obj("kind", p.kind(), "dim", p.dimension(), "pos", List.of((long) p.x(), (long) p.y(), (long) p.z()),
                    "block", p.block(), "note", p.note()));
        }
        return Json.obj("batch", batchId, "scope", scope, "actor", actor,
                "started", started == null ? null : started.toString(),
                "finished", finished == null ? null : finished.toString(),
                "itemsPacked", itemsPacked, "containers", (long) containers, "crates", (long) crates,
                "sealed", (long) sealed, "leftInPlace", (long) leftInPlace, "partial", (long) partial,
                "itemParcels", (long) itemParcels, "itemSwaps", (long) itemSwaps, "lost", lost,
                "conservationOk", conservationOk, "top", top, "places", pl, "keptInBlocks", keptInBlocks);
    }

    @SuppressWarnings("unchecked")
    public static BatchSummary fromJson(Map<String, Object> o) {
        List<TopItem> top = new ArrayList<>();
        if (o.get("top") instanceof List) {
            for (Object t : (List<Object>) o.get("top")) {
                if (t instanceof Map) {
                    Map<String, Object> m = (Map<String, Object>) t;
                    top.add(new TopItem(String.valueOf(m.get("name")), num(m.get("count"))));
                }
            }
        }
        List<Place> places = new ArrayList<>();
        if (o.get("places") instanceof List) {
            for (Object p : (List<Object>) o.get("places")) {
                if (p instanceof Map) {
                    Map<String, Object> m = (Map<String, Object>) p;
                    List<Object> pos = m.get("pos") instanceof List ? (List<Object>) m.get("pos") : List.of(0L, 0L, 0L);
                    places.add(new Place(str(m.get("kind")), str(m.get("dim")), (int) num(pos.get(0)),
                            (int) num(pos.get(1)), (int) num(pos.get(2)), str(m.get("block")), str(m.get("note"))));
                }
            }
        }
        return new BatchSummary(str(o.get("batch")), str(o.get("scope")), str(o.get("actor")),
                instant(o.get("started")), instant(o.get("finished")), num(o.get("itemsPacked")),
                (int) num(o.get("containers")), (int) num(o.get("crates")), (int) num(o.get("sealed")),
                (int) num(o.get("leftInPlace")), (int) num(o.get("partial")), (int) num(o.get("itemParcels")),
                (int) num(o.get("itemSwaps")), num(o.get("lost")), Boolean.TRUE.equals(o.get("conservationOk")),
                top, places, num(o.get("keptInBlocks")));
    }

    private static long num(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0L;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Instant instant(Object o) {
        try {
            return o instanceof String ? Instant.parse((String) o) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
