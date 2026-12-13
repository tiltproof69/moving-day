package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.plan.ItemAction;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.service.Leaving;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Applies the plan's item actions to one stack (SPEC 4.5 "Items"): {@code parcel} → parcel(s), {@code swap} →
 * replacement, otherwise nested containers (shulker {@code minecraft:container}, {@code bundle_contents}) are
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
        CompoundTag root = new CompoundTag();
        CompoundTag payload = new CompoundTag();
        payload.putString("dry", "1");
        root.put(Parcels.KEY, payload);
        p.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return p;
    }

    private Out swap(ItemStack stack, LeavingEntry entry) {
        Identifier rl = entry.replacement() == null ? null : Identifier.tryParse(entry.replacement());
        Item repl = rl == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(rl);
        if (repl == Items.AIR) {
            return null;
        }
        if (!stack.getComponentsPatch().isEmpty()) {
            notes.add("swap dropped data: " + Stacks.id(stack));
        }
        swaps++;
        swappedItems += stack.getCount();
        List<ItemStack> parts = Stacks.split(List.of(new ItemStack(repl, stack.getCount())));
        return new Out(parts.get(0), new ArrayList<>(parts.subList(1, parts.size())));
    }

    private Out nested(ItemStack stack, int depth) {
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        List<ItemStack> outside = new ArrayList<>();
        ItemStack result = stack;
        if (container != null && container != ItemContainerContents.EMPTY) {
            List<ItemStack> items = new ArrayList<>(container.allItemsCopyStream().toList());
            boolean changed = false;
            for (int i = 0; i < items.size(); i++) {
                ItemStack inner = items.get(i);
                Out o = process(inner, depth + 1);
                if (!o.changed(inner)) {
                    continue;
                }
                changed = true;
                if (Parcels.isParcel(o.inPlace())) {
                    outside.add(o.inPlace());
                    items.set(i, ItemStack.EMPTY);
                } else {
                    items.set(i, o.inPlace());
                }
                outside.addAll(o.outside());
            }
            if (changed) {
                result = result.copy();
                result.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
            }
        }
        if (bundle != null && !bundle.isEmpty()) {
            List<ItemStack> items = new ArrayList<>();
            boolean changed = false;
            for (ItemStack inner : bundle.itemCopyStream().toList()) {
                Out o = process(inner, depth + 1);
                if (!o.changed(inner)) {
                    items.add(inner);
                    continue;
                }
                changed = true;
                if (Parcels.isParcel(o.inPlace())) {
                    outside.add(o.inPlace());
                } else if (!o.inPlace().isEmpty()) {
                    items.add(o.inPlace());
                }
                outside.addAll(o.outside());
            }
            if (changed) {
                result = result == stack ? result.copy() : result;
                result.set(DataComponents.BUNDLE_CONTENTS,
                        new BundleContents(items.stream().map(ItemStackTemplate::fromNonEmptyStack).toList()));
            }
        }
        return new Out(result, outside);
    }
}
