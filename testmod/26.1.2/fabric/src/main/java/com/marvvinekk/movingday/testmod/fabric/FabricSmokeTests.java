package com.marvvinekk.movingday.testmod.fabric;

import com.marvvinekk.movingday.testmod.gametest.SmokeTests;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class FabricSmokeTests {
    @GameTest(structure = "movingday_testmod:empty")
    public void commandRegistered(GameTestHelper helper) {
        SmokeTests.commandRegistered(helper);
    }

    @GameTest(structure = "movingday_testmod:empty")
    public void testChestHoldsItems(GameTestHelper helper) {
        SmokeTests.testChestHoldsItems(helper);
    }
}
