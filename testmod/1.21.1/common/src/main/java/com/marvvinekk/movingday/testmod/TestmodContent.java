package com.marvvinekk.movingday.testmod;

import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Content of the "leaving" test mod. Each loader calls the register methods in registry order
 * (blocks, items, block entity types).
 */
public final class TestmodContent {
    public static final String MOD_ID = "movingday_testmod";

    public static Block testChest;
    public static BlockEntityType<TestChestBlockEntity> testChestType;

    private TestmodContent() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static void registerBlocks(BiConsumer<ResourceLocation, Block> registry) {
        testChest = new TestChestBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD));
        registry.accept(id("test_chest"), testChest);
    }

    public static void registerItems(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(id("test_chest"), new BlockItem(testChest, new Item.Properties()));
    }

    public static void registerBlockEntityTypes(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        testChestType = BlockEntityType.Builder.of(TestChestBlockEntity::new, testChest).build(null);
        registry.accept(id("test_chest"), testChestType);
    }
}
