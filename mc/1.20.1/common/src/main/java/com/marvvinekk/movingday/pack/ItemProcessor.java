package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.plan.ItemAction;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.mc.NestedItems;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.service.Leaving;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Applies the plan's item actions to one stack (SPEC 4.5 "Items"): {@code parcel} → parcel(s), {@code swap} →
 * replacement, otherwise nested containers (shulker {@code BlockEntityTag.Items}, bundle {@code Items}) are
 * processed recursively up to depth 8. Parcels are never written into nested containers: they come out as
 * "outside" stacks for the caller to place in the top-level inventory or a crate.
 *
 * <p>In dry-run mode nothing is written: parcels are placeholders, so callers can plan slots and bytes.
 */
public final class ItemProcessor {
    public static final int MAX_DEPTH = 8;

    private final ServerState st;
    private final PlanIndex index;
    private final String batch;
    private final Translations t;
    private final HolderLookup.Provider registries;
    private final boolean dryRun;

    public int parcels;
    public int swaps;
    public long parcelledItems;
    public long swappedItems;
    public int failures;
    public final List<UUID> parcelIds = new ArrayList<>();
    public final List<String> notes = new ArrayList<>();

    public record Out(ItemStack inPlace, List<ItemStack> outside) {
        public boolean changed(ItemStack before) {
            return inPlace != before || !outside.isEmpty();
        }
    }

    public ItemProcessor(ServerState st, PlanIndex index, String batch, Translations t,
                         HolderLookup.Provider registries, boolean dryRun) {
        this.st = st;
        this.index = index;
        this.batch = batch;
        this.t = t;
        this.registries = registries;
        this.dryRun = dryRun;
    }

    public boolean touched() {
        return parcels + swaps > 0;
    }

    /** Processes a list of top-level stacks (e.g. extracted items) into the final list to store. */
    public List<ItemStack> processAll(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : Stacks.split(stacks)) {
            Out o = process(s, 0);
            if (!o.inPlace().isEmpty()) {
                out.add(o.inPlace());
            }
            out.addAll(o.outside());
        }
        return out;
    }

    /** Returns the same instance in {@code inPlace} when nothing changed. */
    public Out process(ItemStack stack, int depth) {
        if (stack.isEmpty() || Parcels.isParcel(stack)) {
            return new Out(stack, List.of());
        }
        LeavingEntry entry = Leaving.forItem(index, stack);
        ItemAction action = entry == null ? null : entry.effectiveItems();
        if (action == ItemAction.PARCEL) {
            return parcel(stack);
        }
        if (action == ItemAction.SWAP) {
            Out o = swap(stack, entry);
            if (o != null) {
                return o;
            }
            return parcel(stack);
        }
        if (depth >= MAX_DEPTH) {
            return new Out(stack, List.of());
        }
        return nested(stack, depth);
    }

    private Out parcel(ItemStack stack) {
        List<ItemStack> parts = Stacks.split(List.of(stack));
        List<ItemStack> made = new ArrayList<>();
        for (ItemStack part : parts) {
            made.add(makeParcel(part));
        }
        return new Out(made.get(0), new ArrayList<>(made.subList(1, made.size())));
    }

    private ItemStack makeParcel(ItemStack part) {
        if (dryRun) {
            return placeholder(part);
        }
        try {
            ItemStack p = Parcels.create(st, part, batch, t, false, registries);
            parcels++;
            parcelledItems += part.getCount();
            Parcels.Data d = Parcels.read(p);
            if (d != null) {
                parcelIds.add(d.uuid());
            }
            return p;
        } catch (IOException | RuntimeException e) {
            // Never lose the item: keep it as it is (still a normal item while the mod is installed).
            failures++;
            MovingDay.LOG.error("Moving Day: cannot write a parcel for {}; kept as is", Stacks.id(part), e);
            notes.add("parcel failed: " + Stacks.id(part));
            return part;
        }
    }

    /** Dry-run stand-in with roughly the size of a real parcel. */
    private ItemStack placeholder(ItemStack part) {
        parcels++;
        parcelledItems += part.getCount();
        ItemStack p = part.copy();
        CompoundTag payload = new CompoundTag();
        payload.putString("dry", "1");
        p.getOrCreateTag().put(Parcels.KEY, payload);
        return p;
    }

    private Out swap(ItemStack stack, LeavingEntry entry) {
        ResourceLocation rl = entry.replacement() == null ? null : ResourceLocation.tryParse(entry.replacement());
        Item repl = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
        if (repl == Items.AIR) {
            return null;
        }
        if (stack.getTag() != null && !stack.getTag().isEmpty()) {
            notes.add("swap dropped data: " + Stacks.id(stack));
        }
        swaps++;
        swappedItems += stack.getCount();
        List<ItemStack> parts = Stacks.split(List.of(new ItemStack(repl, stack.getCount())));
        return new Out(parts.get(0), new ArrayList<>(parts.subList(1, parts.size())));
    }

    private Out nested(ItemStack stack, int depth) {
        List<ItemStack> outside = new ArrayList<>();
        ItemStack result = stack;
        ListTag container = NestedItems.containerList(stack);
        if (container != null) {
            ListTag rewritten = rewrite(container, depth, outside, true);
            if (rewritten != null) {
                result = result.copy();
                NestedItems.setContainerList(result, rewritten);
            }
        }
        ListTag bundle = NestedItems.bundleList(stack);
        if (bundle != null) {
            ListTag rewritten = rewrite(bundle, depth, outside, false);
            if (rewritten != null) {
                result = result == stack ? result.copy() : result;
                NestedItems.setBundleList(result, rewritten);
            }
        }
        return new Out(result, outside);
    }

    /**
     * Processes the entries of a nested item list. Returns the new list, or null if nothing changed. Entries that
     * cannot be read or did not change are kept as their original compounds, byte for byte.
     */
    private ListTag rewrite(ListTag entries, int depth, List<ItemStack> outside, boolean slotted) {
        ListTag out = new ListTag();
        boolean changed = false;
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag raw = entries.getCompound(i);
            ItemStack inner = ItemStack.of(raw);
            if (inner.isEmpty()) {
                out.add(raw.copy());
                continue;
            }
            Out o = process(inner, depth + 1);
            if (!o.changed(inner)) {
                out.add(raw.copy());
                continue;
            }
            changed = true;
            if (Parcels.isParcel(o.inPlace())) {
                outside.add(o.inPlace());
            } else if (!o.inPlace().isEmpty()) {
                CompoundTag written = Stacks.save(o.inPlace(), registries);
                if (slotted) {
                    written.putByte("Slot", raw.getByte("Slot"));
                }
                out.add(written);
            }
            outside.addAll(o.outside());
        }
        return changed ? out : null;
    }
}
