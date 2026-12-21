package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.conservation.Conservation;
import com.marvvinekk.movingday.core.conservation.Multiset;
import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.plan.BlockAction;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.mc.Nbt;
import com.marvvinekk.movingday.mc.BlockEntities;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.platform.BlockInventory;
import com.marvvinekk.movingday.platform.ContainerInventory;
import com.marvvinekk.movingday.service.Leaving;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Packs one block (SPEC 4.5 steps 0–9, R2 A1). Everything happens on the server thread within one call; any
 * failure before the point of no return restores the block exactly, and nothing is ever discarded.
 */
public final class BlockPacker {
    /**
     * Removal flags on 26.x (SPEC 4.5 step 5, R2 A1): no neighbour updates, and flag 256
     * ({@code UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS}) skips {@code BlockEntity.preRemoveSideEffects}, which would
     * otherwise drop container contents.
     */
    public static final int REMOVE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    private static final int PARCEL_OVERHEAD = 768;
    private static final int EXTERNAL_PARCEL_BYTES = 1024;

    public enum Outcome {
        NOT_LEAVING, WARN_ONLY, PACKED, SEALED, LEFT, PARTIAL, ITEMS_IN_PLACE, NOTHING
    }

    public record Result(Outcome outcome, String reason) {
        static Result of(Outcome o) {
            return new Result(o, null);
        }

        static Result left(String reason) {
            return new Result(Outcome.LEFT, reason);
        }
    }

    private BlockPacker() {
    }

    /** The block's item interface: loader first, vanilla {@link Container} as fallback, else null. */
    @Nullable
    public static BlockInventory resolve(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        BlockInventory inv = MovingDay.platform().findBlockInventory(level, pos, state, be);
        if (inv == null && be instanceof Container c) {
            inv = new ContainerInventory(c);
        }
        return inv;
    }

