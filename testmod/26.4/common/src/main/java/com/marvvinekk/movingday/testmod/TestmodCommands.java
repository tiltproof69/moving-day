package com.marvvinekk.movingday.testmod;

import com.marvvinekk.movingday.core.io.Hashing;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.pack.Crates;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.service.ServerState;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.IntegerArgument;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Commands for the crash harness (tools/crash-harness), run over RCON on a dev server with the testmod:
 * {@code /mdtest populate <n>} builds a field of filled leaving blocks in force-loaded chunks;
 * {@code /mdtest count} prints the item multiset of that field (crates, parcels resolved, block contents, item
 * entities) so totals can be compared across kills and restarts.
 */
public final class TestmodCommands {
    /** Field origin on a default flat world (air starts at y = -60). */
    public static final BlockPos ORIGIN = new BlockPos(0, -60, 0);
    public static final int SPACING = 3;
    public static final int ROW = 24;

    private static final Item[] LOOT = {Items.DIAMOND, Items.IRON_INGOT, Items.GOLD_INGOT, Items.COAL, Items.REDSTONE,
            Items.OAK_LOG, Items.COBBLESTONE, Items.DIRT, Items.APPLE, Items.BREAD, Items.ARROW, Items.ENDER_PEARL,
            Items.STRING, Items.BONE, Items.GUNPOWDER, Items.TORCH, Items.GLASS, Items.EMERALD, Items.LAPIS_LAZULI,
            Items.QUARTZ};

