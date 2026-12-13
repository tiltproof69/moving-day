package com.marvvinekk.movingday.testmod.forge;

import com.marvvinekk.movingday.testmod.MachineBlockEntity;
import com.marvvinekk.movingday.testmod.SharedBlockEntity;
import com.marvvinekk.movingday.testmod.TestmodCommands;
import com.marvvinekk.movingday.testmod.TestmodContent;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.common.util.NonNullSupplier;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;

@Mod(TestmodContent.MOD_ID)
public final class TestmodForge {
    /** One cached wrapper for every part of the shared multiblock. */
    private static final IItemHandler SHARED_HANDLER = new InvWrapper(SharedBlockEntity.SHARED);

    public TestmodForge() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(TestmodForge::onRegister);
        MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class, TestmodForge::onAttach);
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> TestmodCommands.register(e.getDispatcher()));
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registry.BLOCK_REGISTRY, helper -> TestmodContent.registerBlocks(helper::register));
        event.register(Registry.ITEM_REGISTRY, helper -> TestmodContent.registerItems(helper::register));
        event.register(Registry.BLOCK_ENTITY_TYPE_REGISTRY, helper -> TestmodContent.registerBlockEntityTypes(helper::register));
    }

    /** Forge 1.19.2 has no capability registration event for blocks: capabilities are attached to block entities. */
    private static void onAttach(AttachCapabilitiesEvent<BlockEntity> event) {
        if (event.getObject() instanceof MachineBlockEntity m) {
            // Capabilities are attached inside the block entity constructor, before its fields exist: build lazily.
            event.addCapability(TestmodContent.id("items"), provider(() -> machine(m)));
        } else if (event.getObject() instanceof SharedBlockEntity) {
            event.addCapability(TestmodContent.id("items"), provider(() -> SHARED_HANDLER));
        }
    }

    private static ICapabilityProvider provider(NonNullSupplier<IItemHandler> handler) {
        LazyOptional<IItemHandler> opt = LazyOptional.of(handler);
        return new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
                return ForgeCapabilities.ITEM_HANDLER.orEmpty(cap, opt);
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
