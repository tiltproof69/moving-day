package com.marvvinekk.movingday.testmod.neoforge;

import com.marvvinekk.movingday.testmod.TestmodContent;
import com.marvvinekk.movingday.testmod.gametest.PackTests;
import com.marvvinekk.movingday.testmod.gametest.Throwing;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** SPEC 8 packing tests on NeoForge (bodies in {@link PackTests}). */
@GameTestHolder(TestmodContent.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NeoForgePackTests {
    private NeoForgePackTests() {
    }

    @GameTest(template = "empty")
    public static void packFilledContainer(GameTestHelper helper) {
        Throwing.run(helper, PackTests::packFilledContainer);
    }

    @GameTest(template = "empty")
    public static void machineLockedSlot(GameTestHelper helper) {
        Throwing.run(helper, PackTests::machineLockedSlot);
    }

    @GameTest(template = "empty")
    public static void savesLateIsEmptied(GameTestHelper helper) {
        Throwing.run(helper, PackTests::savesLateIsEmptied);
    }

    @GameTest(template = "empty")
    public static void dropsOnRemovalRollsBack(GameTestHelper helper) {
        Throwing.run(helper, PackTests::dropsOnRemovalRollsBack);
    }

    @GameTest(template = "empty")
    public static void sharedHandlerSealed(GameTestHelper helper) {
        Throwing.run(helper, PackTests::sharedHandlerSealed);
    }

    @GameTest(template = "empty")
    public static void nestedShulker(GameTestHelper helper) {
        Throwing.run(helper, PackTests::nestedShulker);
    }

    @GameTest(template = "empty")
    public static void overflowChaining(GameTestHelper helper) {
        Throwing.run(helper, PackTests::overflowChaining);
    }

    @GameTest(template = "empty")
    public static void parcelRoundTrip(GameTestHelper helper) {
        Throwing.run(helper, PackTests::parcelRoundTrip);
    }

    @GameTest(template = "empty")
    public static void strictDecodeRefuses(GameTestHelper helper) {
        Throwing.run(helper, PackTests::strictDecodeRefuses);
    }

    @GameTest(template = "empty")
    public static void twoPhaseOpenAndCreativeCopy(GameTestHelper helper) {
        Throwing.run(helper, PackTests::twoPhaseOpenAndCreativeCopy);
    }

    @GameTest(template = "empty")
    public static void swapInPlace(GameTestHelper helper) {
        Throwing.run(helper, PackTests::swapInPlace);
    }

    @GameTest(template = "empty")
    public static void permissionRefusal(GameTestHelper helper) {
        Throwing.run(helper, PackTests::permissionRefusal);
    }

    @GameTest(template = "empty")
    public static void bigPayloadStore(GameTestHelper helper) {
        Throwing.run(helper, PackTests::bigPayloadStore);
    }

    @GameTest(template = "empty")
    public static void countSplitting(GameTestHelper helper) {
        Throwing.run(helper, PackTests::countSplitting);
    }

    @GameTest(template = "empty")
    public static void tagEntryWins(GameTestHelper helper) {
        Throwing.run(helper, PackTests::tagEntryWins);
    }
}
