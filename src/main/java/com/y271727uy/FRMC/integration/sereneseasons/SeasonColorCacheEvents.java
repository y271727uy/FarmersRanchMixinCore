package com.y271727uy.FRMC.integration.sereneseasons;

import com.y271727uy.FRMC.FRMCMod;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** 季节颜色缓存的失效时机与自检命令。只触碰 {@link SeasonColorCache}，未装 SS 时也能安全加载。 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class SeasonColorCacheEvents {
    private SeasonColorCacheEvents() {
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel) {
            SeasonColorCache.invalidate();
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            SeasonColorCache.invalidate();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SeasonColorCache.invalidate();
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        SeasonColorCache.invalidate();
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        if (!ModList.get().isLoaded("sereneseasons")) {
            return;
        }
        event.getDispatcher().register(Commands.literal("frmc_seasoncolors")
            .then(Commands.literal("verify").executes(ctx -> SeasonColorCacheSelfCheck.run(ctx.getSource()))));
    }
}
