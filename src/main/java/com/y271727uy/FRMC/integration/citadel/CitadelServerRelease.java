package com.y271727uy.FRMC.integration.citadel;

import com.github.alexthe666.citadel.ServerProxy;
import com.y271727uy.FRMC.FRMCMod;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * Citadel 把服务器存在一个静态字段里，只在下一个服务器启动时才覆盖。
 * 退出单人存档后，这个引用会让整个已关闭的世界留在内存里直到再次进入存档。
 */
@Mod.EventBusSubscriber(modid = FRMCMod.MODID)
public final class CitadelServerRelease {
    private CitadelServerRelease() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerStopped(ServerStoppedEvent event) {
        if (ModList.get().isLoaded("citadel")) {
            CitadelAccess.release(event);
        }
    }

    /** 单独成类，未安装 Citadel 时不会链接它的类。 */
    private static final class CitadelAccess {
        private static void release(ServerStoppedEvent event) {
            // 不能和 PROXY.getMinecraftServer() 比较：客户端上 PROXY 是 ClientProxy，它直接返回 null，比较永远不成立。
            // 同一 JVM 里服务器只会一个停了下一个才开始，新服务器会在 ServerAboutToStart 时让 Citadel 重新设置。
            ServerProxy.setMinecraftServer(null);
        }
    }
}
