package com.y271727uy.FRMC.integration.ftblibrary;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.mixin.ftblibrary.ui.BaseScreenAccessor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * {@code GuiHelper.BLANK_GUI} 是类初始化时创建的 static final BaseScreen，它的 {@code prevScreen} 记下了当时打开的界面
 * （例如创造模式物品栏），之后永远不会被覆盖，等于一直拉着那时的 LocalPlayer 和 ClientLevel。
 *
 * <p>登出时置为 null 是安全的：{@code getPrevScreen()} 本来遇到聊天界面就返回 null，
 * {@code closeGui} 也只在 {@code getPrevScreen() != null} 时才 {@code setScreen}。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class FtbLibraryClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private FtbLibraryClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!ModList.get().isLoaded("ftblibrary")) {
            return;
        }
        try {
            FtbLibraryAccess.release();
        } catch (RuntimeException | LinkageError e) {
            // accessor 被黑名单禁用或 FTB Library 改了字段时，只是少清一处引用。
            LOGGER.debug("[FRMC] Could not release FTB Library BLANK_GUI.prevScreen", e);
        }
    }

    /** 单独成类，未安装 FTB Library 时不会链接它的类。 */
    private static final class FtbLibraryAccess {
        private static void release() {
            Object blank = dev.ftb.mods.ftblibrary.ui.GuiHelper.BLANK_GUI;
            if (blank instanceof BaseScreenAccessor accessor) {
                accessor.frmc$setPrevScreen(null);
            }
        }
    }
}
