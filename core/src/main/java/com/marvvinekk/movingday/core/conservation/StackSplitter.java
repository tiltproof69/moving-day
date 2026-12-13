package com.marvvinekk.movingday.core.conservation;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a count into stack sizes of at most {@code min(maxStackSize, 64)} (R2 R9: pre-1.20.5 {@code Count} is a
 * byte, 1.20.5+ codecs accept 1..99, and storage mods can hand out far more than one stack per call).
 */
public final class StackSplitter {
    public static final int HARD_CAP = 64;

    private StackSplitter() {
    }

    public static int cap(int maxStackSize) {
        return Math.max(1, Math.min(maxStackSize, HARD_CAP));
    }

    public static List<Integer> split(long count, int maxStackSize) {
        if (count < 0) {
            throw new IllegalArgumentException("negative count");
        }
        int cap = cap(maxStackSize);
        List<Integer> out = new ArrayList<>();
        long left = count;
        while (left > 0) {
            int n = (int) Math.min(cap, left);
            out.add(n);
            left -= n;
        }
        return out;
    }

    /** Number of slots {@code count} items need. */
    public static long slots(long count, int maxStackSize) {
        int cap = cap(maxStackSize);
        return (count + cap - 1) / cap;
    }
}
