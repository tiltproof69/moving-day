package com.marvvinekk.movingday.core.pack;

import com.marvvinekk.movingday.core.conservation.StackSplitter;
import java.util.ArrayList;
import java.util.List;

public final class CratePlanner {
    public static final int BARREL_SLOTS = 27;
    public static final long CRATE_BYTE_BUDGET = 1024L * 1024L;

    public record ItemGroup(String key, long count, int maxStackSize, int bytesPerStack) {
    }

    public record Crate(List<int[]> stacks, long bytes, boolean hasSlip) {
    }

    private CratePlanner() {
    }

    public static List<Crate> plan(List<ItemGroup> groups, List<Integer> extraStacks) {
        List<Crate> crates = new ArrayList<>();
        List<int[]> current = new ArrayList<>();
        long bytes = 0;
        int free = BARREL_SLOTS - 1;
        boolean first = true;

        List<int[]> all = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++) {
            ItemGroup group = groups.get(g);
            for (int n : StackSplitter.split(group.count(), group.maxStackSize())) {
                all.add(new int[] {g, n});
                sizes.add(group.bytesPerStack());
            }
        }
        for (int i = 0; i < extraStacks.size(); i++) {
            all.add(new int[] {-1 - i, 1});
            sizes.add(extraStacks.get(i));
        }

        for (int i = 0; i < all.size(); i++) {
            int size = Math.max(1, sizes.get(i));
            if (free == 0 || (bytes + size > CRATE_BYTE_BUDGET && !current.isEmpty())) {
                crates.add(new Crate(current, bytes, first));
                first = false;
                current = new ArrayList<>();
                bytes = 0;
                free = BARREL_SLOTS;
            }
            current.add(all.get(i));
            bytes += size;
            free--;
        }
        crates.add(new Crate(current, bytes, first));
        return crates;
    }

    public static int crateCount(List<ItemGroup> groups, List<Integer> extraStacks) {
        return plan(groups, extraStacks).size();
    }
}
