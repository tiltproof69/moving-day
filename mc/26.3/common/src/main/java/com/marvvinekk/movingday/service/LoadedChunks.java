package com.marvvinekk.movingday.service;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Loaded chunk positions per dimension, kept from the loaders' chunk load/unload events. The event handlers only
 * record positions (no world access, R2 R19); jobs re-check {@code isLoaded} before touching a chunk.
 */
public final class LoadedChunks {
    private final Map<ResourceKey<Level>, LongOpenHashSet> loaded = new HashMap<>();
    private final Deque<Pending> autoQueue = new ArrayDeque<>();
    private final LongLinkedOpenHashSet queuedKeys = new LongLinkedOpenHashSet();

    public record Pending(ResourceKey<Level> dimension, long chunk) {
    }

    public synchronized void loaded(ResourceKey<Level> dim, long chunk, boolean enqueueForAuto) {
        loaded.computeIfAbsent(dim, d -> new LongOpenHashSet()).add(chunk);
        if (enqueueForAuto && queuedKeys.add(chunk ^ ((long) dim.identifier().hashCode() << 1))) {
            autoQueue.add(new Pending(dim, chunk));
        }
    }

    public synchronized void unloaded(ResourceKey<Level> dim, long chunk) {
        LongOpenHashSet s = loaded.get(dim);
        if (s != null) {
            s.remove(chunk);
        }
    }

    public synchronized long[] snapshot(ResourceKey<Level> dim) {
        LongOpenHashSet s = loaded.get(dim);
        return s == null ? new long[0] : s.toLongArray();
    }

    public synchronized Pending pollAuto() {
        Pending p = autoQueue.poll();
        if (p != null) {
            queuedKeys.remove(p.chunk() ^ ((long) p.dimension().identifier().hashCode() << 1));
        }
        return p;
    }

    public synchronized boolean hasAuto() {
        return !autoQueue.isEmpty();
    }

    /** Re-queues every loaded chunk (auto mode switched on or the plan changed). */
    public synchronized void enqueueAllLoaded() {
        loaded.forEach((dim, set) -> set.forEach((long c) -> {
            if (queuedKeys.add(c ^ ((long) dim.identifier().hashCode() << 1))) {
                autoQueue.add(new Pending(dim, c));
            }
        }));
    }
}
