package com.marvvinekk.movingday.testmod.neoforge;

import com.marvvinekk.movingday.testmod.MachineBlockEntity;
import com.marvvinekk.movingday.testmod.SharedBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodCommands;
import com.marvvinekk.movingday.testmod.TestmodContent;
import com.marvvinekk.movingday.testmod.gametest.AllTests;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

@Mod(TestmodContent.MOD_ID)
public final class TestmodNeoForge {
    public TestmodNeoForge(IEventBus modBus) {
        modBus.addListener(TestmodNeoForge::onRegister);
        modBus.addListener(TestmodNeoForge::onCapabilities);
        modBus.addListener(TestmodNeoForge::onGameTests);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> TestmodCommands.register(e.getDispatcher()));
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityType<T> type(
            java.util.function.BiFunction<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState, T> factory,
            net.minecraft.world.level.block.Block... blocks) {
        return new net.minecraft.world.level.block.entity.BlockEntityType<>(factory::apply, blocks);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TestmodContent.MOD_ID, path);
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> TestmodContent.registerComponents(helper::register));
        event.register(Registries.BLOCK, helper -> TestmodContent.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> TestmodContent.registerItems(helper::register));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> TestmodContent.registerBlockEntityTypes(TestmodNeoForge::type, helper::register));
        event.register(Registries.TEST_FUNCTION, helper -> AllTests.ALL.forEach((name, body) -> helper.register(id(name), body)));
    }

    /** 26.x GameTests are registry entries: one function instance per test, all on the 8×8×8 "empty" structure. */
    private static void onGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(id("default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : AllTests.ALL.keySet()) {
            event.registerTest(id(name), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id(name)),
                    new TestData<>(env, id("empty"), 400, 0, true)));
        }
    }

    private static void onCapabilities(RegisterCapabilitiesEvent event) {
        MachineBlockEntity.transactionOpen = () -> net.neoforged.neoforge.transfer.transaction.Transaction.getLifecycle()
                != net.neoforged.neoforge.transfer.transaction.Transaction.Lifecycle.NONE;
        // Like Mekanism: asked without a side, the machine only shows its slots (read-only); each side can extract.
        event.registerBlockEntity(Capabilities.Item.BLOCK, TestmodContent.machineType,
                (be, side) -> side == null ? readOnly(machine(be)) : machine(be));
        // VanillaContainerWrapper.of caches per container: every part of the shared multiblock gets the same handler
        event.registerBlockEntity(Capabilities.Item.BLOCK, TestmodContent.sharedType,
                (be, side) -> VanillaContainerWrapper.of(SharedBlockEntity.SHARED));
    }

    /** Shows the same slots but refuses every insert and extract. */
    private static ResourceHandler<ItemResource> readOnly(ResourceHandler<ItemResource> h) {
        return new DelegatingResourceHandler<>(h) {
            @Override
            public boolean isValid(int index, ItemResource resource) {
                return false;
            }

            @Override
            public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return 0;
            }

            @Override
            public int insert(ItemResource resource, int amount, TransactionContext transaction) {
                return 0;
            }

            @Override
            public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return 0;
            }

            @Override
            public int extract(ItemResource resource, int amount, TransactionContext transaction) {
                return 0;
            }
        };
    }

    private static ResourceHandler<ItemResource> machine(MachineBlockEntity be) {
        return new DelegatingResourceHandler<>(VanillaContainerWrapper.of(be.inv)) {
            @Override
            public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return index == MachineBlockEntity.LOCKED_SLOT ? 0 : super.extract(index, resource, amount, transaction);
            }

            @Override
            public int extract(ItemResource resource, int amount, TransactionContext transaction) {
                int got = 0;
                for (int i = 0; i < size() && got < amount; i++) {
                    if (getResource(i).equals(resource)) {
                        got += extract(i, resource, amount - got, transaction);
                    }
                }
                return got;
            }
        };
    }
}
