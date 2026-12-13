package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.platform.BlockInventory;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * NeoForge 26.x {@code ResourceHandler<ItemResource>} (R2 A1 step 2). Extraction runs inside one root
 * {@link Transaction}: commit applies it, closing without commit restores the handler exactly, so rollback never
 * leaves leftovers.
 */
final class ResourceHandlerInventory implements BlockInventory {
    private final ResourceHandler<ItemResource> handler;

    ResourceHandlerInventory(ResourceHandler<ItemResource> handler) {
        this.handler = handler;
    }

    @Override
    public Object identity() {
        return handler;
    }

    @Override
    public List<ItemStack> contents() {
        return read(handler);
    }

    static List<ItemStack> read(ResourceHandler<ItemResource> handler) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < handler.size(); i++) {
            ItemResource r = handler.getResource(i);
            if (r.isEmpty()) {
                continue;
            }
            add(out, r, handler.getAmountAsLong(i));
        }
        return out;
    }

    private static void add(List<ItemStack> out, ItemResource r, long amount) {
        int max = Math.max(1, r.getMaxStackSize());
        while (amount > 0) {
            int n = (int) Math.min(amount, max);
            out.add(r.toStack(n));
            amount -= n;
        }
    }

    @Override
    public Session open() {
        Transaction tx = Transaction.openRoot();
        return new Session() {
            private boolean finished;

            @Override
            public List<ItemStack> extractAll() {
                List<ItemStack> out = new ArrayList<>();
                for (int i = 0; i < handler.size(); i++) {
                    ItemResource r = handler.getResource(i);
                    long amount = handler.getAmountAsLong(i);
                    if (r.isEmpty() || amount <= 0) {
                        continue;
                    }
                    int got = handler.extract(i, r, (int) Math.min(amount, Integer.MAX_VALUE), tx);
                    add(out, r, got);
                }
                return out;
            }

            @Override
            public List<ItemStack> contents() {
                return read(handler);
            }

            @Override
            public void commit() {
                finished = true;
                tx.commit();
            }

            @Override
            public List<ItemStack> rollback() {
                finished = true;
                tx.close();
                return List.of();
            }

            @Override
            public boolean exactRollback() {
                return true;
            }

            @Override
            public void close() {
                finished = true;
                tx.close();
            }
        };
    }
}
