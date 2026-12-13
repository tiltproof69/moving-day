package com.marvvinekk.movingday.scan;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.plan.BlockAction;
import com.marvvinekk.movingday.core.plan.ItemAction;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.pack.BlockPacker;
import com.marvvinekk.movingday.pack.ItemProcessor;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.platform.BlockInventory;
import com.marvvinekk.movingday.service.Leaving;
import com.marvvinekk.movingday.service.ServerState;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Read-only scans (SPEC 4.4). Never changes the world. */
public final class Scanner {
    private final ServerState st;
    private final PlanIndex index;
    private final HolderLookup.Provider registries;
    public final ScanReport report = new ScanReport();
    private final Set<Object> handlers = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<BlockState, Boolean> plainCache = new IdentityHashMap<>();
    private final ItemProcessor dry;

    public Scanner(ServerState st, HolderLookup.Provider registries) {
        this.st = st;
        this.index = st.plans.index();
        this.registries = registries;
        this.dry = new ItemProcessor(st, index, "scan", com.marvvinekk.movingday.core.i18n.Translations.forLanguage(null),
                registries, true);
    }

    // --- inventories -------------------------------------------------------------------------------------------

    public void scanPlayer(ServerPlayer player) {
        String dim = player.level().dimension().identifier().toString();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            scanStack(player.getInventory().getItem(i), dim, player.blockPosition(), 0, null);
        }
        for (int i = 0; i < player.getEnderChestInventory().getContainerSize(); i++) {
            scanStack(player.getEnderChestInventory().getItem(i), dim, player.blockPosition(), 0, null);
        }
        report.parcels = dry.parcels;
        report.swaps = dry.swaps;
    }

    /** Counts one stack and everything nested in it. */
    private void scanStack(ItemStack stack, String dim, BlockPos where, int depth, String insideOf) {
        if (stack.isEmpty() || Parcels.isParcel(stack)) {
            return;
        }
        LeavingEntry e = Leaving.forItem(index, stack);
        if (e != null) {
            ScanReport.Line line = report.line(e.match().toString(), e.removedIn());
            line.items += stack.getCount();
            if (depth == 0) {
                dry.process(stack, 0);
            } else if (insideOf != null) {
                report.cannot("item_storage", Parcels.name(stack) + " ← " + insideOf, dim, where);
            }
            if (e.effectiveItems() == ItemAction.PARCEL || e.effectiveItems() == ItemAction.SWAP) {
                return; // contents travel inside the parcel
            }
        }
        for (String data : Leaving.leavingData(index, stack)) {
            report.cannot("leaving_data", Parcels.name(stack) + " (" + data + ")", dim, where);
        }
        if (depth == 0 && e == null) {
            dry.process(stack, 0);
        }
        if (depth >= ItemProcessor.MAX_DEPTH) {
            return;
        }
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            for (ItemStack inner : container.nonEmptyItemCopyStream().toList()) {
                scanStack(inner, dim, where, depth + 1, null);
            }
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            for (ItemStack inner : bundle.itemCopyStream().toList()) {
                scanStack(inner, dim, where, depth + 1, null);
            }
        }
        if (container == null && bundle == null) {
            List<ItemStack> own = MovingDay.platform().itemInventoryContents(stack);
            if (own != null) {
                for (ItemStack inner : own) {
                    scanStack(inner, dim, where, depth + 1, Parcels.name(stack));
                }
            }
        }
    }

    // --- areas -------------------------------------------------------------------------------------------------

    /** Positions in a loaded chunk that a pack job must visit: block entities and leaving plain blocks. */
    public static void candidates(ServerState st, LevelChunk chunk, Predicate<BlockPos> inArea, boolean plain,
                                  Map<BlockState, Boolean> cache, Consumer<BlockPos> out) {
        PlanIndex index = st.plans.index();
        for (BlockPos p : List.copyOf(chunk.getBlockEntities().keySet())) {
            if (inArea.test(p)) {
                out.accept(p);
            }
        }
        if (!plain) {
            return;
        }
        Predicate<BlockState> wanted = s -> cache.computeIfAbsent(s, k -> {
            if (k.hasBlockEntity()) {
                return false;
            }
            LeavingEntry e = Leaving.forBlock(index, k);
            return e != null;
        });
        LevelChunkSection[] sections = chunk.getSections();
        int minY = chunk.getMinY();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(wanted)) {
                continue;
            }
            int baseY = minY + i * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (wanted.test(section.getBlockState(x, y, z))) {
                            m.set(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z);
                            if (inArea.test(m)) {
                                out.accept(m.immutable());
                            }
                        }
                    }
                }
            }
        }
    }

    public void scanChunk(ServerLevel level, LevelChunk chunk, Predicate<BlockPos> inArea) {
        report.chunks++;
        candidates(st, chunk, inArea, true, plainCache, p -> scanBlock(level, p));
    }

    public void scanEntities(List<? extends Entity> entities) {
        for (Entity e : entities) {
            LeavingEntry entry = Leaving.forEntity(index, e);
            if (entry != null) {
                report.line(entry.match().toString(), entry.removedIn()).entities++;
                report.cannot("entity", e.getName().getString(), e.level().dimension().identifier().toString(),
                        e.blockPosition());
            }
        }
    }

    public void scanBlock(ServerLevel level, BlockPos pos) {
        String dim = level.dimension().identifier().toString();
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        LeavingEntry entry = Leaving.forBlock(index, state);
        BlockInventory inv = be == null ? null : BlockPacker.resolve(level, pos, state, be);
        List<ItemStack> contents = inv == null ? List.of() : inv.contents();
        if (entry == null) {
            if (be == null || contents.isEmpty()) {
                return;
            }
            boolean any = false;
            for (ItemStack s : contents) {
                LeavingEntry ie = Leaving.forItem(index, s);
                if (ie != null) {
                    any = true;
                    report.line(ie.match().toString(), ie.removedIn()).items += s.getCount();
                }
                for (String data : Leaving.leavingData(index, s)) {
                    report.cannot("leaving_data", Parcels.name(s) + " (" + data + ")", dim, pos);
                }
            }
            if (any) {
                if (be instanceof Container) {
                    report.containersWithItems++;
                    for (ItemStack s : contents) {
                        dry.process(s, 0);
                    }
                    report.parcels = dry.parcels;
                    report.swaps = dry.swaps;
                } else {
                    report.cannot("handler_items", Parcels.name(new ItemStack(state.getBlock().asItem())), dim, pos);
                }
            }
            return;
        }
        ScanReport.Line line = report.line(entry.match().toString(), entry.removedIn());
        BlockAction action = entry.effectiveBlocks(be != null);
        String blockName = Parcels.name(new ItemStack(state.getBlock().asItem()));
        if (action == BlockAction.WARN) {
            line.warnBlocks++;
            line.example(dim, pos);
            return;
        }
        if (be == null || action == BlockAction.SEAL) {
            line.sealBlocks++;
            report.blocksSeal++;
            line.example(dim, pos);
            if (be != null) {
                report.cannot("sealed_plan", blockName, dim, pos);
            }
            return;
        }
        if (inv == null) {
            line.sealBlocks++;
            report.blocksSeal++;
            report.cannot("no_interface", blockName, dim, pos);
            return;
        }
        if (!handlers.add(inv.identity())) {
            line.sealBlocks++;
            report.blocksSeal++;
            report.cannot("shared", blockName, dim, pos);
            return;
        }
        line.packBlocks++;
        report.blocksPack++;
        line.example(dim, pos);
        for (ItemStack s : contents) {
            line.itemsInBlocks += s.getCount();
            for (String data : Leaving.leavingData(index, s)) {
                report.cannot("leaving_data", Parcels.name(s) + " (" + data + ")", dim, pos);
            }
            dry.process(s, 0);
        }
        report.parcels = dry.parcels;
        report.swaps = dry.swaps;
        if (MovingDay.platform().hasFluidOrEnergy(level, pos, state, be)) {
            report.cannot("fluid_energy", blockName, dim, pos);
        }
    }

    static String id(ItemStack s) {
        return Stacks.id(s);
    }
}
