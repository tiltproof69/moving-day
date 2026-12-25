package com.marvvinekk.movingday.testmod.gametest;

import com.marvvinekk.movingday.testmod.TestChestBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodContent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SmokeTests {
    private SmokeTests() {
    }

    public static void commandRegistered(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var parsed = server.getCommands().parseBox().parse("movingday scan here 4",
                net.minecraft.commands.ParseContext.of(server.createCommandSourceStack()));
        helper.assertTrue(!parsed.isEmpty(), "/movingday is not registered");
        try {
            parsed.unpack();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            helper.fail("/movingday scan here 4 does not parse: " + e.getMessage());
        }
        helper.succeed();
    }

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
