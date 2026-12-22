package com.marvvinekk.movingday.fabric;

import com.marvvinekk.movingday.platform.BlockInventory;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.item.ItemStack;

/**
 * Fabric Transfer API storage. Extraction runs inside one outer {@link Transaction} (R2 A1 step 2): commit applies
 * it, abort restores the storage exactly, so rollback never leaves leftovers.
 */
final class StorageInventory implements BlockInventory {
    private final Storage<ItemVariant> storage;

    StorageInventory(Storage<ItemVariant> storage) {
        this.storage = storage;
    }

    @Override
    public Object identity() {
        return storage;
    }

    @Override
    public List<ItemStack> contents() {
        return read(storage);
    }

    static List<ItemStack> read(Storage<ItemVariant> storage) {
        List<ItemStack> out = new ArrayList<>();
        for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
            ItemVariant v = view.getResource();
            long amount = view.getAmount();
            int max = Math.max(1, v.toStack().getMaxStackSize());
            while (amount > 0) {
                int n = (int) Math.min(amount, max);
                out.add(v.toStack(n));
                amount -= n;
            }
        }
        return out;
    }

    @Override
    public Probe probe() {
        for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
            ItemVariant v = view.getResource();
            try (Transaction tx = Transaction.openOuter()) {
                if (storage.extract(v, 1, tx) != 1) {
                    continue;
                }
                tx.commit();
            }
            return () -> {
                try (Transaction tx = Transaction.openOuter()) {
                    if (storage.insert(v, 1, tx) == 1) {
                        tx.commit();
                        return ItemStack.EMPTY;
                    }
                }
                return v.toStack(1);
            };
        }
        return null;
    }

    @Override
    public Session open() {
        Transaction tx = Transaction.openOuter();
        return new Session() {
            private boolean finished;

            @Override
            public List<ItemStack> extractAll() {
                List<ItemStack> out = new ArrayList<>();
                // copy the views first: extracting while iterating is not allowed by every storage
                List<ItemVariant> kinds = new ArrayList<>();
                List<Long> amounts = new ArrayList<>();
                for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
                    kinds.add(view.getResource());
                    amounts.add(view.getAmount());
                }
                for (int i = 0; i < kinds.size(); i++) {
                    ItemVariant v = kinds.get(i);
                    long got = storage.extract(v, amounts.get(i), tx);
                    int max = Math.max(1, v.toStack().getMaxStackSize());
                    while (got > 0) {
                        int n = (int) Math.min(got, max);
                        out.add(v.toStack(n));
                        got -= n;
                    }
                }
                return out;
            }

            @Override
            public List<ItemStack> contents() {
                return read(storage);
            }

            @Override
            public void commit() {
                finished = true;
                tx.commit();
            }

            @Override
            public List<ItemStack> rollback() {
                finished = true;
                tx.abort();
                return List.of();
            }

            @Override
            public boolean exactRollback() {
                return true;
            }

            @Override
            public void close() {
                if (!finished) {
                    finished = true;
                    tx.abort();
                }
                tx.close();
            }
        };
    }
}
