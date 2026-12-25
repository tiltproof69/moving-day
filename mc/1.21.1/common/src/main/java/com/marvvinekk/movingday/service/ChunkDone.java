package com.marvvinekk.movingday.service;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class ChunkDone extends SavedData {
    private static final String NAME = "movingday_chunks";

    private final LongOpenHashSet done = new LongOpenHashSet();
    private String planHash = "";

    public static ChunkDone of(ServerLevel level) {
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
