package com.marvvinekk.movingday.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** Fallback for block entities that implement vanilla {@link Container} (every slot, no side rules). */
public final class ContainerInventory implements BlockInventory {
    private final Container container;

    public ContainerInventory(Container container) {
        this.container = container;
    }

    @Override
    public Object identity() {
        return container;
    }

    @Override
    public List<ItemStack> contents() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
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
                for (int i = 0; i < container.getContainerSize(); i++) {
                    if (container.getItem(i).isEmpty()) {
                        continue;
                    }
                    ItemStack s = container.removeItemNoUpdate(i);
                    if (!s.isEmpty()) {
                        slots.add(i);
                        taken.add(s.copy());
                        out.add(s.copy());
                    }
                }
                return out;
            }

            @Override
            public List<ItemStack> contents() {
                return ContainerInventory.this.contents();
            }

            @Override
            public void commit() {
                done = true;
                container.setChanged();
            }

            @Override
            public List<ItemStack> rollback() {
                done = true;
                for (int k = 0; k < slots.size(); k++) {
                    container.setItem(slots.get(k), taken.get(k).copy());
                }
                container.setChanged();
                return List.of();
            }

            @Override
            public boolean exactRollback() {
                return true;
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
