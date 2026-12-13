package com.marvvinekk.movingday.testmod.neoforge;

import com.marvvinekk.movingday.testmod.TestmodContent;
import com.marvvinekk.movingday.testmod.gametest.SmokeTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestmodContent.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NeoForgeSmokeTests {
    private NeoForgeSmokeTests() {
    }

    @GameTest(template = "empty")
    public static void commandRegistered(GameTestHelper helper) {
        SmokeTests.commandRegistered(helper);
    }

    @GameTest(template = "empty")
    public static void testChestHoldsItems(GameTestHelper helper) {
        SmokeTests.testChestHoldsItems(helper);
    }
}
