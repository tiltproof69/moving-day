package com.marvvinekk.movingday.mc;

import com.marvvinekk.movingday.core.conservation.Multiset;
import com.marvvinekk.movingday.core.conservation.StackSplitter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.item.ItemStack;

/**
 * Item stack helpers for 1.19.2 (NBT era, R2 A7). The {@code registries} parameters are kept so that the code that
 * calls these helpers is the same on every version; 1.19.2 item NBT does not need them.
 */
public final class Stacks {
    private Stacks() {
    }

    /** {@code ItemStack.copyWithCount} arrived in 1.20; same result (a copy with the given count). */
    public static ItemStack copyWithCount(ItemStack stack, int count) {
        ItemStack c = stack.copy();
        c.setCount(count);
        return c;
    }

    public static int currentDataVersion() {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    public static String id(ItemStack stack) {
        return Registry.ITEM.getKey(stack.getItem()).toString();
    }

    public static String namespace(ItemStack stack) {
        return Registry.ITEM.getKey(stack.getItem()).getNamespace();
    }

    /** Canonical key: item id + item NBT with sorted keys. Same key ⇔ same item and same tag. */
    public static String key(ItemStack stack, RegistryAccess registries) {
        CompoundTag tag = stack.getTag();
        if (tag == null || tag.isEmpty()) {
            return id(stack);
        }
        return id(stack) + Nbt.canonical(tag);
    }

    public static Multiset multiset(List<ItemStack> stacks, RegistryAccess registries) {
        Multiset m = Multiset.of();
        for (ItemStack s : stacks) {
            if (!s.isEmpty()) {
                m.add(key(s, registries), s.getCount());
            }
        }
        return m;
    }

    /** Groups equal stacks (same key) and sums counts, keeping first-seen order. */
    public static List<ItemStack> group(List<ItemStack> stacks, RegistryAccess registries) {
        Map<String, ItemStack> byKey = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ItemStack s : stacks) {
            if (s.isEmpty()) {
                continue;
            }
            String k = key(s, registries);
            byKey.putIfAbsent(k, copyWithCount(s, 1));
            counts.merge(k, (long) s.getCount(), Long::sum);
        }
        List<ItemStack> out = new ArrayList<>();
        byKey.forEach((k, proto) -> {
            for (int n : StackSplitter.split(counts.get(k), proto.getMaxStackSize())) {
                out.add(copyWithCount(proto, n));
            }
        });
        return out;
    }

    /** Splits every stack to at most {@code min(maxStackSize, 64)} (R2 R9; also keeps the NBT byte Count valid). */
    public static List<ItemStack> split(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : stacks) {
            if (s.isEmpty()) {
                continue;
            }
            for (int n : StackSplitter.split(s.getCount(), s.getMaxStackSize())) {
                out.add(copyWithCount(s, n));
            }
        }
        return out;
    }

    /**
     * Serializes a stack. ≤1.20.4 stores {@code Count} as a byte, so the count must be ≤ 127 (callers split to ≤ 64
     * first). On Forge the patched {@code save} also writes {@code ForgeCaps} (R2 A6).
     */
    public static CompoundTag save(ItemStack stack, RegistryAccess registries) {
        if (stack.getCount() > Byte.MAX_VALUE) {
            throw new IllegalArgumentException("stack count " + stack.getCount() + " does not fit the NBT byte");
        }
        return stack.save(new CompoundTag());
    }

    public static int byteSize(ItemStack stack, RegistryAccess registries) {
        return stack.isEmpty() ? 0 : Nbt.size(save(stack, registries));
    }

    public record Decoded(ItemStack stack, String error) {
        public boolean ok() {
            return error == null;
        }
    }

    /**
     * Strict decode for ≤1.20.4 (R2 A7): DataFixerUpper from {@code dataVersion}, then {@code ItemStack.of}. Accepted
     * only if the result is not empty, its registry id equals the stored id (an unknown id silently becomes air) and
     * the count is the stored count.
     */
    public static Decoded decodeStrict(CompoundTag tag, int dataVersion, RegistryAccess registries) {
        CompoundTag input = tag.copy();
        int current = currentDataVersion();
        if (dataVersion > current) {
            return new Decoded(ItemStack.EMPTY, "saved by a newer Minecraft (data version " + dataVersion + ")");
        }
        try {
            if (dataVersion < current) {
                Tag fixed = DataFixers.getDataFixer()
                        .update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) input), dataVersion, current)
                        .getValue();
                if (!(fixed instanceof CompoundTag c)) {
                    return new Decoded(ItemStack.EMPTY, "data fixer returned no compound");
                }
                input = c;
            }
        } catch (RuntimeException e) {
            return new Decoded(ItemStack.EMPTY, "data fixer failed: " + e.getMessage());
        }
        if (!input.contains("id", Tag.TAG_STRING) || !input.contains("Count", Tag.TAG_ANY_NUMERIC)) {
            return new Decoded(ItemStack.EMPTY, "missing id or Count");
        }
        ResourceLocation storedId = ResourceLocation.tryParse(input.getString("id"));
        if (storedId == null || !Registry.ITEM.containsKey(storedId)) {
            return new Decoded(ItemStack.EMPTY, "unknown item " + input.getString("id"));
        }
        int storedCount = input.getByte("Count");
        ItemStack stack = ItemStack.of(input);
        if (stack.isEmpty()) {
            return new Decoded(ItemStack.EMPTY, "empty stack");
        }
        if (!Registry.ITEM.getKey(stack.getItem()).equals(storedId)) {
            return new Decoded(ItemStack.EMPTY, "item id changed while loading");
        }
        if (stack.getCount() != storedCount) {
            return new Decoded(ItemStack.EMPTY, "count changed while loading");
        }
        return new Decoded(stack, null);
    }
}
