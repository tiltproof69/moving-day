package com.marvvinekk.movingday.scan;

import com.marvvinekk.movingday.core.job.JobScheduler;
import com.marvvinekk.movingday.service.ServerState;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/** {@code scan loaded} and the dry-run of {@code pack loaded}: a throttled, read-only job over loaded chunks. */
public final class ScanJob implements JobScheduler.Job {
    private record ChunkTask(ResourceKey<Level> dim, long chunk) {
    }

    private final ServerState st;
    private final String id;
    private final Scanner scanner;
    private final Deque<ChunkTask> chunks = new ArrayDeque<>();
    private final Consumer<ScanReport> done;
    private boolean entitiesDone;

    public ScanJob(ServerState st, String id, Consumer<ScanReport> done) {
        this.st = st;
        this.id = id;
        this.scanner = new Scanner(st, st.server.registryAccess());
        this.done = done;
        for (ServerLevel l : st.server.getAllLevels()) {
            for (long c : st.loadedChunks.snapshot(l.dimension())) {
                chunks.add(new ChunkTask(l.dimension(), c));
            }
        }
    }

    @Override
    public boolean step() {
        if (!entitiesDone) {
            entitiesDone = true;
            for (ServerLevel l : st.server.getAllLevels()) {
                java.util.List<net.minecraft.world.entity.Entity> list = new java.util.ArrayList<>();
                l.getAllEntities().forEach(list::add);
                scanner.scanEntities(list);
            }
            return true;
        }
        ChunkTask t = chunks.poll();
        if (t == null) {
            return false;
        }
        ServerLevel level = st.server.getLevel(t.dim());
        LevelChunk chunk = level == null ? null
                : level.getChunkSource().getChunkNow(ChunkPos.getX(t.chunk()), ChunkPos.getZ(t.chunk()));
        if (chunk == null) {
            scanner.report.chunksSkipped++;
            return true;
        }
        scanner.scanChunk(level, chunk, p -> true);
        return true;
    }

    @Override
    public void finish(boolean cancelled) {
        if (!cancelled) {
            done.accept(scanner.report);
        }
    }

    @Override
    public String id() {
        return id;
    }
}
