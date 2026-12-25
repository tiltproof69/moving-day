package com.marvvinekk.movingday.testmod.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "movingday_testmod", value = Dist.CLIENT)
public final class OpenWorld {
    private static boolean opened;

    private OpenWorld() {
    }

    @SubscribeEvent
    public static void onTitle(ScreenEvent.Init.Post event) {
        String world = System.getenv("MOVINGDAY_OPEN_WORLD");
        if (world != null && !opened && event.getScreen() instanceof TitleScreen title) {
            opened = true;
            Minecraft mc = Minecraft.getInstance();
            mc.tell(() -> mc.createWorldOpenFlows().loadLevel(title, world));
        }
    }
}