    private TestmodCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mdtest").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("populate").then(Commands.argument("count", IntegerArgument.integer(1, 2000))
                        .executes(c -> populate(c.getSource(), IntegerArgument.getInteger(c, "count")))))
                .then(Commands.literal("count").executes(c -> count(c.getSource()))));
    }

    static List<BlockPos> field(int n) {
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(ORIGIN.offset((i % ROW) * SPACING, 0, (i / ROW) * SPACING));
        }
        return out;
    }

    private static int populate(CommandSourceStack s, int n) {
        ServerLevel level = s.getServer().overworld();
        Random rnd = new Random(42);
        List<BlockPos> field = field(n);
        // once per chunk: setChunkForced calls setDirty(changed), so repeating it for a forced chunk clears the
        // dirty flag and the forced-chunk list would never be saved
        java.util.Set<Long> chunks = new java.util.LinkedHashSet<>();
        for (BlockPos p : field) {
            chunks.add(ChunkPos.pack(p.getX() >> 4, p.getZ() >> 4));
        }
        for (long c : chunks) {
            level.setChunkForced(ChunkPos.getX(c), ChunkPos.getZ(c), true);
        }
        int machines = 0;
        for (int i = 0; i < field.size(); i++) {
            BlockPos p = field.get(i);
            if (i % 10 == 9) {
                level.setBlockAndUpdate(p, TestmodContent.machine.defaultBlockState());
                if (level.getBlockEntity(p) instanceof MachineBlockEntity m) {
                    m.inv.setItem(0, new ItemStack(LOOT[rnd.nextInt(LOOT.length)], 1 + rnd.nextInt(32)));
                    m.inv.setItem(1, new ItemStack(LOOT[rnd.nextInt(LOOT.length)], 1 + rnd.nextInt(16)));
                    m.inv.setItem(MachineBlockEntity.LOCKED_SLOT, new ItemStack(Items.DIAMOND, 1 + rnd.nextInt(3)));
                    machines++;
                }
                continue;
            }
            level.setBlockAndUpdate(p, TestmodContent.testChest.defaultBlockState());
            if (level.getBlockEntity(p) instanceof TestChestBlockEntity chest) {
                int stacks = 3 + rnd.nextInt(24);
                for (int k = 0; k < stacks; k++) {
                    Item item = LOOT[rnd.nextInt(LOOT.length)];
                    chest.setItem(k, new ItemStack(item, 1 + rnd.nextInt(new ItemStack(item).getMaxStackSize())));
                }
                if (rnd.nextInt(4) == 0) {
                    ItemStack g = new ItemStack(TestmodContent.gadget);
                    g.set(TestmodContent.charge, rnd.nextInt(100));
                    if (rnd.nextInt(3) == 0) {
                        CompoundTag big = new CompoundTag();
                        big.putString("blob", "y".repeat(20_000 + rnd.nextInt(20_000)));
                        g.set(DataComponents.CUSTOM_DATA, CustomData.of(big));
                    }
                    chest.setItem(26, g);
                }
            }
        }
        int fm = machines;
        s.sendSuccess(() -> Component.literal("MDTEST populated " + field.size() + " (machines " + fm + ")"), false);
        return field.size();
    }

    private static int count(CommandSourceStack s) {
        ServerState st = ServerState.get();
        ServerLevel level = s.getServer().overworld();
        HolderLookup.Provider reg = level.registryAccess();
        Map<String, Long> counts = new TreeMap<>();
        int[] stats = new int[4]; // leaving blocks, crates, unreadable parcels, unloaded chunks
        for (long chunk : level.getForceLoadedChunks()) {
            LevelChunk c = level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
            if (c == null) {
                stats[3]++;
                continue;
            }
            for (BlockEntity be : c.getBlockEntities().values()) {
                if (be instanceof BarrelBlockEntity barrel && Crates.isCrate(barrel)) {
                    stats[1]++;
                    for (int i = 0; i < barrel.getContainerSize(); i++) {
                        ItemStack it = barrel.getItem(i);
                        if (!it.is(Items.WRITTEN_BOOK)) {
                            add(st, counts, stats, it, reg, 0);
                        }
                    }
                } else if (be instanceof TestChestBlockEntity chest) {
                    stats[0]++;
                    add(st, counts, stats, new ItemStack(be.getBlockState().getBlock().asItem()), reg, 0);
                    for (int i = 0; i < chest.getContainerSize(); i++) {
                        add(st, counts, stats, chest.getItem(i), reg, 0);
                    }
                } else if (be instanceof MachineBlockEntity m) {
                    stats[0]++;
                    add(st, counts, stats, new ItemStack(TestmodContent.machine), reg, 0);
                    for (int i = 0; i < m.inv.getContainerSize(); i++) {
                        add(st, counts, stats, m.inv.getItem(i), reg, 0);
                    }
                } else if (be instanceof Container other) {
                    for (int i = 0; i < other.getContainerSize(); i++) {
                        add(st, counts, stats, other.getItem(i), reg, 0);
                    }
                }
            }
        }
        for (Entity e : level.getAllEntities()) {
            if (e instanceof ItemEntity item) {
                add(st, counts, stats, item.getItem(), reg, 0);
            }
        }
        long total = 0;
        StringBuilder canon = new StringBuilder();
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            total += e.getValue();
            canon.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        String line = "MDTEST count total=" + total + " kinds=" + counts.size() + " leaving=" + stats[0] + " crates=" + stats[1]
                + " unreadable=" + stats[2] + " unloaded=" + stats[3] + " hash=" + Hashing.sha256(canon.toString()).substring(0, 16);
        s.sendSuccess(() -> Component.literal(line), false);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /** Counts a stack: parcels are resolved, block items and containers are opened recursively. */
    private static void add(ServerState st, Map<String, Long> counts, int[] stats, ItemStack stack,
                            HolderLookup.Provider reg, int depth) {
        if (stack.isEmpty() || depth > 8) {
            return;
        }
        if (Parcels.isParcel(stack)) {
            Stacks.Decoded d = Parcels.peek(st, stack, reg);
            if (!d.ok()) {
                stats[2]++;
                counts.merge("unreadable-parcel", 1L, Long::sum);
                return;
            }
            add(st, counts, stats, d.stack(), reg, depth + 1);
            return;
        }
        counts.merge(Stacks.id(stack) + componentsKey(stack), (long) stack.getCount(), Long::sum);
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null) {
            for (ItemStack inner : contents.nonEmptyItemCopyStream().toList()) {
                add(st, counts, stats, inner, reg, depth + 1);
            }
        }
        var be = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (be != null) {
            ListTag items = be.copyTagWithoutId().getListOrEmpty("Items");
            for (int i = 0; i < items.size(); i++) {
                CompoundTag item = items.getCompoundOrEmpty(i);
                add(st, counts, stats, ItemStack.OPTIONAL_CODEC.parse(reg.createSerializationContext(NbtOps.INSTANCE), item)
                        .result().orElse(ItemStack.EMPTY), reg, depth + 1);
            }
        }
    }

    /** Distinguishes stacks by their user-visible data (gadget charge, blob size), not by container contents. */
    private static String componentsKey(ItemStack stack) {
        StringBuilder k = new StringBuilder();
        Integer charge = stack.get(TestmodContent.charge);
        if (charge != null && stack.is(TestmodContent.gadget)) {
            k.append("{charge=").append(charge);
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if (cd != null) {
                k.append(",blob=").append(cd.copyTag().getStringOr("blob", "").length());
            }
            k.append('}');
        }
        return k.toString();
    }
}