    public static Result pack(Batch b, ServerLevel level, BlockPos pos) {
        b.st.assertServerThread();
        if (!level.isLoaded(pos)) {
            return Result.left("chunk_unloaded");
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        LeavingEntry entry = Leaving.forBlock(b.index, state);
        if (entry == null) {
            return be != null ? itemsInPlace(b, level, pos, be) : Result.of(Outcome.NOT_LEAVING);
        }
        BlockAction action = entry.effectiveBlocks(be != null);
        if (action == BlockAction.WARN) {
            return be != null ? itemsInPlace(b, level, pos, be) : Result.of(Outcome.WARN_ONLY);
        }
        if (b.checkPermissions && b.player != null && be == null) {
            // Simulated breaks are fired only for block-entity blocks (R2 R17: tree-fellers, vein-miners), so a
            // player-run batch cannot prove a claim allows it: plain blocks are left for an op batch.
            return Result.of(Outcome.WARN_ONLY);
        }
        if (b.checkPermissions && b.player != null
                && !Permissions.maySource(b.player, level, pos, state, b.st.settings().simulateBreakEvent())) {
            return leftAndRecord(b, level, pos, state, "permission");
        }
        if (be == null) {
            return packPlain(b, level, pos, state);
        }
        try {
            return packWithEntity(b, level, pos, state, be, action);
        } catch (RuntimeException e) {
            MovingDay.LOG.error("Moving Day: unexpected error while packing {} at {}", Leaving.blockId(state), pos, e);
            b.conservationOk = false;
            return leftAndRecord(b, level, pos, state, "error");
        }
    }

    private static Result leftAndRecord(Batch b, ServerLevel level, BlockPos pos, BlockState state, String reason) {
        b.left++;
        b.place("left", dim(level), pos, Leaving.blockId(state), reason);
        b.record(Json.obj("type", "block", "dim", dim(level), "pos", posList(pos), "block", Leaving.blockId(state),
                "result", "left", "reason", reason));
        return Result.left(reason);
    }

    // ---------------------------------------------------------------------------------------------------------

    private static Result packWithEntity(Batch b, ServerLevel level, BlockPos pos, BlockState state, BlockEntity be,
                                         BlockAction action) {
        HolderLookup.Provider reg = level.registryAccess();
        String blockId = Leaving.blockId(state);
        Item blockItem = state.getBlock().asItem();
        if (blockItem == Items.AIR) {
            return leftAndRecord(b, level, pos, state, "no_item");
        }

        // Step 0 — pre-flight, no world change.
        CompoundTag b0 = be.saveWithFullMetadata(reg);
        BlockInventory inv = resolve(level, pos, state, be);
        String sealReason = action == BlockAction.SEAL ? "plan" : inv == null ? "no_interface"
                : !b.firstUse(inv.identity()) ? "shared" : null;

        // Step 1 — snapshot and crate plan.
        List<ItemStack> s = inv == null ? List.of() : inv.contents();
        Multiset mS = Stacks.multiset(s, reg);
        List<Integer> plannedSizes = new ArrayList<>();
        if (sealReason == null) {
            ItemProcessor dry = new ItemProcessor(b.st, b.index, b.id, b.t, reg, true);
            for (ItemStack planned : dry.processAll(Stacks.group(s, reg))) {
                plannedSizes.add(estimate(planned, reg));
            }
        }
        plannedSizes.add(Math.min(Nbt.size(b0) + PARCEL_OVERHEAD, EXTERNAL_PARCEL_BYTES * 64));
        int needed = Crates.count(plannedSizes);
        List<BlockPos> positions = Crates.positions(level, pos, needed + 1, pos);
        if (positions.size() < needed) {
            return leftAndRecord(b, level, pos, state, "no_room");
        }
        if (b.checkPermissions && b.player != null) {
            for (BlockPos p : positions) {
                if (!p.equals(pos) && !Permissions.mayCrate(b.player, level, p)) {
                    return leftAndRecord(b, level, pos, state, "permission");
                }
            }
        }
        closeMenusNear(level, pos);

        // Steps 2–4 — extract, conservation + locality, commit.
        List<ItemStack> e = List.of();
        List<ItemStack> r = s;
        CompoundTag original = b0;
        int neededUnsealed = needed;
        Map<BlockPos, CompoundTag> neighbours = Map.of();
        if (sealReason == null) {
            neighbours = neighbourData(level, pos, reg);
            try (BlockInventory.Session session = inv.open()) {
                e = session.extractAll();
                r = session.contents();
                Multiset mE = Stacks.multiset(e, reg);
                Multiset mR = Stacks.multiset(r, reg);
                Conservation.Result cons = Conservation.check(mS, mE, mR);
                String locality = mE.isEmpty() ? null : locality(level, pos, be, b0, neighbours, reg);
                if (!cons.ok() || locality != null) {
                    List<ItemStack> leftovers = session.rollback();
                    if (!leftovers.isEmpty()) {
                        return partial(b, level, pos, state, positions, leftovers, cons.ok() ? locality : "conservation");
                    }
                    if (!cons.ok()) {
                        b.conservationOk = false;
                        MovingDay.LOG.warn("Moving Day: conservation failed at {} ({}): missing {} extra {}", pos, blockId,
                                cons.missing(), cons.extra());
                        return leftAndRecord(b, level, pos, state, "conservation");
                    }
                    // Storage lives elsewhere (network, neighbour in another chunk): everything is back in the
                    // handler, so seal the block instead (its own data, re-read after the rollback).
                    sealReason = locality;
                    e = List.of();
                    r = s;
                    b0 = be.saveWithFullMetadata(reg);
                    needed = Crates.count(List.of(Math.min(Nbt.size(b0) + PARCEL_OVERHEAD, EXTERNAL_PARCEL_BYTES * 64)));
                } else {
                    session.commit();
                }
            }
        }
        if ("remote_storage".equals(sealReason)) {
            // Some mods (Sophisticated Storage on 26.x) only write their saved data when the transaction commits, so
            // the check above cannot see the change. Commit one single item and look again.
            BlockInventory.Probe probe = inv.probe();
            if (probe != null) {
                boolean savesLate = false;
                ItemStack stray;
                try {
                    savesLate = locality(level, pos, be, original, neighbours, reg) == null;
                } finally {
                    stray = probe.putBack();
                }
                List<ItemStack> strays = stray.isEmpty() ? List.of() : List.of(stray);
                if (savesLate) {
                    try (BlockInventory.Session session = inv.open()) {
                        List<ItemStack> out = new ArrayList<>(session.extractAll());
                        out.addAll(strays);
                        List<ItemStack> rest = session.contents();
                        Conservation.Result cons = Conservation.check(mS, Stacks.multiset(out, reg), Stacks.multiset(rest, reg));
                        if (!cons.ok()) {
                            session.rollback();
                            b.conservationOk = false;
                            MovingDay.LOG.warn("Moving Day: conservation failed at {} ({}): missing {} extra {}", pos, blockId,
                                    cons.missing(), cons.extra());
                            return strays.isEmpty() ? leftAndRecord(b, level, pos, state, "conservation")
                                    : partial(b, level, pos, state, positions, strays, "conservation");
                        }
                        session.commit();
                        e = out;
                        r = rest;
                    } catch (RuntimeException ex) {
                        if (strays.isEmpty()) {
                            throw ex;
                        }
                        MovingDay.LOG.error("Moving Day: unexpected error while emptying {} at {}", blockId, pos, ex);
                        b.conservationOk = false;
                        return partial(b, level, pos, state, positions, strays, "error");
                    }
                    sealReason = null;
                    b0 = original;
                    needed = neededUnsealed;
                } else if (!strays.isEmpty()) {
                    return partial(b, level, pos, state, positions, strays, sealReason);
                }
            }
        }
        boolean sealed = sealReason != null;
        Multiset mE = Stacks.multiset(e, reg);

        // The block's own item, carrying what stays inside it (R, or everything when sealed).
        ItemStack inner = new ItemStack(blockItem);
        BlockEntities.saveToItem(be, inner, reg);
        boolean blockLeaving = Leaving.forItem(b.index, new ItemStack(blockItem)) != null;
        boolean needsParcel = sealed || blockLeaving || !r.isEmpty() || !inner.getComponentsPatch().isEmpty();
        CompoundTag b1 = be.saveWithFullMetadata(reg);

        // Step 5 — remove without side effects, with the drop watch open until the crates are placed.
        List<BarrelBlockEntity> crates = new ArrayList<>();
        List<BlockPos> cratePositions = new ArrayList<>();
        try (DropWatch watch = DropWatch.begin(level, pos)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), REMOVE_FLAGS);
            if (!watch.drops().isEmpty() || !level.getBlockState(pos).isAir()) {
                watch.discardDrops();
                restore(level, pos, state, b0, reg);
                return leftAndRecord(b, level, pos, state, "drops_on_removal");
            }
            // Step 6 — crates, named before filling.
            String blockName = Parcels.name(new ItemStack(blockItem));
            for (int i = 0; i < needed; i++) {
                BlockPos cp = positions.get(i);
                BarrelBlockEntity crate = Crates.place(level, cp, Crates.name(b.t, blockName, pos, i + 1, needed));
                if (crate == null) {
                    removeCrates(level, cratePositions);
                    watch.discardDrops();
                    restore(level, pos, state, b0, reg);
                    return leftAndRecord(b, level, pos, state, "crate_failed");
                }
                crates.add(crate);
                cratePositions.add(cp);
            }
            if (!watch.drops().isEmpty()) {
                removeCrates(level, cratePositions);
                watch.discardDrops();
                restore(level, pos, state, b0, reg);
                return leftAndRecord(b, level, pos, state, "drops_on_removal");
            }
        }

