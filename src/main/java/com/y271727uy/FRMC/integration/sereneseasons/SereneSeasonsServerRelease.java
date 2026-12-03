package com.y271727uy.FRMC.integration.sereneseasons;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

/**
 * Serene Seasons 的 {@code SeasonHandler.lastDayTimes} / {@code updateTicks} 按 {@code Level} 存进静态 HashMap，从不移除；
 * FRMC 自己的 {@link SeasonSnapshotCache} 也按 {@code ServerLevel} 做 key。退出单人存档后它们会把已关闭的世界留在内存里。
 *
 * <p>两张 SS 表只在服务器线程的 {@code onLevelTick} 里读写（客户端一开头就返回），停服事件也在服务器线程上，直接清空即可。
 * 重新进世界后 SS 用 {@code getOrDefault(level, 当前 dayTime)} 重新起算，季节推进不受影响。
 * 第三张 {@code prevServerSeasonCycleTicks} 以 {@code ResourceKey} 为 key，不拉住世界，不用管。
 */
public final class SereneSeasonsServerRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private SereneSeasonsServerRelease() {
    }

    public static void register() {
        if (ModList.get().isLoaded("sereneseasons")) {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, SereneSeasonsServerRelease::onServerStopped);
            MinecraftForge.EVENT_BUS.addListener(SereneSeasonsServerRelease::onLevelUnload);
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        try {
            SeasonSnapshotCache.clear();
            SereneSeasonsAccess.clearAll();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[FRMC] Could not release Serene Seasons level maps", e);
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        try {
            SeasonSnapshotCache.invalidate(level);
            SereneSeasonsAccess.remove(level);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[FRMC] Could not release Serene Seasons level maps", e);
        }
    }

    /** 单独成类，只在装了 SS 时才链接它的类。 */
    private static final class SereneSeasonsAccess {
        private static void clearAll() {
            sereneseasons.season.SeasonHandler.lastDayTimes.clear();
            sereneseasons.season.SeasonHandler.updateTicks.clear();
        }

        private static void remove(Level level) {
            sereneseasons.season.SeasonHandler.lastDayTimes.remove(level);
            sereneseasons.season.SeasonHandler.updateTicks.remove(level);
        }
    }
}
