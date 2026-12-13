package com.marvvinekk.movingday.testmod.gametest;

import com.marvvinekk.movingday.testmod.TestChestBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodContent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Loader-independent GameTest bodies. Each loader has a thin holder class with the loader's annotations
 * that calls these methods.
 */
public final class SmokeTests {
    private SmokeTests() {
    }

    /** {@code /movingday} exists on the server. */
    public static void commandRegistered(GameTestHelper helper) {
        var root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();
        Check.assertTrue(helper, root.getChild("movingday") != null, "/movingday is not registered");
        helper.succeed();
    }

    /** The testmod's container block works (needed by every packing test). */
    public static void testChestHoldsItems(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, TestmodContent.testChest);
        TestChestBlockEntity chest = (TestChestBlockEntity) helper.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        Check.assertTrue(helper, chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5,
                "test chest did not keep its item");
        helper.succeed();
    }
}
