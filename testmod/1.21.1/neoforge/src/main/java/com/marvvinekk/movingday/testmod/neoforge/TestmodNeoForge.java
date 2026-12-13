package com.marvvinekk.movingday.testmod.neoforge;

import com.marvvinekk.movingday.testmod.TestmodContent;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(TestmodContent.MOD_ID)
public final class TestmodNeoForge {
    public TestmodNeoForge(IEventBus modBus) {
        modBus.addListener(TestmodNeoForge::onRegister);
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> TestmodContent.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> TestmodContent.registerItems(helper::register));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> TestmodContent.registerBlockEntityTypes(helper::register));
    }
}
