package com.marvvinekk.movingday.mc;

import com.marvvinekk.movingday.core.conservation.Multiset;
import com.marvvinekk.movingday.core.conservation.StackSplitter;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

/** Item stack helpers for 26.x (data components; R2 B1). */
public final class Stacks {
    private Stacks() {
    }

    public static int currentDataVersion() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static String namespace(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    /** Canonical key: item id + component patch with sorted keys. Same key ⇔ same item and same components. */
    public static String key(ItemStack stack, HolderLookup.Provider registries) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) {
            return id(stack);
        }
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        Tag tag = DataComponentPatch.CODEC.encodeStart(ops, patch).getOrThrow();
        return id(stack) + Nbt.canonical(tag);
    }

    public static Multiset multiset(List<ItemStack> stacks, HolderLookup.Provider registries) {
        Multiset m = Multiset.of();
        for (ItemStack s : stacks) {
            if (!s.isEmpty()) {
                m.add(key(s, registries), s.getCount());
            }
        }
        return m;
    }

    /** Groups equal stacks (same key) and sums counts, keeping first-seen order. */
    public static List<ItemStack> group(List<ItemStack> stacks, HolderLookup.Provider registries) {
        Map<String, ItemStack> byKey = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ItemStack s : stacks) {
            if (s.isEmpty()) {
                continue;
            }
            String k = key(s, registries);
            byKey.putIfAbsent(k, s.copyWithCount(1));
            counts.merge(k, (long) s.getCount(), Long::sum);
        }
        List<ItemStack> out = new ArrayList<>();
        byKey.forEach((k, proto) -> {
            for (int n : StackSplitter.split(counts.get(k), proto.getMaxStackSize())) {
                out.add(proto.copyWithCount(n));
            }
        });
        return out;
    }

    /** Splits every stack to at most {@code min(maxStackSize, 64)} (R2 R9). */
    public static List<ItemStack> split(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : stacks) {
            if (s.isEmpty()) {
                continue;
            }
            for (int n : StackSplitter.split(s.getCount(), s.getMaxStackSize())) {
                out.add(s.copyWithCount(n));
            }
        }
        return out;
    }

    /** Serializes a stack (count must already be ≤ 99). */
    public static CompoundTag save(ItemStack stack, HolderLookup.Provider registries) {
        return (CompoundTag) ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
    }

    public static int byteSize(ItemStack stack, HolderLookup.Provider registries) {
        return stack.isEmpty() ? 0 : Nbt.size(save(stack, registries));
    }

    public record Decoded(ItemStack stack, String error) {
        public boolean ok() {
            return error == null;
        }
    }

    /**
     * Strict decode (R2 A7): DataFixerUpper from {@code dataVersion}, then {@code ItemStack.CODEC.parse}; any
     * error or partial result is a failure. Never uses {@code ItemStack.parse} (which accepts partial results).
     */
    public static Decoded decodeStrict(CompoundTag tag, int dataVersion, HolderLookup.Provider registries) {
        Tag input = tag.copy();
        int current = currentDataVersion();
        if (dataVersion > current) {
            return new Decoded(ItemStack.EMPTY, "saved by a newer Minecraft (data version " + dataVersion + ")");
        }
        try {
            if (dataVersion < current) {
                input = DataFixers.getDataFixer()
                        .update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, input), dataVersion, current)
                        .getValue();
            }
        } catch (RuntimeException e) {
            return new Decoded(ItemStack.EMPTY, "data fixer failed: " + e.getMessage());
        }
        DataResult<ItemStack> result = ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), input);
        if (result.error().isPresent()) {
            return new Decoded(ItemStack.EMPTY, result.error().get().message());
        }
        ItemStack stack = result.result().orElse(ItemStack.EMPTY);
        if (stack.isEmpty()) {
            return new Decoded(ItemStack.EMPTY, "empty stack");
        }
        return new Decoded(stack, null);
    }
}
