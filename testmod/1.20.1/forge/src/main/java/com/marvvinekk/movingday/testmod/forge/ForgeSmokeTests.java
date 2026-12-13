package com.marvvinekk.movingday.testmod.forge;

import com.marvvinekk.movingday.testmod.TestmodContent;
import com.marvvinekk.movingday.testmod.gametest.SmokeTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestmodContent.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ForgeSmokeTests {
    private ForgeSmokeTests() {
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
