package com.marvvinekk.movingday.testmod.fabric;

import com.marvvinekk.movingday.testmod.MachineBlockEntity;
import com.marvvinekk.movingday.testmod.SharedBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodContent;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.FilteringStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class TestmodFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        TestmodContent.registerComponents((id, type) -> Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
        TestmodContent.registerBlocks((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        TestmodContent.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        TestmodContent.registerBlockEntityTypes(TestmodFabric::type, (id, type) -> Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, type));
        MachineBlockEntity.transactionOpen = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction::isOpen;
        ItemStorage.SIDED.registerForBlockEntity((be, dir) -> machine(be), TestmodContent.machineType);
        // ContainerStorage.of is cached per container: every part gets the same wrapper
        ItemStorage.SIDED.registerForBlockEntity((be, dir) -> ContainerStorage.of(SharedBlockEntity.SHARED, null),
                TestmodContent.sharedType);
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
                (dispatcher, access, env) -> com.marvvinekk.movingday.testmod.TestmodCommands.register(dispatcher));
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityType<T> type(
            java.util.function.BiFunction<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState, T> factory,
            net.minecraft.world.level.block.Block... blocks) {
        return net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.<T>create(factory::apply, blocks).build();
    }

    private static Storage<ItemVariant> machine(MachineBlockEntity be) {
        ContainerStorage inv = ContainerStorage.of(be.inv, null);
        List<Storage<ItemVariant>> parts = List.of(inv.getSlot(0), inv.getSlot(1),
                FilteringStorage.insertOnlyOf(inv.getSlot(MachineBlockEntity.LOCKED_SLOT)));
        return new CombinedStorage<>(parts);
    }
}
