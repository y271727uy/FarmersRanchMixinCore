package com.y271727uy.FRMC.integration.forgeturbo.client;

import com.y271727uy.FRMC.integration.forgeturbo.ForgeTurboStartupHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;

/** 第一次打开标题界面（或加载遮罩结束后的第一个界面）即视为客户端启动结束。 */
public final class ForgeTurboClientHooks {
    private static boolean done;

    private ForgeTurboClientHooks() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ForgeTurboClientHooks::onScreenInit);
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        if (done) {
            return;
        }
        if (event.getScreen() instanceof TitleScreen || Minecraft.getInstance().getOverlay() == null) {
            done = true;
            ForgeTurboStartupHooks.startupFinished();
        }
    }
}
