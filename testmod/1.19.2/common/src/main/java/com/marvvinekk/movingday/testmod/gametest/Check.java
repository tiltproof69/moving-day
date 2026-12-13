package com.marvvinekk.movingday.testmod.gametest;

import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;

/** 1.19.2: {@code GameTestHelper.assertTrue(boolean, String)} does not exist yet (1.19.3+); same behaviour. */
final class Check {
    private Check() {
    }

    static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
