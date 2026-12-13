package com.marvvinekk.movingday.testmod.fabric;

import com.marvvinekk.movingday.testmod.gametest.SmokeTests;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class FabricSmokeTests implements FabricGameTest {
    @GameTest(template = "movingday_testmod:empty")
    public void commandRegistered(GameTestHelper helper) {
        SmokeTests.commandRegistered(helper);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void testChestHoldsItems(GameTestHelper helper) {
        SmokeTests.testChestHoldsItems(helper);
    }
}
