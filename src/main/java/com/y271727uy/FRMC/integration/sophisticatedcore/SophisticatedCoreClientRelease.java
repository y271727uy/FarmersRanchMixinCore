package com.y271727uy.FRMC.integration.sophisticatedcore;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.mixin.sophisticatedcore.client.LinkerCraftingDiagnosticsAccessor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Sophisticated Core 的 {@code LinkerCraftingDiagnostics.lastRequestedMenu} 是静态字段，登出后仍拉着最后打开的容器菜单，
 * 进而拉着旧的 LocalPlayer 和 ClientLevel。
 *
 * <p>它只在 {@code requestIfChanged} 里做引用比较，置为 null 后下次打开容器只是多发一次诊断请求。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class SophisticatedCoreClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private SophisticatedCoreClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!ModList.get().isLoaded("sophisticatedcore")) {
            return;
        }
        try {
            SophisticatedCoreAccess.release();
        } catch (RuntimeException | LinkageError e) {
            // accessor 被黑名单禁用或 Sophisticated Core 改了字段时，只是少清一处引用。
            LOGGER.debug("[FRMC] Could not release Sophisticated Core lastRequestedMenu", e);
        }
    }

    /** 单独成类，未安装 Sophisticated Core 时不会链接它的类。 */
    private static final class SophisticatedCoreAccess {
        private static void release() {
            LinkerCraftingDiagnosticsAccessor.frmc$setLastRequestedMenu(null);
        }
    }
}
