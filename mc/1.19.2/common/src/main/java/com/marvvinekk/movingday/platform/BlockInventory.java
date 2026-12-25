package com.marvvinekk.movingday.platform;

import java.util.List;
import net.minecraft.world.item.ItemStack;

public interface BlockInventory {
    Object identity();

    List<ItemStack> contents();

    Session open();

    interface Session extends AutoCloseable {
        List<ItemStack> extractAll();

        List<ItemStack> contents();

        void commit();

        List<ItemStack> rollback();

        boolean exactRollback();

        @Override
        void close();
    }
}
