package com.y271727uy.FRMC.integration.jade;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Jade 的 {@code ObjectDataCenter.accessor} 是静态字段，登出后仍拉着最后一次指向的方块/实体和它所在的 ClientLevel。
 * {@code set(null)} 是 Jade 自己支持的路径：清空 progressTracker，并把 lastObject、clientHandler 置为 null。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class JadeClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private JadeClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!ModList.get().isLoaded("jade")) {
            return;
        }
        try {
            JadeAccess.release();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[FRMC] Could not release Jade ObjectDataCenter", e);
        }
    }

    /** 单独成类，未安装 Jade 时不会链接它的类。 */
    private static final class JadeAccess {
        private static void release() {
            snownee.jade.impl.ObjectDataCenter.set(null);
        }
    }
}