        // Point of no return: the block is gone and its crates stand. Steps 7–8 never discard anything.
        List<ItemStack> contents = new ArrayList<>();
        List<UUID> parcelIds = new ArrayList<>();
        if (needsParcel) {
            try {
                ItemStack parcel = Parcels.create(b.st, inner, b.id, b.t, true, reg);
                contents.add(parcel);
                Parcels.Data d = Parcels.read(parcel);
                if (d != null) {
                    parcelIds.add(d.uuid());
                }
            } catch (IOException | RuntimeException ex) {
                MovingDay.LOG.error("Moving Day: cannot write the block parcel for {} at {}; the block item is stored as is",
                        blockId, pos, ex);
                contents.add(inner);
            }
        } else {
            contents.add(new ItemStack(blockItem));
        }
        ItemProcessor items = new ItemProcessor(b.st, b.index, b.id, b.t, reg, false);
        contents.addAll(items.processAll(Stacks.group(e, reg)));
        parcelIds.addAll(items.parcelIds);

        ItemStack slip = Crates.slip(b.t, Parcels.name(new ItemStack(blockItem)), dim(level), pos, b.id, contents, reg);
        List<Integer> sizes = new ArrayList<>();
        for (ItemStack c : contents) {
            sizes.add(estimate(c, reg));
        }
        List<ItemStack> overflow = Crates.fill(crates, contents, sizes, slip);
        if (!overflow.isEmpty()) {
            overflow = overflowCrates(b, level, pos, blockName(blockItem), overflow, cratePositions, reg);
        }
        for (ItemStack o : overflow) {
            Crates.dropGuarded(level, cratePositions.get(cratePositions.size() - 1), o);
        }

