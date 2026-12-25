package com.marvvinekk.movingday.core.conservation;

import java.util.ArrayList;
import java.util.List;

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

    public static long slots(long count, int maxStackSize) {
        int cap = cap(maxStackSize);
        return (count + cap - 1) / cap;
    }
}
