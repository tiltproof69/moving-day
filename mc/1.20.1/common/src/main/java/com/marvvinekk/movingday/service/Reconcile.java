package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.core.journal.Journal;
import com.marvvinekk.movingday.core.journal.Reconciler;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.pack.BlockPacker;
import com.marvvinekk.movingday.pack.Crates;
import com.marvvinekk.movingday.platform.BlockInventory;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Unfinished batches checked against the world (SPEC 4.7, R2 A11). Only loaded chunks are inspected; nothing is
 * changed and nothing is re-executed.
 */
public final class Reconcile {
    private Reconcile() {
    }

    public record BatchResult(String batchId, Map<Reconciler.Status, Integer> counts, List<Reconciler.StepResult> steps) {
    }

    public static List<Journal.Batch> unfinished(ServerState st) throws IOException {
        List<Journal.Batch> out = new ArrayList<>();
        for (Journal.Batch b : Journal.readAll(st.journalDir)) {
            if (!b.finished()) {
                out.add(b);
            }
        }
        return out;
    }

    public static BatchResult check(ServerState st, Journal.Batch batch) {
        st.assertServerThread();
        List<Reconciler.StepResult> steps = Reconciler.reconcile(batch, new Probe(st));
        Map<Reconciler.Status, Integer> counts = new EnumMap<>(Reconciler.Status.class);
        for (Reconciler.StepResult r : steps) {
            counts.merge(r.status(), 1, Integer::sum);
        }
        return new BatchResult(batch.batchId(), counts, steps);
    }

    private static final class Probe implements Reconciler.WorldProbe {
        private final ServerState st;

        Probe(ServerState st) {
            this.st = st;
        }

        private ServerLevel level(String dimension) {
            ResourceLocation rl = ResourceLocation.tryParse(dimension);
            return rl == null ? null : st.server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
        }

        @Override
        public Reconciler.SourceState source(String dimension, List<Integer> p, String blockId, String snapshotHash) {
            ServerLevel level = level(dimension);
            BlockPos pos = new BlockPos(p.get(0), p.get(1), p.get(2));
            if (level == null || !level.isLoaded(pos)) {
                return Reconciler.SourceState.UNLOADED;
            }
            BlockState state = level.getBlockState(pos);
            if (!Leaving.blockId(state).equals(blockId)) {
                return state.isAir() || level.getBlockEntity(pos) instanceof BarrelBlockEntity
                        ? Reconciler.SourceState.GONE : Reconciler.SourceState.CHANGED;
            }
            BlockEntity be = level.getBlockEntity(pos);
            BlockInventory inv = be == null ? null : BlockPacker.resolve(level, pos, state, be);
            String hash = inv == null ? null : Stacks.multiset(inv.contents(), level.registryAccess()).hash();
            return hash != null && hash.equals(snapshotHash) ? Reconciler.SourceState.ORIGINAL
                    : Reconciler.SourceState.CHANGED;
        }

        @Override
        public Boolean cratePresent(String dimension, List<Integer> p) {
            ServerLevel level = level(dimension);
            if (p == null) {
                return false;
            }
            BlockPos pos = new BlockPos(p.get(0), p.get(1), p.get(2));
            if (level == null || !level.isLoaded(pos)) {
                return null;
            }
            return level.getBlockEntity(pos) instanceof BarrelBlockEntity be && Crates.isCrate(be);
        }
    }
}
