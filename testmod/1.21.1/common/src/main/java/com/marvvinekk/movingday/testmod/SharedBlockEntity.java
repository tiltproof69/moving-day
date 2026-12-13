package com.marvvinekk.movingday.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Part of a "multiblock" whose storage lives outside every block entity (one static container shared by all
 * parts, like a storage network). The loader item interface returns the same cached wrapper for every part.
 */
public class SharedBlockEntity extends BlockEntity {
    public static final SimpleContainer SHARED = new SimpleContainer(9);

    public SharedBlockEntity(BlockPos pos, BlockState state) {
        super(TestmodContent.sharedType, pos, state);
    }
}
