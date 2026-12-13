package com.marvvinekk.movingday.core.conservation;

import com.marvvinekk.movingday.core.io.Hashing;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Item multiset: canonical stack key (item id + full data, produced by the Minecraft layer) → total count.
 * Counts are longs so storage blocks holding millions of items cannot overflow.
 */
public final class Multiset {
    private final TreeMap<String, Long> counts = new TreeMap<>();

    public static Multiset of() {
        return new Multiset();
    }

    public Multiset add(String key, long count) {
        if (count < 0) {
            throw new IllegalArgumentException("negative count");
        }
        if (count > 0) {
            counts.merge(key, count, Math::addExact);
        }
        return this;
    }

    public Multiset addAll(Multiset other) {
        other.counts.forEach(this::add);
        return this;
    }

    public long count(String key) {
        return counts.getOrDefault(key, 0L);
    }

    public long total() {
        long t = 0;
        for (long c : counts.values()) {
            t = Math.addExact(t, c);
        }
        return t;
    }

    public boolean isEmpty() {
        return counts.isEmpty();
    }

    public Map<String, Long> asMap() {
        return Collections.unmodifiableMap(counts);
    }

    public Multiset copy() {
        Multiset m = new Multiset();
        m.counts.putAll(counts);
        return m;
    }

    /** {@code this - other} for keys where this has more (never negative). */
    public Multiset minusPositive(Multiset other) {
        Multiset out = new Multiset();
        counts.forEach((k, c) -> {
            long d = c - other.count(k);
            if (d > 0) {
                out.add(k, d);
            }
        });
        return out;
    }

    /** Order-independent SHA-256 of the contents (journal hashes S, E, R). */
    public String hash() {
        StringBuilder sb = new StringBuilder();
        counts.forEach((k, c) -> sb.append(k).append('\u0000').append(c).append('\n'));
        return Hashing.sha256(sb.toString());
    }

    /** Keys sorted by count, largest first (report "top items"). */
    public List<Map.Entry<String, Long>> top(int n) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return list.subList(0, Math.min(n, list.size()));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Multiset && ((Multiset) o).counts.equals(counts);
    }

    @Override
    public int hashCode() {
        return counts.hashCode();
    }

    @Override
    public String toString() {
        return counts.toString();
    }
}
