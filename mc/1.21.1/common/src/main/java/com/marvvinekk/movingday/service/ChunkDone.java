package com.marvvinekk.movingday.service;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Auto mode's per-dimension set of finished chunks (R2 A19), reset when the plan changes. Losing it only causes
 * an idempotent re-scan. File: {@code <dimension>/data/movingday_chunks.dat}.
 */
public final class ChunkDone extends SavedData {
    private static final String NAME = "movingday_chunks";

    private final LongOpenHashSet done = new LongOpenHashSet();
    private String planHash = "";

    public static ChunkDone of(ServerLevel level) {
        // null DataFixTypes is handled by NeoForge and Fabric API (R2 A20)
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ChunkDone::new, ChunkDone::load, null), NAME);
    }

    private static ChunkDone load(CompoundTag tag, HolderLookup.Provider registries) {
        ChunkDone d = new ChunkDone();
        d.planHash = tag.getString("plan");
        for (long l : tag.getLongArray("done")) {
            d.done.add(l);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("plan", planHash);
        tag.putLongArray("done", done.toLongArray());
        return tag;
    }

    /** True if the chunk was finished under this plan. Resets the set if the plan changed. */
    public boolean isDone(long chunk, String currentPlanHash) {
        if (!planHash.equals(currentPlanHash)) {
            planHash = currentPlanHash;
            done.clear();
            setDirty();
            return false;
        }
        return done.contains(chunk);
    }

    public void markDone(long chunk) {
        if (done.add(chunk)) {
            setDirty();
        }
    }
}
