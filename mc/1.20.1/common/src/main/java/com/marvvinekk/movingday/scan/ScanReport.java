package com.marvvinekk.movingday.scan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

public final class ScanReport {
    public static final int MAX_EXAMPLES = 5;
    public static final int MAX_CANNOT = 200;

    public static final class Line {
        public final String match;
        public final String removedIn;
        public long items;
        public int packBlocks;
        public int sealBlocks;
        public int warnBlocks;
        public long itemsInBlocks;
        public int entities;
        public final List<Where> examples = new ArrayList<>();

        Line(String match, String removedIn) {
            this.match = match;
            this.removedIn = removedIn;
        }

        void example(String dim, BlockPos pos) {
            if (examples.size() < MAX_EXAMPLES) {
                examples.add(new Where(dim, pos.immutable()));
            }
        }
    }

    public record Where(String dimension, BlockPos pos) {
    }

    public record Cannot(String kind, String what, String dimension, BlockPos pos) {
    }

    public final Map<String, Line> lines = new LinkedHashMap<>();
    public final List<Cannot> cannot = new ArrayList<>();
    public int cannotTotal;
    public int parcels;
    public int swaps;
    public int containersWithItems;
    public int blocksPack;
    public int blocksSeal;
    public int chunks;
    public int chunksSkipped;

    public Line line(String match, String removedIn) {
        return lines.computeIfAbsent(match, m -> new Line(m, removedIn));
    }

    public void cannot(String kind, String what, String dim, BlockPos pos) {
        cannotTotal++;
        if (cannot.size() < MAX_CANNOT) {
            cannot.add(new Cannot(kind, what, dim, pos == null ? null : pos.immutable()));
        }
    }

    public boolean isEmpty() {
        return lines.isEmpty() && cannot.isEmpty() && parcels == 0 && swaps == 0;
    }

    public boolean hasWork() {
        return blocksPack + blocksSeal + parcels + swaps > 0;
    }
}
