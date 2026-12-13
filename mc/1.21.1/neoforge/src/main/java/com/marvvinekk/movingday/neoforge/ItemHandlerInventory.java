package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.platform.BlockInventory;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * NeoForge 1.21.1 {@link IItemHandler} (no transactions, R2 A1 step 2): per slot simulate then execute, looping
 * until empty or no progress; rollback re-inserts and returns whatever was refused.
 */
final class ItemHandlerInventory implements BlockInventory {
    private static final int MAX_CALLS_PER_SLOT = 4096;

    private final IItemHandler handler;

    ItemHandlerInventory(IItemHandler handler) {
        this.handler = handler;
    }

    @Override
    public Object identity() {
        return handler;
    }

    @Override
    public List<ItemStack> contents() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty()) {
                out.add(s.copy());
            }
        }
        return out;
    }

    @Override
    public Session open() {
        return new Session() {
            private final List<Integer> slots = new ArrayList<>();
            private final List<ItemStack> taken = new ArrayList<>();
            private boolean done;

            @Override
            public List<ItemStack> extractAll() {
                List<ItemStack> out = new ArrayList<>();
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    for (int call = 0; call < MAX_CALLS_PER_SLOT; call++) {
                        ItemStack in = handler.getStackInSlot(slot);
                        if (in.isEmpty()) {
                            break;
                        }
                        int amount = Math.min(in.getCount(), Math.max(1, in.getMaxStackSize()));
                        ItemStack sim = handler.extractItem(slot, amount, true);
                        if (sim.isEmpty()) {
                            break;
                        }
                        ItemStack real = handler.extractItem(slot, sim.getCount(), false);
                        if (real.isEmpty()) {
                            break;
                        }
                        slots.add(slot);
                        taken.add(real.copy());
                        out.add(real.copy());
                    }
                }
                return out;
            }

            @Override
            public List<ItemStack> contents() {
                return ItemHandlerInventory.this.contents();
            }

            @Override
            public void commit() {
                done = true;
            }

            @Override
            public List<ItemStack> rollback() {
                done = true;
                List<ItemStack> left = new ArrayList<>();
                for (int k = taken.size() - 1; k >= 0; k--) {
                    ItemStack rest = handler.insertItem(slots.get(k), taken.get(k).copy(), false);
                    for (int slot = 0; slot < handler.getSlots() && !rest.isEmpty(); slot++) {
                        rest = handler.insertItem(slot, rest, false);
                    }
                    if (!rest.isEmpty()) {
                        left.add(rest);
                    }
                }
                return left;
            }

            @Override
            public boolean exactRollback() {
                return false;
            }

            @Override
            public void close() {
                if (!done) {
                    rollback();
                }
            }
        };
    }
}
