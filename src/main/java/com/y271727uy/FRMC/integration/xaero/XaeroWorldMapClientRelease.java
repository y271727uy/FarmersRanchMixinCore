package com.y271727uy.FRMC.integration.xaero;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.mixin.xaero.worldmap.SupportXaeroMinimapAccessor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * 世界地图的 {@code SupportXaeroMinimap.mouseBlockWaypointWorld} 只在鼠标悬停时（{@code onBlockHover()}）被覆盖，
 * 登出后仍经小地图会话、雷达的 {@code lastRenderEntity} 拉着旧的 LocalPlayer 和 ClientLevel。
 *
 * <p>置为 null 是安全的：读它的 {@code createWaypoint} / {@code createTempWaypoint} / {@code onRightClick}
 * 都只在世界地图里点击时调用，而点击之前一定先有悬停重新赋值。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class XaeroWorldMapClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private XaeroWorldMapClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ModList mods = ModList.get();
        if (!mods.isLoaded("xaeroworldmap") || !mods.isLoaded("xaerominimap")) {
            return;
        }
        try {
            WorldMapAccess.release();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[FRMC] Could not release Xaero world map waypoint world", e);
        }
    }

    /** 单独成类，未安装 Xaero 时不会链接它的类。 */
    private static final class WorldMapAccess {
        private static void release() {
            Object support = xaero.map.mods.SupportMods.xaeroMinimap;
            if (support instanceof SupportXaeroMinimapAccessor accessor) {
                accessor.frmc$setMouseBlockWaypointWorld(null);
                accessor.frmc$setRightClickWaypointWorld(null);
            }
        }
    }
}
