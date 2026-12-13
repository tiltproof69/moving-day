package com.marvvinekk.movingday.testmod.fabric;

import com.marvvinekk.movingday.testmod.TestmodContent;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class TestmodFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        TestmodContent.registerBlocks((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        TestmodContent.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        TestmodContent.registerBlockEntityTypes((id, type) -> Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, type));
    }
}
