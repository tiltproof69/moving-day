package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.io.Hashing;
import com.marvvinekk.movingday.core.job.JobScheduler;
import com.marvvinekk.movingday.core.plan.PlanWriter;
import com.marvvinekk.movingday.core.report.BatchSummary;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.report.Reports;
import com.marvvinekk.movingday.scan.Scanner;
import com.marvvinekk.movingday.service.ChunkDone;
import com.marvvinekk.movingday.service.LoadedChunks;
import com.marvvinekk.movingday.service.ServerState;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Throttled pack job (SPEC 4.5 "Throttling"): one work unit = one chunk listed or one block packed. Chunks that
 * are not loaded any more are skipped (never force-loaded); the world is saved every 256 blocks and at the end.
 */
public final class PackJob implements JobScheduler.Job {
    public enum Kind {
        HERE, LOADED, AUTO
    }

    private record ChunkTask(ResourceKey<Level> dim, long chunk) {
    }

    private final ServerState st;
    private final Batch batch;
    private final Kind kind;
    private final Predicate<BlockPos> inArea;
    private final Deque<ChunkTask> chunks = new ArrayDeque<>();
    private final Deque<BlockPos> positions = new ArrayDeque<>();
    private final Map<BlockState, Boolean> plainCache = new IdentityHashMap<>();
    private ServerLevel level;
    private ChunkTask currentChunk;
    private int sinceSave;
    private int chunksSkipped;
    private long lastProgress;
    private final String planHash;

    private PackJob(ServerState st, Batch batch, Kind kind, Predicate<BlockPos> inArea) {
        this.st = st;
        this.batch = batch;
        this.kind = kind;
        this.inArea = inArea;
        this.planHash = Hashing.sha256(PlanWriter.toText(st.plans.effective()));
    }

    /** {@code pack here}: chunks overlapping the cube of {@code radius} around {@code center}. */
    public static PackJob here(ServerState st, Batch batch, ServerLevel level, BlockPos center, int radius) {
        PackJob job = new PackJob(st, batch, Kind.HERE, p -> Math.abs(p.getX() - center.getX()) <= radius
                && Math.abs(p.getY() - center.getY()) <= radius && Math.abs(p.getZ() - center.getZ()) <= radius);
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                job.chunks.add(new ChunkTask(level.dimension(), ChunkPos.asLong(cx, cz)));
            }
        }
        return job;
    }

    /** {@code pack loaded}: every chunk loaded right now, in every dimension. */
    public static PackJob loaded(ServerState st, Batch batch) {
        PackJob job = new PackJob(st, batch, Kind.LOADED, p -> true);
        for (ServerLevel l : st.server.getAllLevels()) {
            for (long c : st.loadedChunks.snapshot(l.dimension())) {
                job.chunks.add(new ChunkTask(l.dimension(), c));
            }
        }
        return job;
    }

    /** Auto mode: chunks queued by chunk-load events. */
    public static PackJob auto(ServerState st, Batch batch) {
        return new PackJob(st, batch, Kind.AUTO, p -> true);
    }

    @Override
    public String id() {
        return batch.id;
    }

    public Batch batch() {
        return batch;
    }

    public Kind kind() {
        return kind;
    }

    public int chunksLeft() {
        return chunks.size();
    }

    @Override
    public boolean step() {
        if (!positions.isEmpty()) {
            BlockPos pos = positions.poll();
            if (level.isLoaded(pos)) {
                BlockPacker.pack(batch, level, pos);
            } else {
                chunksSkipped++;
                positions.clear();
            }
            if (++sinceSave >= 256) {
                sinceSave = 0;
                st.saveWorld();
            }
            if (positions.isEmpty()) {
                chunkFinished();
            }
            progress();
            return true;
        }
        ChunkTask next = nextChunk();
        if (next == null) {
            return false;
        }
        level = st.server.getLevel(next.dim());
        LevelChunk chunk = level == null ? null
                : level.getChunkSource().getChunkNow(ChunkPos.getX(next.chunk()), ChunkPos.getZ(next.chunk()));
        if (chunk == null) {
            chunksSkipped++;
            return true;
        }
        if (kind == Kind.AUTO && ChunkDone.of(level).isDone(next.chunk(), planHash)) {
            return true;
        }
        currentChunk = next;
        Scanner.candidates(st, chunk, inArea, true, plainCache, positions::add);
        if (positions.isEmpty()) {
            chunkFinished();
        }
        return true;
    }

    private ChunkTask nextChunk() {
        if (kind == Kind.AUTO) {
            LoadedChunks.Pending p = st.loadedChunks.pollAuto();
            return p == null ? null : new ChunkTask(p.dimension(), p.chunk());
        }
        return chunks.poll();
    }

    private void chunkFinished() {
        if (kind == Kind.AUTO && currentChunk != null && level != null) {
            ChunkDone.of(level).markDone(currentChunk.chunk());
        }
        currentChunk = null;
    }

    private void progress() {
        if (batch.player == null || st.ticks() - lastProgress < 40) {
            return;
        }
        lastProgress = st.ticks();
        if (!batch.player.hasDisconnected()) {
            batch.player.displayClientMessage(Texts.tr(batch.t, "movingday.pack.progress", (long) batch.blocksDone(),
                    (long) chunks.size()), true);
        }
    }

    @Override
    public void finish(boolean cancelled) {
        BatchSummary summary = batch.finish();
        try {
            st.saveWorld();
        } catch (RuntimeException e) {
            MovingDay.LOG.error("Moving Day: save after batch {} failed", batch.id, e);
        }
        if (chunksSkipped > 0) {
            MovingDay.LOG.info("Moving Day: batch {} skipped {} unloaded chunk(s)", batch.id, chunksSkipped);
        }
        boolean quiet = kind == Kind.AUTO && summary.crates() == 0 && summary.itemParcels() + summary.itemSwaps() == 0;
        if (!quiet) {
            Reports.announce(st, summary, batch.player, cancelled);
        }
    }
}
