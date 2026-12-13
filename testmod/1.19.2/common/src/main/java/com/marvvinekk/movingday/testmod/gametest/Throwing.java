package com.marvvinekk.movingday.testmod.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

/** Lets test bodies throw checked exceptions. */
public final class Throwing {
    public interface Body {
        void run(GameTestHelper helper) throws Exception;
    }

    private Throwing() {
    }

    public static void run(GameTestHelper helper, Body body) {
        try {
            body.run(helper);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
