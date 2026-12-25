package com.marvvinekk.movingday.core.report;

import com.marvvinekk.movingday.core.json.Json;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record BatchSummary(String batchId, String scope, String actor, Instant started, Instant finished,
                           long itemsPacked, int containers, int crates, int sealed, int leftInPlace, int partial,
                           int itemParcels, int itemSwaps, long lost, boolean conservationOk,
                           List<TopItem> topItems, List<Place> places, long keptInBlocks) {
    public BatchSummary(String batchId, String scope, String actor, Instant started, Instant finished,
                        long itemsPacked, int containers, int crates, int sealed, int leftInPlace, int partial,
                        int itemParcels, int itemSwaps, long lost, boolean conservationOk,
                        List<TopItem> topItems, List<Place> places) {
        this(batchId, scope, actor, started, finished, itemsPacked, containers, crates, sealed, leftInPlace, partial,
                itemParcels, itemSwaps, lost, conservationOk, topItems, places, 0L);
    }

    public record TopItem(String name, long count) {
    }

    public record Place(String kind, String dimension, int x, int y, int z, String block, String note) {
    }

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
