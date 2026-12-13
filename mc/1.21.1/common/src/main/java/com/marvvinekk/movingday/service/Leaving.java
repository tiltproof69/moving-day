package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.mc.Stacks;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.component.DataComponents;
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
     * Namespaces of data components and enchantments on the stack that belong to a leaving mod (R2 A18). Such data
     * is silently stripped by the game after the mod is removed; Moving Day only reports it.
     */
    public static Set<String> leavingData(PlanIndex index, ItemStack stack) {
        Set<String> out = new LinkedHashSet<>();
        if (index.isEmpty() || stack.isEmpty()) {
            return out;
        }
        for (TypedDataComponent<?> c : stack.getComponentsPatch().split().added()) {
            ResourceLocation key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(c.type());
            if (key != null && index.forNamespace(key.getNamespace()) != null) {
                out.add(key.toString());
            }
        }
        addEnchantments(index, stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), out);
        addEnchantments(index, stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY), out);
        return out;
    }

    private static void addEnchantments(PlanIndex index, ItemEnchantments enchantments, Set<String> out) {
        for (Holder<Enchantment> h : enchantments.keySet()) {
            h.unwrapKey().ifPresent(k -> {
                if (index.forNamespace(k.location().getNamespace()) != null) {
                    out.add(k.location().toString());
                }
            });
        }
    }
}
