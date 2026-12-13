package com.marvvinekk.movingday.testmod.gametest;

import com.marvvinekk.movingday.core.conservation.Multiset;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.parcel.ParcelLedger;
import com.marvvinekk.movingday.core.parcel.ParcelState;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.Match;
import com.marvvinekk.movingday.core.plan.PlanReader;
import com.marvvinekk.movingday.mc.NestedItems;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.pack.Batch;
import com.marvvinekk.movingday.pack.BlockPacker;
import com.marvvinekk.movingday.pack.Crates;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.service.Leaving;
import com.marvvinekk.movingday.service.ServerState;
import com.marvvinekk.movingday.testmod.MachineBlockEntity;
import com.marvvinekk.movingday.testmod.SharedBlockEntity;
import com.marvvinekk.movingday.testmod.TestChestBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodContent;
import java.util.ArrayList;
import java.util.List;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Packing GameTests (SPEC 8). Loader-independent bodies; each loader has a holder with its own annotations.
 * Every test uses the same test plan (it is global): the testmod is leaving, {@code old_ingot} is swapped for
 * iron, and the {@code #movingday_testmod:leaving} tag is warn-only.
 */
public final class PackTests {
    static final String PLAN = """
            {
              "leaving": [
                {"match": "mod:movingday_testmod", "removedIn": "2.0.0", "blocks": "pack", "items": "parcel"},
                {"match": "item:movingday_testmod:old_ingot", "items": "swap", "replacement": "minecraft:iron_ingot"},
                {"match": "tag:movingday_testmod:leaving", "blocks": "warn"}
              ]
            }
            """;
    static final BlockPos SOURCE = new BlockPos(3, 1, 3);

    private PackTests() {
    }

    static ServerState state() {
        ServerState st = ServerState.get();
        if (st.plans.effective().leaving().size() != 3) {
            PlanReader.Result r = PlanReader.read(PLAN, "gametest");
            if (r.hasErrors()) {
                throw new IllegalStateException("test plan invalid: " + r.problems());
            }
            st.plans.setTestOverride(r.plan());
        }
        return st;
    }

    static Translations en() {
        return Translations.forLanguage("en_us");
    }

    /** 1.19.2: {@code GameTestHelper.getBlockEntity} is not generic. */
    @SuppressWarnings("unchecked")
    static <T extends BlockEntity> T be(GameTestHelper h, BlockPos pos) {
        return (T) h.getBlockEntity(pos);
    }

    /**
     * A mock player whose connection swallows packets (embedded channel). 1.19.2: {@code PlayerList.placeNewPlayer}
     * reads the profile cache, which the GameTest server does not have, so the player only gets a connection and is
     * placed in the level directly (it is not in the player list).
     */
    static ServerPlayer mockPlayer(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-mock-player"), null);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player);
        level.addNewPlayer(player);
        return player;
    }

    /** 1.19.2: {@code GameTestHelper.getBounds} is private; the "empty" template is 8x8x8. */
    static AABB bounds(GameTestHelper h) {
        return new AABB(h.absolutePos(BlockPos.ZERO)).minmax(new AABB(h.absolutePos(new BlockPos(7, 7, 7))));
    }

    static RegistryAccess reg(GameTestHelper h) {
        return h.getLevel().registryAccess();
    }

    static BlockPacker.Result pack(GameTestHelper h, BlockPos rel) {
        ServerState st = state();
        Batch b = new Batch(st, "gametest", null, "gametest", false, en());
        try {
            return BlockPacker.pack(b, h.getLevel(), h.absolutePos(rel));
        } finally {
            b.finish();
        }
    }

    /** All crates inside the test area (crates go to the source position first, then straight up). */
    static List<BarrelBlockEntity> crates(GameTestHelper h) {
        List<BarrelBlockEntity> out = new ArrayList<>();
        AABB box = bounds(h);
        ServerLevel level = h.getLevel();
        for (BlockPos p : BlockPos.betweenClosed((int) box.minX, (int) box.minY, (int) box.minZ,
                (int) box.maxX, (int) box.maxY + 12, (int) box.maxZ)) {
            if (level.getBlockEntity(p) instanceof BarrelBlockEntity barrel && Crates.isCrate(barrel)) {
                out.add(barrel);
            }
        }
        return out;
    }

    /** Crate contents without packing slips. */
    static List<ItemStack> crateItems(List<BarrelBlockEntity> crates) {
        List<ItemStack> out = new ArrayList<>();
        for (BarrelBlockEntity c : crates) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (!s.isEmpty() && !s.is(Items.WRITTEN_BOOK)) {
                    out.add(s.copy());
                }
            }
        }
        return out;
    }

    static List<ItemStack> withoutParcels(List<ItemStack> items) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : items) {
            if (!Parcels.isParcel(s)) {
                out.add(s);
            }
        }
        return out;
    }

    static ItemStack parcelOf(List<ItemStack> items, String id) {
        for (ItemStack s : items) {
            Parcels.Data d = Parcels.read(s);
            if (d != null && d.id().equals(id)) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    static List<ItemStack> contents(net.minecraft.world.Container c) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (!c.getItem(i).isEmpty()) {
                out.add(c.getItem(i).copy());
            }
        }
        return out;
    }

    static void noItemEntities(GameTestHelper h) {
        List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, bounds(h).inflate(3));
        Check.assertTrue(h, items.isEmpty(), "item entities were spilled: " + items);
    }

    static ItemStack gadget(int charge) {
        ItemStack g = new ItemStack(TestmodContent.gadget);
        TestmodContent.setCharge(g, charge);
        return g;
    }

    // ---------------------------------------------------------------------------------------------------------

    /** A filled container: crate contents equal the snapshot, the block itself is parcelled. */
    public static void packFilledContainer(GameTestHelper h) {
        h.setBlock(SOURCE, TestmodContent.testChest);
        TestChestBlockEntity chest = be(h, SOURCE);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 10));
        chest.setItem(5, new ItemStack(Items.DIRT, 64));
        ItemStack named = new ItemStack(Items.NAME_TAG);
        named.setHoverName(Component.literal("Rex"));
        chest.setItem(9, named);
        Multiset snapshot = Stacks.multiset(contents(chest), reg(h));

        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.PACKED, "outcome " + r);
        List<ItemStack> inCrates = crateItems(crates(h));
        Multiset got = Stacks.multiset(withoutParcels(inCrates), reg(h));
        Check.assertTrue(h, got.equals(snapshot), "crate contents " + got + " != snapshot " + snapshot);
        Check.assertTrue(h, !parcelOf(inCrates, "movingday_testmod:test_chest").isEmpty(), "no parcel for the chest block");
        noItemEntities(h);
        h.succeed();
    }

    /** A machine slot that cannot be extracted stays inside the block parcel; conservation holds. */
    public static void machineLockedSlot(GameTestHelper h) {
        h.setBlock(SOURCE, TestmodContent.machine);
        MachineBlockEntity m = be(h, SOURCE);
        m.inv.setItem(0, new ItemStack(Items.IRON_ORE, 10));
        m.inv.setItem(1, new ItemStack(Items.IRON_INGOT, 5));
        m.inv.setItem(MachineBlockEntity.LOCKED_SLOT, new ItemStack(Items.DIAMOND, 1));

        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.PACKED, "outcome " + r);
        List<ItemStack> inCrates = crateItems(crates(h));
        Multiset loose = Stacks.multiset(withoutParcels(inCrates), reg(h));
        Multiset expected = Stacks.multiset(List.of(new ItemStack(Items.IRON_ORE, 10), new ItemStack(Items.IRON_INGOT, 5)), reg(h));
        Check.assertTrue(h, loose.equals(expected), "loose items " + loose);
        ItemStack parcel = parcelOf(inCrates, "movingday_testmod:machine");
        Check.assertTrue(h, !parcel.isEmpty(), "no block parcel for the machine");
        Parcels.Opened o = Parcels.open(state(), parcel, reg(h));
        Check.assertTrue(h, o.ok(), "block parcel did not open: " + o.messageKey());
        CompoundTag data = o.stack().getTagElement("BlockEntityTag");
        Check.assertTrue(h, data != null && data.toString().contains("minecraft:diamond")
                && !data.toString().contains("iron_ore"), "locked slot not kept in the block: " + data);
        noItemEntities(h);
        h.succeed();
    }

    /** A block that spills on removal is put back exactly; nothing is duplicated. */
    public static void dropsOnRemovalRollsBack(GameTestHelper h) {
        h.setBlock(SOURCE, TestmodContent.dropperChest);
        TestChestBlockEntity chest = be(h, SOURCE);
        chest.setItem(3, new ItemStack(Items.DIAMOND, 3));

        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.LEFT, "outcome " + r);
        h.assertBlockPresent(TestmodContent.dropperChest, SOURCE);
        TestChestBlockEntity after = be(h, SOURCE);
        Check.assertTrue(h, after.getItem(3).is(Items.DIAMOND) && after.getItem(3).getCount() == 3, "contents not restored");
        Check.assertTrue(h, crates(h).isEmpty(), "crates were left behind");
        noItemEntities(h);
        h.succeed();
    }

    /** Storage that lives outside the block entities is never emptied: every part is sealed. */
    public static void sharedHandlerSealed(GameTestHelper h) {
        SharedBlockEntity.SHARED.clearContent();
        SharedBlockEntity.SHARED.setItem(0, new ItemStack(Items.DIAMOND, 5));
        BlockPos a = new BlockPos(2, 1, 3);
        BlockPos b = new BlockPos(5, 1, 3);
        h.setBlock(a, TestmodContent.shared);
        h.setBlock(b, TestmodContent.shared);
        ServerState st = state();
        Batch batch = new Batch(st, "gametest", null, "gametest", false, en());
        BlockPacker.Result ra;
        BlockPacker.Result rb;
        try {
            ra = BlockPacker.pack(batch, h.getLevel(), h.absolutePos(a));
            rb = BlockPacker.pack(batch, h.getLevel(), h.absolutePos(b));
        } finally {
            batch.finish();
        }
        Check.assertTrue(h, ra.outcome() == BlockPacker.Outcome.SEALED, "first part " + ra);
        Check.assertTrue(h, rb.outcome() == BlockPacker.Outcome.SEALED, "second part " + rb);
        ItemStack left = SharedBlockEntity.SHARED.getItem(0);
        Check.assertTrue(h, left.is(Items.DIAMOND) && left.getCount() == 5, "shared storage changed: " + left);
        noItemEntities(h);
        h.succeed();
    }

    /** A leaving item inside a shulker box inside a vanilla chest is parcelled; the parcel comes out of the shulker
     * into a free slot of the chest (parcels are never written into nested containers). */
    public static void nestedShulker(GameTestHelper h) {
        h.setBlock(SOURCE, Blocks.CHEST);
        ChestBlockEntity chest = be(h, SOURCE);
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        ListTag nested = new ListTag();
        CompoundTag first = gadget(7).save(new CompoundTag());
        first.putByte("Slot", (byte) 0);
        nested.add(first);
        CompoundTag second = new ItemStack(Items.APPLE, 3).save(new CompoundTag());
        second.putByte("Slot", (byte) 1);
        nested.add(second);
        NestedItems.setContainerList(shulker, nested);
        chest.setItem(0, shulker);

        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.ITEMS_IN_PLACE, "outcome " + r);
        ChestBlockEntity after = be(h, SOURCE);
        ListTag inner = NestedItems.containerList(after.getItem(0));
        Check.assertTrue(h, inner != null, "shulker lost its contents");
        List<ItemStack> list = NestedItems.stacks(inner);
        Check.assertTrue(h, list.stream().noneMatch(s -> s.is(TestmodContent.gadget) || Parcels.isParcel(s)), "gadget still nested: " + list);
        Check.assertTrue(h, !parcelOf(contents(after), "movingday_testmod:gadget").isEmpty(), "gadget parcel not in the chest: " + contents(after));
        Check.assertTrue(h, list.stream().anyMatch(s -> s.is(Items.APPLE) && s.getCount() == 3), "apples changed: " + list);
        h.succeed();
    }

    /** More stacks than one crate holds: further crates in the same chunk column, totals unchanged. */
    public static void overflowChaining(GameTestHelper h) {
        Item[] kinds = {Items.STONE, Items.GRANITE, Items.DIORITE, Items.ANDESITE, Items.DIRT, Items.COBBLESTONE,
                Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS, Items.SAND, Items.GRAVEL, Items.GOLD_ORE,
                Items.IRON_ORE, Items.COAL_ORE, Items.OAK_LOG, Items.SPRUCE_LOG, Items.GLASS, Items.LAPIS_BLOCK,
                Items.SANDSTONE, Items.WHITE_WOOL, Items.GOLD_BLOCK, Items.IRON_BLOCK, Items.BRICKS, Items.TNT,
                Items.BOOKSHELF, Items.OBSIDIAN, Items.TORCH};
        h.setBlock(SOURCE, TestmodContent.testChest);
        TestChestBlockEntity chest = be(h, SOURCE);
        for (int i = 0; i < kinds.length; i++) {
            chest.setItem(i, new ItemStack(kinds[i], 32));
        }
        Multiset snapshot = Stacks.multiset(contents(chest), reg(h));

        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.PACKED, "outcome " + r);
        List<BarrelBlockEntity> crates = crates(h);
        Check.assertTrue(h, crates.size() >= 2, "expected chained crates, got " + crates.size());
        ChunkPos column = new ChunkPos(h.absolutePos(SOURCE));
        for (BarrelBlockEntity c : crates) {
            Check.assertTrue(h, new ChunkPos(c.getBlockPos()).equals(column), "crate outside the chunk column: " + c.getBlockPos());
        }
        Multiset got = Stacks.multiset(withoutParcels(crateItems(crates)), reg(h));
        Check.assertTrue(h, got.equals(snapshot), "totals changed: " + got.minusPositive(snapshot) + " / " + snapshot.minusPositive(got));
        noItemEntities(h);
        h.succeed();
    }

    /** Parcel → unpack gives the identical stack back. */
    public static void parcelRoundTrip(GameTestHelper h) throws Exception {
        ServerState st = state();
        ItemStack original = gadget(7);
        original.setHoverName(Component.literal("Gizmo"));
        ItemStack parcel = Parcels.create(st, original.copy(), "gametest", en(), false, reg(h));
        Check.assertTrue(h, Parcels.isParcel(parcel), "not a parcel");
        Parcels.Opened o = Parcels.open(st, parcel, reg(h));
        Check.assertTrue(h, o.ok(), "open failed: " + o.messageKey());
        Check.assertTrue(h, ItemStack.isSameItemSameTags(o.stack(), original) && o.stack().getCount() == original.getCount(),
                "round trip changed the stack: " + o.stack());
        h.succeed();
    }

    /** Strict decoding refuses what lenient decoding would silently drop. */
    public static void strictDecodeRefuses(GameTestHelper h) {
        int dv = Stacks.currentDataVersion();
        CompoundTag good = Stacks.save(gadget(3), reg(h));
        Check.assertTrue(h, Stacks.decodeStrict(good.copy(), dv, reg(h)).error() == null, "valid stack refused");

        CompoundTag unknownItem = good.copy();
        unknownItem.putString("id", "movingday_testmod:no_such_item");
        Check.assertTrue(h, Stacks.decodeStrict(unknownItem, dv, reg(h)).error() != null, "unknown item accepted");

        // 1.19.2 (R2 A7): ItemStack.of silently turns a missing or zero count into air; strict decoding refuses it.
        CompoundTag noCount = good.copy();
        noCount.remove("Count");
        Check.assertTrue(h, Stacks.decodeStrict(noCount, dv, reg(h)).error() != null, "stack without a count accepted");
        CompoundTag zeroCount = good.copy();
        zeroCount.putByte("Count", (byte) 0);
        Check.assertTrue(h, Stacks.decodeStrict(zeroCount, dv, reg(h)).error() != null, "zero count accepted");

        Check.assertTrue(h, Stacks.decodeStrict(good.copy(), dv + 1, reg(h)).error() != null, "newer data version accepted");
        h.succeed();
    }

    /** Opening is two-phase: a copy is refused while the open is pending and after it is confirmed. */
    public static void twoPhaseOpenAndCreativeCopy(GameTestHelper h) throws Exception {
        ServerState st = state();
        ItemStack parcel = Parcels.create(st, gadget(1), "gametest", en(), false, reg(h));
        ItemStack copy = parcel.copy();
        Parcels.Data d = Parcels.read(parcel);
        Parcels.Opened first = Parcels.open(st, parcel, reg(h));
        Check.assertTrue(h, first.ok(), "first open failed: " + first.messageKey());
        Check.assertTrue(h, st.ledger.get(d.uuid()).state() == ParcelState.OPENING, "not OPENING after open");
        Parcels.Opened again = Parcels.open(st, copy, reg(h));
        Check.assertTrue(h, !again.ok() && again.messageKey().equals("movingday.unpack.opening"), "copy opened while pending");
        st.onWorldSaved(false);
        st.onWorldSaved(false);
        ParcelLedger.Entry e = st.ledger.get(d.uuid());
        Check.assertTrue(h, e.state() == ParcelState.OPENED, "not OPENED after two saves: " + e.state());
        Parcels.Opened late = Parcels.open(st, copy, reg(h));
        Check.assertTrue(h, !late.ok() && late.messageKey().equals("movingday.unpack.opened"), "copy opened after confirm");
        h.succeed();
    }

    /** Swap replaces the item in place (count kept). */
    public static void swapInPlace(GameTestHelper h) {
        h.setBlock(SOURCE, Blocks.CHEST);
        ChestBlockEntity chest = be(h, SOURCE);
        chest.setItem(4, new ItemStack(TestmodContent.oldIngot, 10));
        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.ITEMS_IN_PLACE, "outcome " + r);
        ChestBlockEntity after = be(h, SOURCE);
        Check.assertTrue(h, after.getItem(4).is(Items.IRON_INGOT) && after.getItem(4).getCount() == 10,
                "not swapped: " + after.getItem(4));
        h.succeed();
    }

    /** A player who may not break the block cannot pack it. */
    public static void permissionRefusal(GameTestHelper h) {
        h.setBlock(SOURCE, TestmodContent.testChest);
        TestChestBlockEntity chest = be(h, SOURCE);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 2));
        ServerPlayer player = mockPlayer(h);
        try {
            player.setGameMode(GameType.ADVENTURE);
            ServerState st = state();
            Batch b = new Batch(st, "gametest", player, "mock", true, en());
            BlockPacker.Result r;
            try {
                r = BlockPacker.pack(b, h.getLevel(), h.absolutePos(SOURCE));
            } finally {
                b.finish();
            }
            Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.LEFT && "permission".equals(r.reason()), "outcome " + r);
            h.assertBlockPresent(TestmodContent.testChest, SOURCE);
            TestChestBlockEntity after = be(h, SOURCE);
            Check.assertTrue(h, after.getItem(0).getCount() == 2, "contents changed");
        } finally {
            h.getLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    /** A payload over the inline limit goes to the payload store and still round-trips. */
    public static void bigPayloadStore(GameTestHelper h) throws Exception {
        ServerState st = state();
        ItemStack big = gadget(9);
        big.getOrCreateTag().putString("blob", "x".repeat(40_000));
        ItemStack parcel = Parcels.create(st, big.copy(), "gametest", en(), false, reg(h));
        Parcels.Data d = Parcels.read(parcel);
        Check.assertTrue(h, d.item() == null, "big payload was stored inline");
        Check.assertTrue(h, st.store.exists(d.uuid()), "payload file missing");
        Parcels.Opened o = Parcels.open(st, parcel, reg(h));
        Check.assertTrue(h, o.ok() && ItemStack.isSameItemSameTags(o.stack(), big), "big payload round trip failed");
        h.succeed();
    }

    /** Oversized stacks are split to at most min(max stack size, 64) per slot; totals unchanged. */
    public static void countSplitting(GameTestHelper h) {
        h.setBlock(SOURCE, TestmodContent.testChest);
        TestChestBlockEntity chest = be(h, SOURCE);
        chest.forceItem(0, new ItemStack(Items.DIAMOND, 99));
        chest.forceItem(1, new ItemStack(Items.ENDER_PEARL, 40));
        Check.assertTrue(h, chest.getItem(0).getCount() == 99, "oversized stack not set up");
        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.PACKED, "outcome " + r);
        int diamonds = 0;
        int pearls = 0;
        for (ItemStack s : withoutParcels(crateItems(crates(h)))) {
            Check.assertTrue(h, s.getCount() <= Math.min(s.getMaxStackSize(), 64), "oversized stack in crate: " + s);
            diamonds += s.is(Items.DIAMOND) ? s.getCount() : 0;
            pearls += s.is(Items.ENDER_PEARL) ? s.getCount() : 0;
        }
        Check.assertTrue(h, diamonds == 99 && pearls == 40, "totals changed: " + diamonds + " diamonds, " + pearls + " pearls");
        h.succeed();
    }

    /** The tag entry is more specific than the mod entry: warn only, the block stays. */
    public static void tagEntryWins(GameTestHelper h) {
        ServerState st = state();
        h.setBlock(SOURCE, TestmodContent.taggedBlock);
        LeavingEntry e = Leaving.forBlock(st.plans.index(), h.getLevel().getBlockState(h.absolutePos(SOURCE)));
        Check.assertTrue(h, e != null && e.match().kind() == Match.Kind.TAG, "tag entry not chosen: " + e);
        BlockPacker.Result r = pack(h, SOURCE);
        Check.assertTrue(h, r.outcome() == BlockPacker.Outcome.WARN_ONLY, "outcome " + r);
        h.assertBlockPresent(TestmodContent.taggedBlock, SOURCE);
        h.succeed();
    }
}
