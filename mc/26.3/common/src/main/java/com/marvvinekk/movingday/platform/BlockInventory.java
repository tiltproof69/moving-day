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

    /**
     * Takes one item out for good (committed), to see where the block saves its items: some mods only write their
     * saved data when a transaction is committed. The caller must put it back with {@link Probe#putBack()}.
     * Returns null when nothing came out or the implementation saves at once (no transactions).
     */
    default Probe probe() {
        return null;
    }

    interface Probe {
        /** Puts the item back and returns what did not fit (never discard it); empty if all is well. */
        ItemStack putBack();
    }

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
