package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.mc.Stacks;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Plan matching for Minecraft objects. */
public final class Leaving {
    private Leaving() {
    }

    @Nullable
    public static LeavingEntry forItem(PlanIndex index, ItemStack stack) {
        if (stack.isEmpty() || index.isEmpty()) {
            return null;
        }
        return index.forItem(Stacks.id(stack), tag -> {
            ResourceLocation rl = ResourceLocation.tryParse(tag);
            return rl != null && stack.is(TagKey.create(Registries.ITEM, rl));
        });
    }

    @Nullable
    public static LeavingEntry forBlock(PlanIndex index, BlockState state) {
        if (state.isAir() || index.isEmpty()) {
            return null;
        }
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return index.forBlock(id, tag -> {
            ResourceLocation rl = ResourceLocation.tryParse(tag);
            return rl != null && state.is(TagKey.create(Registries.BLOCK, rl));
        });
    }

    @Nullable
    public static LeavingEntry forEntity(PlanIndex index, Entity entity) {
        return index.isEmpty() ? null
                : index.forNamespace(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }

    public static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    /**
     * Namespaces of enchantments (and, on Forge, item capability data under {@code ForgeCaps}) on the stack that
     * belong to a leaving mod (R2 A18). On ≤1.20.4 other item NBT keys are not namespaced and cannot be attributed.
     * Such data is lost by the game after the mod is removed; Moving Day only reports it.
     */
    public static Set<String> leavingData(PlanIndex index, ItemStack stack) {
        Set<String> out = new LinkedHashSet<>();
        if (index.isEmpty() || stack.isEmpty()) {
            return out;
        }
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            addEnchantments(index, tag.getList(ItemStack.TAG_ENCH, Tag.TAG_COMPOUND), out);
            addEnchantments(index, tag.getList("StoredEnchantments", Tag.TAG_COMPOUND), out);
        }
        CompoundTag caps = stack.save(new CompoundTag()).getCompound("ForgeCaps");
        for (String key : caps.getAllKeys()) {
            ResourceLocation rl = ResourceLocation.tryParse(key);
            if (rl != null && index.forNamespace(rl.getNamespace()) != null) {
                out.add(rl.toString());
            }
        }
        return out;
    }

    private static void addEnchantments(PlanIndex index, ListTag enchantments, Set<String> out) {
        for (int i = 0; i < enchantments.size(); i++) {
            ResourceLocation rl = ResourceLocation.tryParse(enchantments.getCompound(i).getString("id"));
            if (rl != null && !rl.getPath().isEmpty() && index.forNamespace(rl.getNamespace()) != null) {
                out.add(rl.toString());
            }
        }
    }
}
