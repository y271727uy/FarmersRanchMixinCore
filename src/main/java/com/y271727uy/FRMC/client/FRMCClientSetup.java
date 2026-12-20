package com.y271727uy.FRMC.client;

import com.y271727uy.FRMC.capability.downland.ContentPackRegistry;
import com.y271727uy.FRMC.integration.xaero.XaeroIntegrationBootstrap;
import com.y271727uy.FRMC.capability.blockchecking.client.ClientBlockCheckingNetworkHandler;
import com.y271727uy.FRMC.integration.acceleratedrendering.AcceleratedRenderingOptionsPage;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortOptions;
import com.y271727uy.FRMC.integration.flerovium.FleroviumOptionsPage;
import com.y271727uy.FRMC.integration.modernui.ModernUiOptionsPage;
import com.y271727uy.FRMC.integration.travelerstitles.TravelersTitlesStructureConfig;
import com.y271727uy.FRMC.integration.travelerstitles.client.StructureTitleClient;
import com.y271727uy.FRMC.integration.travelerstitles.client.StructureTitleClientGate;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;

public final class FRMCClientSetup {
    private FRMCClientSetup() {
    }

    public static void register(IEventBus modEventBus) {
        ContentPackRegistry.load();
        com.y271727uy.FRMC.integration.forgeturbo.client.ForgeTurboClientHooks.register();
        ClientBlockCheckingNetworkHandler.register();
        modEventBus.addListener(XaeroIntegrationBootstrap::onClientSetup);
        if (StructureTitleClientGate.isAvailable()) {
            TravelersTitlesStructureConfig.register();
            MinecraftForge.EVENT_BUS.register(StructureTitleClient.class);
        }
        if (ModList.get().isLoaded("embeddium")) {
            EmbeddiumPortOptions.register();
            if (ModList.get().isLoaded("acceleratedrendering")) {
                AcceleratedRenderingOptionsPage.register();
            }
            if (ModList.get().isLoaded("modernui")) {
                ModernUiOptionsPage.register();
            }
            if (ModList.get().isLoaded("flerovium")) {
                FleroviumOptionsPage.register();
            }
            if (ModList.get().isLoaded("oculus")
                && ModList.get().isLoaded("flywheel")
                && !ModList.get().isLoaded("irisflw")
                && !com.y271727uy.FRMC.integration.vulkanmod.VulkanBackend.isVulkan()) {
                com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat.init();
            }
        }
    }
}
