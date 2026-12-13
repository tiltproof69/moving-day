package com.marvvinekk.movingday.testmod;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import com.mojang.serialization.Codec;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Content of the "leaving" test mod (SPEC 7.1). Each loader calls the register methods in registry order
 * (data components, blocks, items, block entity types) and exposes the machine and shared blocks through its
 * item interface.
 */
public final class TestmodContent {
    public static final String MOD_ID = "movingday_testmod";

    public static DataComponentType<Integer> charge;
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

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static void registerComponents(BiConsumer<Identifier, DataComponentType<?>> registry) {
        charge = DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();
        registry.accept(id("charge"), charge);
    }

    private static BlockBehaviour.Properties props(String name, float strength) {
        return BlockBehaviour.Properties.of().strength(strength).setId(ResourceKey.create(Registries.BLOCK, id(name)));
    }

    private static Item.Properties itemProps(String name) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(name)));
    }

    public static void registerBlocks(BiConsumer<Identifier, Block> registry) {
        testChest = new TestChestBlock(props("test_chest", 2.5f).sound(BlockSoundSets.WOOD));
        dropperChest = new DropperChestBlock(props("dropper_chest", 2.5f).sound(BlockSoundSets.WOOD));
        machine = new SimpleEntityBlock(props("machine", 3.5f), MachineBlockEntity::new);
        shared = new SimpleEntityBlock(props("shared", 3.5f), SharedBlockEntity::new);
        taggedBlock = new Block(props("tagged_block", 1.5f));
        registry.accept(id("test_chest"), testChest);
        registry.accept(id("dropper_chest"), dropperChest);
        registry.accept(id("machine"), machine);
        registry.accept(id("shared"), shared);
        registry.accept(id("tagged_block"), taggedBlock);
    }

    public static void registerItems(BiConsumer<Identifier, Item> registry) {
        blockItem(registry, "test_chest", testChest);
        blockItem(registry, "dropper_chest", dropperChest);
        blockItem(registry, "machine", machine);
        blockItem(registry, "shared", shared);
        blockItem(registry, "tagged_block", taggedBlock);
        gadget = new Item(itemProps("gadget").stacksTo(1).component(charge, 0));
        oldIngot = new Item(itemProps("old_ingot"));
        registry.accept(id("gadget"), gadget);
        registry.accept(id("old_ingot"), oldIngot);
    }

    private static void blockItem(BiConsumer<Identifier, Item> registry, String name, Block block) {
        registry.accept(id(name), new BlockItem(block, itemProps(name).useBlockDescriptionPrefix()));
    }

    /** The {@code BlockEntityType} constructor is public on NeoForge only; Fabric uses its builder. */
    public interface TypeFactory {
        <T extends BlockEntity> BlockEntityType<T> create(BiFunction<BlockPos, BlockState, T> factory, Block... blocks);
    }

    public static void registerBlockEntityTypes(TypeFactory types, BiConsumer<Identifier, BlockEntityType<?>> registry) {
        testChestType = types.create(TestChestBlockEntity::new, testChest, dropperChest);
        machineType = types.create(MachineBlockEntity::new, machine);
        sharedType = types.create(SharedBlockEntity::new, shared);
        registry.accept(id("test_chest"), testChestType);
        registry.accept(id("machine"), machineType);
        registry.accept(id("shared"), sharedType);
    }
}
