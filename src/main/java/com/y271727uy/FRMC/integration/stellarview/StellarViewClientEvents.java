package com.y271727uy.FRMC.integration.stellarview;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/** 注册 Stellar View 合批用的着色器，并在资源重载时作废图集。没装 Stellar View 时什么都不做。 */
@Mod.EventBusSubscriber(modid = FRMCMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StellarViewClientEvents {
    private static final Logger LOGGER = LogUtils.getLogger();

    private StellarViewClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        if (!ModList.get().isLoaded("stellarview")) {
            return;
        }
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(), new ResourceLocation(FRMCMod.MODID, "stellarview_sky_batch"),
                            DefaultVertexFormat.PARTICLE),
                    shader -> SkyBatchState.shader = shader);
        } catch (Exception e) {
            SkyBatchState.shader = null;
            LOGGER.warn("Stellar View sky batching disabled: shader failed to load", e);
        }
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        if (!ModList.get().isLoaded("stellarview")) {
            return;
        }
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> SkyObjectAtlas.invalidate());
    }
}
