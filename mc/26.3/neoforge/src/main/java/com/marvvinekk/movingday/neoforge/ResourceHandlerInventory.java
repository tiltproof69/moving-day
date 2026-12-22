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
 *
 * <p>The side-less handler ({@code primary}) is what the block shows as a whole: it gives the identity and every
 * snapshot, so conservation compares against all of its contents. Some mods (Mekanism) make that handler
 * read-only and only let items out through a side. When the primary handler still holds items after extracting
 * from it, the side handlers are tried as well, in the same transaction: every handler's journal joins it, so one
 * close still reverts all of them.
 */
final class ResourceHandlerInventory implements BlockInventory {
    private final ResourceHandler<ItemResource> primary;
    private final List<ResourceHandler<ItemResource>> sides;

    ResourceHandlerInventory(ResourceHandler<ItemResource> primary, List<ResourceHandler<ItemResource>> sides) {
        this.primary = primary;
        this.sides = List.copyOf(sides);
    }

    @Override
    public Object identity() {
        return primary;
    }

    @Override
    public List<ItemStack> contents() {
        return read(primary);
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
    public Probe probe() {
        List<ResourceHandler<ItemResource>> handlers = new ArrayList<>();
        handlers.add(primary);
        handlers.addAll(sides);
        for (ResourceHandler<ItemResource> h : handlers) {
            for (int i = 0; i < h.size(); i++) {
                ItemResource r = h.getResource(i);
                if (r.isEmpty() || h.getAmountAsLong(i) <= 0) {
                    continue;
                }
                try (Transaction tx = Transaction.openRoot()) {
                    if (h.extract(i, r, 1, tx) != 1) {
                        continue;
                    }
                    tx.commit();
                }
                int slot = i;
                return () -> putBack(h, slot, r);
            }
        }
        return null;
    }

    /** Same slot first, then anywhere. */
    private static ItemStack putBack(ResourceHandler<ItemResource> h, int slot, ItemResource r) {
        try (Transaction tx = Transaction.openRoot()) {
            if ((slot < h.size() && h.insert(slot, r, 1, tx) == 1) || h.insert(r, 1, tx) == 1) {
                tx.commit();
                return ItemStack.EMPTY;
            }
        }
        return r.toStack(1);
    }

    @Override
    public Session open() {
        Transaction tx = Transaction.openRoot();
        return new Session() {
            private boolean finished;

            @Override
            public List<ItemStack> extractAll() {
                List<ItemStack> out = new ArrayList<>();
                extractFrom(primary, out);
                for (ResourceHandler<ItemResource> side : sides) {
                    if (read(primary).isEmpty()) {
                        break;
                    }
                    extractFrom(side, out);
                }
                return out;
            }

            private void extractFrom(ResourceHandler<ItemResource> handler, List<ItemStack> out) {
                for (int i = 0; i < handler.size(); i++) {
                    ItemResource r = handler.getResource(i);
                    long amount = handler.getAmountAsLong(i);
                    if (r.isEmpty() || amount <= 0) {
                        continue;
                    }
                    int got = handler.extract(i, r, (int) Math.min(amount, Integer.MAX_VALUE), tx);
                    add(out, r, got);
                }
            }

            @Override
            public List<ItemStack> contents() {
                return read(primary);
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
