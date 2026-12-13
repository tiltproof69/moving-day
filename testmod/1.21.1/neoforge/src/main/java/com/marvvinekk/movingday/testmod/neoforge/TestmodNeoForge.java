package com.marvvinekk.movingday.testmod.neoforge;

import com.marvvinekk.movingday.testmod.MachineBlockEntity;
import com.marvvinekk.movingday.testmod.SharedBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(TestmodContent.MOD_ID)
public final class TestmodNeoForge {
    /** One cached wrapper for every part of the shared multiblock. */
    private static final IItemHandler SHARED_HANDLER = new InvWrapper(SharedBlockEntity.SHARED);

    public TestmodNeoForge(IEventBus modBus) {
        modBus.addListener(TestmodNeoForge::onRegister);
        modBus.addListener(TestmodNeoForge::onCapabilities);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.RegisterCommandsEvent e) -> com.marvvinekk.movingday.testmod.TestmodCommands.register(e.getDispatcher()));
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> TestmodContent.registerComponents(helper::register));
        event.register(Registries.BLOCK, helper -> TestmodContent.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> TestmodContent.registerItems(helper::register));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> TestmodContent.registerBlockEntityTypes(helper::register));
    }

    private static void onCapabilities(RegisterCapabilitiesEvent event) {
        // Like Mekanism: asked without a side, the machine only shows its slots (read-only); each side can extract.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TestmodContent.machineType,
                (be, side) -> side == null ? readOnly(machine(be)) : machine(be));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TestmodContent.sharedType, (be, side) -> SHARED_HANDLER);
    }

    private static IItemHandler readOnly(IItemHandler h) {
        return new IItemHandler() {
            @Override
            public int getSlots() {
                return h.getSlots();
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return h.getStackInSlot(slot);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return h.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return false;
            }
        };
    }

    private static IItemHandler machine(MachineBlockEntity be) {
        return new InvWrapper(be.inv) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == MachineBlockEntity.LOCKED_SLOT ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
            }
        };
    }
}
