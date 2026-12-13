package com.marvvinekk.movingday.platform;

import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * One block's item interface, as resolved for packing (SPEC 4.5 step 0). Implementations: NeoForge
 * {@code IItemHandler}, Fabric {@code Storage<ItemVariant>} with transactions, vanilla {@code Container}.
 * All methods run on the server thread.
 */
public interface BlockInventory {
    /** The handler object; two blocks returning the same instance share storage (multiblock / network). */
    Object identity();

    /** Copies of every non-empty stack the interface exposes (counts may exceed 64 for storage blocks). */
    List<ItemStack> contents();

    /** Starts an extraction. Exactly one session is open at a time. */
    Session open();

    interface Session extends AutoCloseable {
        /** Extracts everything extractable and returns what came out (counts may exceed a stack). */
        List<ItemStack> extractAll();

        /** What the interface still exposes inside this session. */
        List<ItemStack> contents();

        void commit();

        /**
         * Undoes the extraction. Transactions roll back exactly and return an empty list; re-insertion based
         * implementations return whatever could not be put back (the caller must keep it, never discard it).
         */
        List<ItemStack> rollback();

        /** True if {@link #rollback()} is exact (transactions, vanilla containers). */
        boolean exactRollback();

        /** Rolls back if neither committed nor rolled back. */
        @Override
        void close();
    }
}
