package com.marvvinekk.movingday.testmod.gametest;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Every SPEC 8 GameTest by name (26.x registers test functions and instances in registries; NeoForge uses this
 * list, Fabric uses its own {@code @GameTest} methods that call the same bodies).
 */
public final class AllTests {
    public static final Map<String, Consumer<GameTestHelper>> ALL = new LinkedHashMap<>();

    static {
        ALL.put("pack_filled_container", h -> Throwing.run(h, PackTests::packFilledContainer));
        ALL.put("machine_locked_slot", h -> Throwing.run(h, PackTests::machineLockedSlot));
        ALL.put("saves_late_is_emptied", h -> Throwing.run(h, PackTests::savesLateIsEmptied));
        ALL.put("drops_on_removal_rolls_back", h -> Throwing.run(h, PackTests::dropsOnRemovalRollsBack));
        ALL.put("shared_handler_sealed", h -> Throwing.run(h, PackTests::sharedHandlerSealed));
        ALL.put("nested_shulker", h -> Throwing.run(h, PackTests::nestedShulker));
        ALL.put("overflow_chaining", h -> Throwing.run(h, PackTests::overflowChaining));
        ALL.put("parcel_round_trip", h -> Throwing.run(h, PackTests::parcelRoundTrip));
        ALL.put("strict_decode_refuses", h -> Throwing.run(h, PackTests::strictDecodeRefuses));
        ALL.put("two_phase_open_and_creative_copy", h -> Throwing.run(h, PackTests::twoPhaseOpenAndCreativeCopy));
        ALL.put("swap_in_place", h -> Throwing.run(h, PackTests::swapInPlace));
        ALL.put("permission_refusal", h -> Throwing.run(h, PackTests::permissionRefusal));
        ALL.put("big_payload_store", h -> Throwing.run(h, PackTests::bigPayloadStore));
        ALL.put("count_splitting", h -> Throwing.run(h, PackTests::countSplitting));
        ALL.put("tag_entry_wins", h -> Throwing.run(h, PackTests::tagEntryWins));
        ALL.put("command_registered", SmokeTests::commandRegistered);
        ALL.put("test_chest_holds_items", SmokeTests::testChestHoldsItems);
    }

    private AllTests() {
    }
}
