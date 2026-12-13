package com.marvvinekk.movingday.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A container that always spills a stick when it is removed, whatever the update flags (SPEC 7.1). */
public class DropperChestBlock extends TestChestBlock {
    public DropperChestBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Items.STICK));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
