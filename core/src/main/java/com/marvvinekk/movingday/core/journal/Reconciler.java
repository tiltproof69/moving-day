package com.marvvinekk.movingday.core.journal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Compares an unfinished batch with the world (R2 A11). It only <em>classifies</em>; it never changes the world.
 * Steps in chunks that are not loaded stay {@link Status#PENDING} and are checked again when the chunk loads.
 */
public final class Reconciler {
    public enum Status {
        /** The source block is still there with its original contents: the step did not reach the disk. */
        NOT_APPLIED,
        /** The source block is gone and every crate is present: the step reached the disk. */
        APPLIED,
        /** Chunk not loaded; check later. */
        PENDING,
        /** Anything else. Reported to ops; nothing is changed automatically. */
        NEEDS_REVIEW,
        /** The step itself did not change the world (skipped, left in place, rolled back). */
        NO_CHANGE
    }

    public enum SourceState {
        UNLOADED, ORIGINAL, CHANGED, GONE
    }

    /** World access, implemented by the Minecraft layer on the server thread. */
    public interface WorldProbe {
        /**
         * State of the source position. ORIGINAL if the block is the journaled block and its handler contents
         * hash to {@code snapshotHash}.
         */
        SourceState source(String dimension, List<Integer> pos, String blockId, String snapshotHash);

        /** True if a Moving Crate is present at {@code pos}; null if its chunk is not loaded. */
        Boolean cratePresent(String dimension, List<Integer> pos);
    }

    public record StepResult(Map<String, Object> record, Status status) {
    }

    private Reconciler() {
    }

    /** Results that changed the world and therefore need checking. */
    static boolean changedWorld(Object result) {
        return "packed".equals(result) || "sealed".equals(result);
    }

    @SuppressWarnings("unchecked")
    public static List<StepResult> reconcile(Journal.Batch batch, WorldProbe probe) {
        List<StepResult> out = new ArrayList<>();
        for (Map<String, Object> rec : batch.blocks()) {
            if (!changedWorld(rec.get("result"))) {
                out.add(new StepResult(rec, Status.NO_CHANGE));
                continue;
            }
            String dim = String.valueOf(rec.get("dim"));
            List<Integer> pos = ints(rec.get("pos"));
            if (pos == null) {
                out.add(new StepResult(rec, Status.NEEDS_REVIEW));
                continue;
            }
            SourceState src = probe.source(dim, pos, String.valueOf(rec.get("block")), (String) rec.get("S"));
            if (src == SourceState.UNLOADED) {
                out.add(new StepResult(rec, Status.PENDING));
                continue;
            }
            if (src == SourceState.ORIGINAL) {
                out.add(new StepResult(rec, Status.NOT_APPLIED));
                continue;
            }
            boolean allCrates = true;
            boolean unknown = false;
            Object crates = rec.get("crates");
            if (crates instanceof List) {
                for (Object c : (List<Object>) crates) {
                    Boolean present = probe.cratePresent(dim, ints(c));
                    if (present == null) {
                        unknown = true;
                    } else if (!present) {
                        allCrates = false;
                    }
                }
            }
            if (unknown) {
                out.add(new StepResult(rec, Status.PENDING));
            } else if (src == SourceState.GONE && allCrates) {
                out.add(new StepResult(rec, Status.APPLIED));
            } else {
                out.add(new StepResult(rec, Status.NEEDS_REVIEW));
            }
        }
        return out;
    }

    private static List<Integer> ints(Object o) {
        if (!(o instanceof List)) {
            return null;
        }
        List<Integer> out = new ArrayList<>();
        for (Object e : (List<?>) o) {
            if (!(e instanceof Long)) {
                return null;
            }
            out.add(((Long) e).intValue());
        }
        return out.size() == 3 ? out : null;
    }
}
