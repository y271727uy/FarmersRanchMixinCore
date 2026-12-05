package com.y271727uy.FRMC.integration.dungeonsdelight;

import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.capability.hud.HudFrameLimiter;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Dungeons Delight 的贪食冲刺暗角用 ZERO/ONE_MINUS_SRC_COLOR + ONE/ZERO 混合，会改写透明度；HUD 限帧时让它每帧单独画，
 * 不进 HUD 缓存。没装 Dungeons Delight 时什么都不做。
 */
@Mod.EventBusSubscriber(modid = FRMCMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DungeonsDelightClientEvents {
    private DungeonsDelightClientEvents() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (ModList.get().isLoaded("dungeonsdelight")) {
            HudFrameLimiter.registerLiveUnderOverlay(new ResourceLocation("dungeonsdelight", "ravenous_rush_vignette"));
        }
    }
}
