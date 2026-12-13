package com.marvvinekk.movingday.mc;

import com.marvvinekk.movingday.MovingDay;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Block entity data on 26.x (ValueInput/ValueOutput instead of raw NBT). */
public final class BlockEntities {
    private BlockEntities() {
    }

    /** Puts the original data back into a freshly placed block entity (rollback). */
    public static void load(BlockEntity be, CompoundTag tag, HolderLookup.Provider registries) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(be.problemPath(), MovingDay.LOG)) {
            be.loadWithComponents(TagValueInput.create(reporter, registries, tag));
        }
    }

    /**
     * The block's item with its data, exactly like vanilla's pick-block-with-data
     * ({@code ServerGamePacketListenerImpl.addBlockDataToItem}): custom data in {@code block_entity_data}, components
     * (custom name, container, lock …) applied to the stack.
     */
    public static void saveToItem(BlockEntity be, ItemStack stack, HolderLookup.Provider registries) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(be.problemPath(), MovingDay.LOG)) {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
            be.saveCustomOnly(output);
            be.removeComponentsFromTag(output);
            BlockItem.setBlockEntityData(stack, be.getType(), output);
            stack.applyComponents(be.collectComponents());
        }
    }
}
