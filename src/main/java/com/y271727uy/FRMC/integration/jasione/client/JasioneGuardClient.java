package com.y271727uy.FRMC.integration.jasione.client;

import com.y271727uy.FRMC.integration.jasione.JasioneSnapshotGuard;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

/** 进入世界时再核对一次，并把至今发现的问题提示到聊天栏（只提示一次）。 */
public final class JasioneGuardClient {
    private JasioneGuardClient() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, JasioneGuardClient::onLoggingIn);
    }

    private static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        JasioneSnapshotGuard.check("world join");
        String[] pending = JasioneSnapshotGuard.takePendingForChat();
        if (pending != null) {
            event.getPlayer().displayClientMessage(Component.translatable("frmc.jasione_guard.mismatch", pending[0], pending[1]), false);
        }
    }
}
