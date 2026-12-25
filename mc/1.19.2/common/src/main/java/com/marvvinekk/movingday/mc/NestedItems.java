package com.marvvinekk.movingday.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class NestedItems {
    public static final String BLOCK_ENTITY_TAG = "BlockEntityTag";
    public static final String ITEMS = "Items";

    private NestedItems() {
    }

    @Nullable
    public static ListTag containerList(ItemStack stack) {
        CompoundTag be = stack.getItem() instanceof BlockItem ? stack.getTagElement(BLOCK_ENTITY_TAG) : null;
        if (be == null || !be.contains(ITEMS, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = be.getList(ITEMS, Tag.TAG_COMPOUND);
        return list.isEmpty() ? null : list;
    }

    @Nullable
    public static ListTag bundleList(ItemStack stack) {
        if (!(stack.getItem() instanceof BundleItem)) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(ITEMS, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = tag.getList(ITEMS, Tag.TAG_COMPOUND);
        return list.isEmpty() ? null : list;
    }

    public static void setContainerList(ItemStack stack, ListTag items) {
        stack.getOrCreateTagElement(BLOCK_ENTITY_TAG).put(ITEMS, items);
    }

    public static void setBundleList(ItemStack stack, ListTag items) {
        stack.getOrCreateTag().put(ITEMS, items);
    }

    public static List<ItemStack> stacks(@Nullable ListTag list) {
        List<ItemStack> out = new ArrayList<>();
        if (list != null) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack s = ItemStack.of(list.getCompound(i));
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
