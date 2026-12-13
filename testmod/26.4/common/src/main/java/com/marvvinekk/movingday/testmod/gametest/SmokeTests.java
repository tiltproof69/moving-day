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
        // 26.4 has no public dispatcher: parse through the server tree, which also proves every node's
        // requirement is a PermissionProviderCheck (anything else throws when the tree is built).
        var server = helper.getLevel().getServer();
        var parsed = server.getCommands().parseBox().parse("movingday scan here 4",
                net.minecraft.commands.ParseContext.of(server.createCommandSourceStack()));
        helper.assertTrue(!parsed.isEmpty(), "/movingday is not registered");
        try {
            parsed.unpack(); // validates the vanilla integer argument and the op check
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            helper.fail("/movingday scan here 4 does not parse: " + e.getMessage());
        }
        helper.succeed();
    }

    /** The testmod's container block works (needed by every packing test). */
    public static void testChestHoldsItems(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, TestmodContent.testChest);
        TestChestBlockEntity chest = helper.getBlockEntity(pos, TestChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        helper.assertTrue(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5,
                "test chest did not keep its item");
        helper.succeed();
    }
}
