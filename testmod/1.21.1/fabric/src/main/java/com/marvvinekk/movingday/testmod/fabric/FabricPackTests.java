package com.marvvinekk.movingday.testmod.fabric;

import com.marvvinekk.movingday.testmod.gametest.PackTests;
import com.marvvinekk.movingday.testmod.gametest.Throwing;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** SPEC 8 packing tests on Fabric (bodies in {@link PackTests}). */
public final class FabricPackTests implements FabricGameTest {

    @GameTest(template = "movingday_testmod:empty")
    public void packFilledContainer(GameTestHelper helper) {
        Throwing.run(helper, PackTests::packFilledContainer);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void machineLockedSlot(GameTestHelper helper) {
        Throwing.run(helper, PackTests::machineLockedSlot);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void savesLateIsEmptied(GameTestHelper helper) {
        Throwing.run(helper, PackTests::savesLateIsEmptied);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void dropsOnRemovalRollsBack(GameTestHelper helper) {
        Throwing.run(helper, PackTests::dropsOnRemovalRollsBack);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void sharedHandlerSealed(GameTestHelper helper) {
        Throwing.run(helper, PackTests::sharedHandlerSealed);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void nestedShulker(GameTestHelper helper) {
        Throwing.run(helper, PackTests::nestedShulker);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void overflowChaining(GameTestHelper helper) {
        Throwing.run(helper, PackTests::overflowChaining);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void parcelRoundTrip(GameTestHelper helper) {
        Throwing.run(helper, PackTests::parcelRoundTrip);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void strictDecodeRefuses(GameTestHelper helper) {
        Throwing.run(helper, PackTests::strictDecodeRefuses);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void twoPhaseOpenAndCreativeCopy(GameTestHelper helper) {
        Throwing.run(helper, PackTests::twoPhaseOpenAndCreativeCopy);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void swapInPlace(GameTestHelper helper) {
        Throwing.run(helper, PackTests::swapInPlace);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void permissionRefusal(GameTestHelper helper) {
        Throwing.run(helper, PackTests::permissionRefusal);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void bigPayloadStore(GameTestHelper helper) {
        Throwing.run(helper, PackTests::bigPayloadStore);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void countSplitting(GameTestHelper helper) {
        Throwing.run(helper, PackTests::countSplitting);
    }

    @GameTest(template = "movingday_testmod:empty")
    public void tagEntryWins(GameTestHelper helper) {
        Throwing.run(helper, PackTests::tagEntryWins);
    }
}
