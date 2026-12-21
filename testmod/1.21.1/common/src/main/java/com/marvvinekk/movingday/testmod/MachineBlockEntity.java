package com.marvvinekk.movingday.testmod;

import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A machine: slot 0 input, slot 1 output, slot 2 "catalyst" that the loader item interface can insert into but
 * never extract from (SPEC 7.1). The block entity itself is not a {@code Container}.
 */
public class MachineBlockEntity extends BlockEntity {
    public static final int LOCKED_SLOT = 2;

    public final SimpleContainer inv = new SimpleContainer(3) {
        @Override
        public void setChanged() {
            super.setChanged();
            MachineBlockEntity.this.setChanged();
        }
    };

    /** Set by the loaders whose item interface uses transactions. */
    public static BooleanSupplier transactionOpen = () -> false;

    /** Like Sophisticated Storage on 26.x: the saved data keeps the old items until the transaction is committed. */
    public boolean savesLate;
    private NonNullList<ItemStack> lastSaved = NonNullList.withSize(3, ItemStack.EMPTY);

    public MachineBlockEntity(BlockPos pos, BlockState state) {
        super(TestmodContent.machineType, pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < 3; i++) {
            inv.setItem(i, items.get(i));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) {
            items.set(i, inv.getItem(i).copy());
        }
        if (savesLate && transactionOpen.getAsBoolean()) {
            items = lastSaved;
        }
        lastSaved = items;
        ContainerHelper.saveAllItems(tag, items, registries);
    }
}
