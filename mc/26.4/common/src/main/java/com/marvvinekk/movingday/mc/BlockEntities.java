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

public final class BlockEntities {
    private BlockEntities() {
    }

    public static void load(BlockEntity be, CompoundTag tag, HolderLookup.Provider registries) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(be.problemPath(), MovingDay.LOG)) {
            be.loadWithComponents(TagValueInput.create(reporter, registries, tag));
        }
    }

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
