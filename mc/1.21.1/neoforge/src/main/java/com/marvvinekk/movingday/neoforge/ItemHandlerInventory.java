package com.marvvinekk.movingday.neoforge;

import com.marvvinekk.movingday.platform.BlockInventory;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * NeoForge 1.21.1 {@link IItemHandler} (no transactions, R2 A1 step 2): per slot simulate then execute, looping
 * until empty or no progress; rollback re-inserts and returns whatever was refused.
 *
 * <p>The side-less handler ({@code primary}) is what the block shows as a whole: it gives the identity and every
 * snapshot, so conservation compares against all of its contents. Some mods (Mekanism) make that handler
 * read-only and only let items out through a side. When the primary handler still holds items after extracting
 * from it, the side handlers are tried as well; each extracted stack remembers its handler and slot so a rollback
 * puts it back the way it came.
 */
final class ItemHandlerInventory implements BlockInventory {
    private static final int MAX_CALLS_PER_SLOT = 4096;

    private final IItemHandler primary;
    private final List<IItemHandler> sides;

    ItemHandlerInventory(IItemHandler primary, List<IItemHandler> sides) {
        this.primary = primary;
        this.sides = List.copyOf(sides);
    }

    @Override
    public Object identity() {
        return primary;
    }

    @Override
    public List<ItemStack> contents() {
        return contentsOf(primary);
    }

    private static List<ItemStack> contentsOf(IItemHandler handler) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty()) {
                out.add(s.copy());
            }
        }
        return out;
    }

    private record Taken(IItemHandler handler, int slot, ItemStack stack) {
    }

    @Override
    public Session open() {
        return new Session() {
            private final List<Taken> taken = new ArrayList<>();
            private boolean done;

            @Override
            public List<ItemStack> extractAll() {
                List<ItemStack> out = new ArrayList<>();
                extractFrom(primary, out);
                for (IItemHandler side : sides) {
                    if (contentsOf(primary).isEmpty()) {
                        break;
                    }
                    extractFrom(side, out);
                }
                return out;
            }

            private void extractFrom(IItemHandler handler, List<ItemStack> out) {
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
                        taken.add(new Taken(handler, slot, real.copy()));
                        out.add(real.copy());
                    }
                }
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
                    Taken t = taken.get(k);
                    ItemStack rest = t.handler().insertItem(t.slot(), t.stack().copy(), false);
                    rest = insertAnywhere(t.handler(), rest);
                    rest = insertAnywhere(primary, rest);
                    for (IItemHandler side : sides) {
                        rest = insertAnywhere(side, rest);
                    }
                    if (!rest.isEmpty()) {
                        left.add(rest);
                    }
                }
                return left;
            }

            private ItemStack insertAnywhere(IItemHandler handler, ItemStack rest) {
                for (int slot = 0; slot < handler.getSlots() && !rest.isEmpty(); slot++) {
                    rest = handler.insertItem(slot, rest, false);
                }
                return rest;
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
