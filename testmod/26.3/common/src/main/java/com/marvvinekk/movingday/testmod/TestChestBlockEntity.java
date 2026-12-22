package com.marvvinekk.movingday.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class TestChestBlockEntity extends BaseContainerBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);

    public TestChestBlockEntity(BlockPos pos, BlockState state) {
        super(TestmodContent.testChestType, pos, state);
    }

    @Override
    protected Component getDefaultName() {
        return Component.literal("Test Chest");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> newItems) {
        items = newItems;
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    /** Puts a stack in a slot without the vanilla size clamp (oversized stacks for count-splitting tests). */
    public void forceItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
    }

    /** Dropper chests spill a stick on every real removal (not on chunk unload, where the block is still there). */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel sl && getBlockState().getBlock() instanceof DropperChestBlock) {
            LevelChunk chunk = sl.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
            if (chunk != null && !(chunk.getBlockState(worldPosition).getBlock() instanceof DropperChestBlock)) {
                Containers.dropItemStack(sl, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        new ItemStack(Items.STICK));
            }
        }
    }
}
