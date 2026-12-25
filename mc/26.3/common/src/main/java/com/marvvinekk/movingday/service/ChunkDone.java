package com.marvvinekk.movingday.service;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.LongStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class ChunkDone extends SavedData {
    private static final SavedDataType<ChunkDone> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("movingday", "chunks"), ChunkDone::new,
            RecordCodecBuilder.create(i -> i.group(
                    Codec.STRING.optionalFieldOf("plan", "").forGetter(d -> d.planHash),
                    Codec.LONG_STREAM.optionalFieldOf("done", LongStream.empty()).forGetter(d -> LongStream.of(d.done.toLongArray()))
            ).apply(i, ChunkDone::new)),
            null);

    private final LongOpenHashSet done = new LongOpenHashSet();
    private String planHash = "";

    public static ChunkDone of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    private ChunkDone() {
    }

    private ChunkDone(String planHash, LongStream done) {
        this.planHash = planHash;
        done.forEach(this.done::add);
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