        // Step 9 — journal, totals.
        boolean draining = false;
        for (BlockPos cp : cratePositions) {
            draining |= Crates.hasDrainingNeighbour(level, cp);
        }
        List<Object> crateList = new ArrayList<>();
        for (BlockPos cp : cratePositions) {
            crateList.add(posList(cp));
        }
        List<Object> parcelList = new ArrayList<>();
        for (UUID u : parcelIds) {
            parcelList.add(u.toString());
        }
        b.record(Json.obj("type", "block", "dim", dim(level), "pos", posList(pos), "block", blockId,
                "state", state.toString(), "S", mS.hash(), "E", mE.hash(), "R", Stacks.multiset(r, reg).hash(),
                "B0", com.marvvinekk.movingday.core.io.Hashing.sha256(Nbt.canonical(b0)),
                "B1", com.marvvinekk.movingday.core.io.Hashing.sha256(Nbt.canonical(b1)),
                "result", sealed ? "sealed" : "packed", "reason", sealReason, "items", mE.total(),
                "crates", crateList, "parcels", parcelList, "overflowDropped", overflow.isEmpty() ? null : (long) overflow.size(),
                "drainingNeighbour", draining ? Boolean.TRUE : null));
        b.crates += cratePositions.size();
        b.itemParcels += items.parcels;
        b.itemSwaps += items.swaps;
        b.blocksDone++;
        for (ItemStack x : Stacks.split(e)) {
            String k = Stacks.key(x, reg);
            b.packed.add(k, x.getCount());
            b.names.putIfAbsent(k, Parcels.name(x));
        }
        String note = draining ? "hopper" : null;
        for (BlockPos cp : cratePositions) {
            b.place("crate", dim(level), cp, blockId, note);
        }
        if (sealed) {
            b.sealed++;
            b.place("sealed", dim(level), pos, blockId, sealReason);
            return new Result(Outcome.SEALED, sealReason);
        }
        b.containers++;
        b.itemsPacked += mE.total();
        b.keptInBlocks += Stacks.multiset(r, reg).total();
        return Result.of(Outcome.PACKED);
    }

    /** More crates for stacks that did not fit (estimates were low). Returns what still does not fit. */
    private static List<ItemStack> overflowCrates(Batch b, ServerLevel level, BlockPos source, String blockName,
                                                  List<ItemStack> overflow, List<BlockPos> used,
                                                  HolderLookup.Provider reg) {
        List<ItemStack> left = overflow;
        for (int attempt = 0; attempt < 8 && !left.isEmpty(); attempt++) {
            List<BlockPos> more = Crates.positions(level, source, used.size() + 1, null);
            more.removeAll(used);
            if (more.isEmpty()) {
                break;
            }
            BarrelBlockEntity crate = Crates.place(level, more.get(0), Crates.name(b.t, blockName, source, used.size() + 1,
                    used.size() + 1));
            if (crate == null) {
                break;
            }
            used.add(more.get(0));
            List<Integer> sizes = new ArrayList<>();
            for (ItemStack s : left) {
                sizes.add(estimate(s, reg));
            }
            left = Crates.fill(List.of(crate), left, sizes, ItemStack.EMPTY);
        }
        return left;
    }

    /**
     * Locality (R2 A1 step 3): items that left the handler must be accounted for by a change in this block's own
     * saved data, or in a neighbouring block entity in the same chunk column (double chests). Returns null if
     * local, else the reason.
     */
    @Nullable
    private static String locality(ServerLevel level, BlockPos pos, BlockEntity be, CompoundTag b0,
                                   Map<BlockPos, CompoundTag> neighbours, HolderLookup.Provider reg) {
        boolean selfChanged = !be.saveWithFullMetadata(reg).equals(b0);
        boolean any = selfChanged;
        for (Map.Entry<BlockPos, CompoundTag> n : neighbours.entrySet()) {
            BlockEntity nbe = level.getBlockEntity(n.getKey());
            if (nbe != null && !nbe.saveWithFullMetadata(reg).equals(n.getValue())) {
                if (!Crates.sameColumn(n.getKey(), pos)) {
                    return "spans_chunks";
                }
                any = true;
            }
        }
        return any ? null : "remote_storage";
    }

    private static Map<BlockPos, CompoundTag> neighbourData(ServerLevel level, BlockPos pos, HolderLookup.Provider reg) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (level.isLoaded(n)) {
                BlockEntity nbe = level.getBlockEntity(n);
                if (nbe != null) {
                    out.put(n.immutable(), nbe.saveWithFullMetadata(reg));
                }
            }
        }
        return out;
    }

    /** Puts the original block back with its original data (rollback after drops or a failed crate). */
    static void restore(ServerLevel level, BlockPos pos, BlockState state, CompoundTag b0, HolderLookup.Provider reg) {
        level.setBlock(pos, state, REMOVE_FLAGS);
        BlockEntity restored = level.getBlockEntity(pos);
        if (restored != null) {
            BlockEntities.load(restored, b0, reg);
            restored.setChanged();
        } else {
            MovingDay.LOG.error("Moving Day: could not recreate the block entity at {} during rollback", pos);
        }
    }

    private static void removeCrates(ServerLevel level, List<BlockPos> crates) {
        for (BlockPos cp : crates) {
            level.setBlock(cp, Blocks.AIR.defaultBlockState(), REMOVE_FLAGS);
        }
        crates.clear();
    }

    /** Re-insertion after a failed check left items over: they go into a crate, the block stays (partial). */
    private static Result partial(Batch b, ServerLevel level, BlockPos pos, BlockState state, List<BlockPos> positions,
                                  List<ItemStack> leftovers, String reason) {
        HolderLookup.Provider reg = level.registryAccess();
        BlockPos cp = null;
        for (BlockPos p : positions) {
            if (!p.equals(pos)) {
                cp = p;
                break;
            }
        }
        String blockName = blockName(state.getBlock().asItem());
        List<ItemStack> split = Stacks.split(leftovers);
        BarrelBlockEntity crate = cp == null ? null : Crates.place(level, cp, Crates.name(b.t, blockName, pos, 1, 1));
        List<ItemStack> overflow = split;
        if (crate != null) {
            List<Integer> sizes = new ArrayList<>();
            for (ItemStack x : split) {
                sizes.add(estimate(x, reg));
            }
            overflow = Crates.fill(List.of(crate), split, sizes,
                    Crates.slip(b.t, blockName, dim(level), pos, b.id, split, reg));
            b.crates++;
            b.place("crate", dim(level), cp, Leaving.blockId(state), "partial");
        }
        for (ItemStack o : overflow) {
            Crates.dropGuarded(level, pos.above(), o);
        }
        b.partial++;
        b.place("partial", dim(level), pos, Leaving.blockId(state), reason);
        b.record(Json.obj("type", "block", "dim", dim(level), "pos", posList(pos), "block", Leaving.blockId(state),
                "result", "partial", "reason", reason, "crates", cp == null ? List.of() : List.of(posList(cp)),
                "items", Stacks.multiset(leftovers, reg).total()));
        return new Result(Outcome.PARTIAL, reason);
    }

    // ---------------------------------------------------------------------------------------------------------

    /**
     * A block without a block entity whose entry asks for {@code pack}/{@code seal}: its item (parcelled if the item
     * is leaving) goes into one crate per chunk for the batch.
     */
    private static Result packPlain(Batch b, ServerLevel level, BlockPos pos, BlockState state) {
        HolderLookup.Provider reg = level.registryAccess();
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return leftAndRecord(b, level, pos, state, "no_item");
        }
        long chunkKey = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        BlockPos cratePos = b.plainCrates.get(chunkKey);
        BarrelBlockEntity crate = null;
        if (cratePos != null && level.getBlockEntity(cratePos) instanceof BarrelBlockEntity be && Crates.isCrate(be)
                && freeSlot(be) >= 0) {
            crate = be;
        }
        try (DropWatch watch = DropWatch.begin(level, pos)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), REMOVE_FLAGS);
            if (!watch.drops().isEmpty()) {
                watch.discardDrops();
                level.setBlock(pos, state, REMOVE_FLAGS);
                return leftAndRecord(b, level, pos, state, "drops_on_removal");
            }
            if (crate == null) {
                crate = Crates.place(level, pos, Crates.name(b.t, b.t.get("movingday.crate.blocks"), pos, 1, 1));
                if (crate == null) {
                    level.setBlock(pos, state, REMOVE_FLAGS);
                    return leftAndRecord(b, level, pos, state, "crate_failed");
                }
                cratePos = pos.immutable();
                b.plainCrates.put(chunkKey, cratePos);
                b.crates++;
                b.place("crate", dim(level), cratePos, Leaving.blockId(state), null);
            }
        }
        ItemStack stack = new ItemStack(item);
        String parcelId = null;
        if (Leaving.forItem(b.index, stack) != null) {
            try {
                ItemStack parcel = Parcels.create(b.st, stack, b.id, b.t, true, reg);
                Parcels.Data d = Parcels.read(parcel);
                parcelId = d == null ? null : d.uuid().toString();
                stack = parcel;
            } catch (IOException | RuntimeException ex) {
                MovingDay.LOG.error("Moving Day: cannot write a block parcel at {}; item stored as is", pos, ex);
            }
        }
        int slot = freeSlot(crate);
        crate.setItem(slot, stack);
        List<ItemStack> listed = new ArrayList<>();
        for (int i = 1; i < Crates.SLOTS; i++) {
            if (!crate.getItem(i).isEmpty()) {
                listed.add(crate.getItem(i));
            }
        }
        crate.setItem(0, Crates.slip(b.t, b.t.get("movingday.crate.blocks"), dim(level), cratePos, b.id, listed, reg));
        crate.setChanged();
        b.sealed++;
        b.blocksDone++;
        b.record(Json.obj("type", "block", "dim", dim(level), "pos", posList(pos), "block", Leaving.blockId(state),
                "state", state.toString(), "result", "sealed", "reason", "plain_block",
                "crates", List.of(posList(cratePos)), "parcels", parcelId == null ? List.of() : List.of(parcelId)));
        return new Result(Outcome.SEALED, "plain_block");
    }

    private static int freeSlot(BarrelBlockEntity crate) {
        for (int i = 1; i < Crates.SLOTS; i++) {
            if (crate.getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------------------------------------------------

    /**
     * A block that is not leaving but holds leaving items: those stacks are processed in place (vanilla
     * {@link Container} block entities only; others are listed by scans). Parcels that come out of nested
     * containers go to free slots, then to a crate next to it.
     */
    private static Result itemsInPlace(Batch b, ServerLevel level, BlockPos pos, BlockEntity be) {
        if (!(be instanceof Container container) || b.index.isEmpty()) {
            return Result.of(Outcome.NOTHING);
        }
        HolderLookup.Provider reg = level.registryAccess();
        ItemProcessor proc = new ItemProcessor(b.st, b.index, b.id, b.t, reg, true);
        boolean any = false;
        for (int i = 0; i < container.getContainerSize() && !any; i++) {
            ItemStack s = container.getItem(i);
            any = !s.isEmpty() && proc.process(s, 0).changed(s);
        }
        if (!any) {
            return Result.of(Outcome.NOTHING);
        }
        BlockState state = level.getBlockState(pos);
        if (b.checkPermissions && b.player != null && !Permissions.maySource(b.player, level, pos, state, false)) {
            return Result.left("permission");
        }
        closeMenusNear(level, pos);
        ItemProcessor real = new ItemProcessor(b.st, b.index, b.id, b.t, reg, false);
        List<ItemStack> outside = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (s.isEmpty()) {
                continue;
            }
            ItemProcessor.Out o = real.process(s, 0);
            if (o.changed(s)) {
                container.setItem(i, o.inPlace());
                outside.addAll(o.outside());
            }
        }
        for (int i = 0; i < container.getContainerSize() && !outside.isEmpty(); i++) {
            if (container.getItem(i).isEmpty() && container.canPlaceItem(i, outside.get(0))) {
                container.setItem(i, outside.remove(0));
            }
        }
        container.setChanged();
        BlockPos cp = null;
        if (!outside.isEmpty()) {
            List<BlockPos> ps = Crates.positions(level, pos, 1, null);
            BarrelBlockEntity crate = ps.isEmpty() ? null
                    : Crates.place(level, ps.get(0), Crates.name(b.t, Parcels.name(new ItemStack(state.getBlock().asItem())),
                    pos, 1, 1));
            if (crate != null) {
                cp = ps.get(0);
                List<Integer> sizes = new ArrayList<>();
                for (ItemStack x : outside) {
                    sizes.add(estimate(x, reg));
                }
                outside = Crates.fill(List.of(crate), outside, sizes,
                        Crates.slip(b.t, Parcels.name(new ItemStack(state.getBlock().asItem())), dim(level), pos, b.id,
                                outside, reg));
                b.crates++;
                b.place("crate", dim(level), cp, Leaving.blockId(state), "items");
            }
            for (ItemStack o : outside) {
                Crates.dropGuarded(level, pos, o);
            }
        }
        b.itemParcels += real.parcels;
        b.itemSwaps += real.swaps;
        List<Object> parcelList = new ArrayList<>();
        real.parcelIds.forEach(u -> parcelList.add(u.toString()));
        b.record(Json.obj("type", "block", "dim", dim(level), "pos", posList(pos), "block", Leaving.blockId(state),
                "result", "items_in_place", "parcels", parcelList, "swaps", (long) real.swaps,
                "crates", cp == null ? List.of() : List.of(posList(cp))));
        return Result.of(Outcome.ITEMS_IN_PLACE);
    }

    // ---------------------------------------------------------------------------------------------------------

    static int estimate(ItemStack s, HolderLookup.Provider reg) {
        if (Parcels.isParcel(s)) {
            Parcels.Data d = Parcels.read(s);
            if (d == null) {
                // dry-run placeholder: the stack with its data plus the parcel envelope
                return Stacks.byteSize(s, reg) + PARCEL_OVERHEAD;
            }
            return d.item() == null ? EXTERNAL_PARCEL_BYTES : Nbt.size(d.item()) + PARCEL_OVERHEAD;
        }
        return Stacks.byteSize(s, reg);
    }

    /** Closes open container menus of players near the block (R2 A1 step 0, R8). */
    static void closeMenusNear(ServerLevel level, BlockPos pos) {
        for (ServerPlayer p : level.players()) {
            if (p.containerMenu != p.inventoryMenu && p.blockPosition().distSqr(pos) <= 16 * 16) {
                p.closeContainer();
            }
        }
    }

    private static String blockName(Item item) {
        return Parcels.name(new ItemStack(item));
    }

    static String dim(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static List<Object> posList(BlockPos p) {
        return List.of((long) p.getX(), (long) p.getY(), (long) p.getZ());
    }
}
