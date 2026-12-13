package com.marvvinekk.movingday.testmod;

import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Material;

/**
 * Content of the "leaving" test mod (SPEC 7.1). Each loader calls the register methods in registry order
 * (blocks, items, block entity types) and exposes the machine and shared blocks through its
 * item interface.
 */
public final class TestmodContent {
    public static final String MOD_ID = "movingday_testmod";

    public static Block testChest;
    public static Block dropperChest;
    public static Block machine;
    public static Block shared;
    public static Block taggedBlock;
    public static Item gadget;
    public static Item oldIngot;
    public static BlockEntityType<TestChestBlockEntity> testChestType;
    public static BlockEntityType<MachineBlockEntity> machineType;
    public static BlockEntityType<SharedBlockEntity> sharedType;

    private TestmodContent() {
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    /** The gadget's counter (1.19.2: an int in the item NBT, key {@code charge}). */
    public static final String CHARGE = "charge";

    public static int charge(ItemStack stack) {
        return stack.getTag() == null ? 0 : stack.getTag().getInt(CHARGE);
    }

    public static boolean hasCharge(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(CHARGE);
    }

    public static void setCharge(ItemStack stack, int value) {
        stack.getOrCreateTag().putInt(CHARGE, value);
    }

    public static void registerBlocks(BiConsumer<ResourceLocation, Block> registry) {
        BlockBehaviour.Properties wood = BlockBehaviour.Properties.of(Material.WOOD).strength(2.5f).sound(SoundType.WOOD);
        testChest = new TestChestBlock(wood);
        dropperChest = new DropperChestBlock(wood);
        machine = new SimpleEntityBlock(BlockBehaviour.Properties.of(Material.METAL).strength(3.5f), MachineBlockEntity::new);
        shared = new SimpleEntityBlock(BlockBehaviour.Properties.of(Material.METAL).strength(3.5f), SharedBlockEntity::new);
        taggedBlock = new Block(BlockBehaviour.Properties.of(Material.STONE).strength(1.5f));
        registry.accept(id("test_chest"), testChest);
        registry.accept(id("dropper_chest"), dropperChest);
        registry.accept(id("machine"), machine);
        registry.accept(id("shared"), shared);
        registry.accept(id("tagged_block"), taggedBlock);
    }

    public static void registerItems(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(id("test_chest"), new BlockItem(testChest, new Item.Properties()));
        registry.accept(id("dropper_chest"), new BlockItem(dropperChest, new Item.Properties()));
        registry.accept(id("machine"), new BlockItem(machine, new Item.Properties()));
        registry.accept(id("shared"), new BlockItem(shared, new Item.Properties()));
        registry.accept(id("tagged_block"), new BlockItem(taggedBlock, new Item.Properties()));
        gadget = new Item(new Item.Properties().stacksTo(1));
        oldIngot = new Item(new Item.Properties());
        registry.accept(id("gadget"), gadget);
        registry.accept(id("old_ingot"), oldIngot);
    }

    public static void registerBlockEntityTypes(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        testChestType = BlockEntityType.Builder.of(TestChestBlockEntity::new, testChest, dropperChest).build(null);
        machineType = BlockEntityType.Builder.of(MachineBlockEntity::new, machine).build(null);
        sharedType = BlockEntityType.Builder.of(SharedBlockEntity::new, shared).build(null);
        registry.accept(id("test_chest"), testChestType);
        registry.accept(id("machine"), machineType);
        registry.accept(id("shared"), sharedType);
    }
}
