package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.core.conservation.StackSplitter;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.pack.CratePlanner;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.parcel.Parcels;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import org.jetbrains.annotations.Nullable;

/** Moving Crates (SPEC 3): vanilla barrels, named, slot 0 = packing slip, chained within the chunk column. */
public final class Crates {
    public static final int SLOTS = CratePlanner.BARREL_SLOTS;
    public static final String NAME_PREFIX = "Moving Crate";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
            .withZone(ZoneId.systemDefault());

    private Crates() {
    }

    /**
     * Free positions for {@code count} crates: {@code source} itself first (it becomes air), then air positions in
     * the same chunk column — above, then around at the same height, then below — never outside build height and
     * only in loaded chunks (the source chunk).
     */
    public static List<BlockPos> positions(ServerLevel level, BlockPos source, int count, @Nullable BlockPos sourceItself) {
        List<BlockPos> out = new ArrayList<>();
        if (sourceItself != null) {
            out.add(sourceItself);
        }
        if (out.size() >= count) {
            return out;
        }
        int cx = source.getX() >> 4;
        int cz = source.getZ() >> 4;
        List<BlockPos> candidates = new ArrayList<>();
        for (int dy = 1; dy <= 12; dy++) {
            candidates.add(source.above(dy));
        }
        for (int r = 1; r <= 3; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                        for (int dy = 0; dy <= 2; dy++) {
                            candidates.add(source.offset(dx, dy, dz));
                        }
                    }
                }
            }
        }
        for (int dy = 1; dy <= 6; dy++) {
            candidates.add(source.below(dy));
        }
        for (BlockPos p : candidates) {
            if (out.size() >= count) {
                break;
            }
            if ((p.getX() >> 4) != cx || (p.getZ() >> 4) != cz || level.isOutsideBuildHeight(p) || !level.isLoaded(p)) {
                continue;
            }
            if (level.getBlockState(p).isAir() && !out.contains(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Words in a block id that mark a block which moves items in or out by itself: hoppers, pipes, ducts, conveyors and
     * similar. A plain chest or machine next to a crate does not move anything, so it does not count.
     */
    private static final String[] ITEM_MOVERS = {"hopper", "pipe", "duct", "conduit", "transporter", "tube", "cable",
            "chute", "funnel", "importer", "exporter", "_bus", "conveyor", "belt", "extractor", "transfer"};

    /** True if a hopper or a pipe-like block is next to the position; noted in the report, not a loss. */
    public static boolean hasDrainingNeighbour(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (level.isLoaded(n)) {
                BlockEntity be = level.getBlockEntity(n);
                if (be instanceof HopperBlockEntity) {
                    return true;
                }
                if (be != null && movesItems(level.getBlockState(n).getBlock().getDescriptionId())) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean movesItems(String descriptionId) {
        // "block.<namespace>.<path>": only the path is checked, so a mod's name cannot match by itself.
        String path = descriptionId.substring(descriptionId.lastIndexOf('.') + 1);
        for (String w : ITEM_MOVERS) {
            if (path.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /** Places a named, empty barrel. The name is applied before anything is put in (R2 A16). */
    @Nullable
    public static BarrelBlockEntity place(ServerLevel level, BlockPos pos, String name) {
        BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
        if (!level.setBlock(pos, barrel, Block.UPDATE_ALL)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof BarrelBlockEntity crate)) {
            return null;
        }
        crate.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.literal(name)).build(),
                DataComponentPatch.EMPTY);
        crate.setChanged();
        return crate;
    }

    /** A crate is a barrel whose name starts with the crate prefix of any bundled language (or the English one). */
    public static boolean isCrate(BarrelBlockEntity be) {
        Component name = be.getCustomName();
        if (name == null) {
            return false;
        }
        String s = name.getString();
        if (s.startsWith(NAME_PREFIX)) {
            return true;
        }
        for (String code : Translations.BUNDLED) {
            if (s.startsWith(Translations.forLanguage(code).get("movingday.crate.prefix") + ":")) {
                return true;
            }
        }
        return false;
    }

    /** "Moving Crate: Iron Chest from 10 64 -3 (2/3)" in the actor's language. */
    public static String name(Translations t, String block, BlockPos source, int index, int total) {
        String base = t.get("movingday.crate.prefix") + ": "
                + t.get("movingday.crate.name", block, source.getX() + " " + source.getY() + " " + source.getZ());
        return total > 1 ? base + " (" + index + "/" + total + ")" : base;
    }

    /**
     * Distributes stacks over the crates following {@link CratePlanner} (slot 0 of the first crate = slip, per-crate
     * byte budget). Returns what did not fit (the caller places more crates or, as a last resort, guarded drops).
     */
    public static List<ItemStack> fill(List<BarrelBlockEntity> crates, List<ItemStack> stacks, List<Integer> sizes,
                                       ItemStack slip) {
        List<ItemStack> left = new ArrayList<>();
        List<CratePlanner.Crate> plan = CratePlanner.plan(List.of(), sizes);
        if (!crates.isEmpty() && !slip.isEmpty()) {
            crates.get(0).setItem(0, slip);
        }
        for (int c = 0; c < plan.size(); c++) {
            int slot = c == 0 ? 1 : 0;
            for (int[] e : plan.get(c).stacks()) {
                ItemStack s = stacks.get(-1 - e[0]);
                if (c < crates.size()) {
                    crates.get(c).setItem(slot++, s);
                } else {
                    left.add(s);
                }
            }
        }
        for (BarrelBlockEntity crate : crates) {
            crate.setChanged();
        }
        return left;
    }

    /** Number of crates needed for stacks with known byte sizes (slot 0 = slip). */
    public static int count(List<Integer> sizes) {
        return CratePlanner.plan(List.of(), sizes).size();
    }

    /** Packing slip (R2 A23): written book, title ≤ 32 chars, ≤ 100 pages, resolved. */
    public static ItemStack slip(Translations t, String block, String dimension, BlockPos source, String batch,
                                 List<ItemStack> contents, HolderLookup.Provider registries) {
        List<Filterable<Component>> pages = new ArrayList<>();
        StringBuilder first = new StringBuilder();
        first.append(t.get("movingday.slip.header")).append("\n\n")
                .append(block).append('\n')
                .append(source.getX()).append(' ').append(source.getY()).append(' ').append(source.getZ()).append('\n')
                .append(dimension).append("\n\n")
                .append(t.get("movingday.slip.batch", batch)).append('\n')
                .append(WHEN.format(Instant.now()));
        pages.add(Filterable.passThrough(Component.literal(first.toString())));
        StringBuilder page = new StringBuilder();
        int lines = 0;
        int shown = 0;
        for (ItemStack s : contents) {
            if (pages.size() >= 99) {
                break;
            }
            String line = s.getCount() + "× " + (Parcels.isParcel(s) ? s.getHoverName().getString() : Parcels.name(s));
            if (line.length() > 60) {
                line = line.substring(0, 59) + "…";
            }
            page.append(line).append('\n');
            shown++;
            if (++lines == 10) {
                pages.add(Filterable.passThrough(Component.literal(page.toString())));
                page.setLength(0);
                lines = 0;
            }
        }
        if (shown < contents.size()) {
            page.append(t.get("movingday.slip.more", contents.size() - shown));
        }
        if (page.length() > 0) {
            pages.add(Filterable.passThrough(Component.literal(page.toString())));
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String title = t.get("movingday.slip.title");
        if (title.length() > 32) {
            title = title.substring(0, 32);
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough(title), "Moving Day", 0, pages, true));
        return book;
    }

    /** Last resort, never used for drops: an item entity that cannot burn, explode or despawn. */
    public static void dropGuarded(ServerLevel level, BlockPos pos, ItemStack stack) {
        ItemEntity e = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, stack);
        e.setUnlimitedLifetime();
        e.setPermanentlyInvulnerable(true);
        e.setDeltaMovement(0, 0, 0);
        level.addFreshEntity(e);
    }

    /** Splits stacks for storage (R2 R9). */
    public static List<ItemStack> splitForStorage(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : stacks) {
            for (int n : StackSplitter.split(s.getCount(), s.getMaxStackSize())) {
                out.add(s.copyWithCount(n));
            }
        }
        return out;
    }

    /** True if the chunk holding {@code pos} is the same chunk column as {@code source}. */
    public static boolean sameColumn(BlockPos a, BlockPos b) {
        return (a.getX() >> 4) == (b.getX() >> 4) && (a.getZ() >> 4) == (b.getZ() >> 4);
    }

    static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunkAt(pos);
    }

    static String id(ItemStack s) {
        return Stacks.id(s);
    }
}
