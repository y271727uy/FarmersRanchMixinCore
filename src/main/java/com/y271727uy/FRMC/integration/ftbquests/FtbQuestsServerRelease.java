package com.y271727uy.FRMC.integration.ftbquests;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.mixin.ftbquests.FTBQuestsEventHandlerAccessor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

/**
 * FTB Quests 停服时会把 {@code ServerQuestFile.INSTANCE} 置空，但 {@code FTBQuestsEventHandler.INSTANCE} 里按需缓存的
 * {@code killTasks} / {@code autoSubmitTasks} 不清。任务对象经 Quest → Chapter → ServerQuestFile 一路连到
 * {@code IntegratedServer}，退出单人存档后整套服务器（所有 ServerLevel、ServerPlayer）都留在内存里。
 *
 * <p>置为 null 是安全的：null 是构造时的初始值，FTB Quests 自己在任务文件重载时也这样清，用到时会重新 collect。
 */
public final class FtbQuestsServerRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private FtbQuestsServerRelease() {
    }

    public static void register() {
        if (ModList.get().isLoaded("ftbquests")) {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, FtbQuestsServerRelease::onServerStopped);
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        try {
            FtbQuestsAccess.release();
        } catch (RuntimeException | LinkageError e) {
            // accessor 被黑名单禁用或 FTB Quests 改了字段时，只是少清一处引用。
            LOGGER.debug("[FRMC] Could not release FTB Quests cached task lists", e);
        }
    }

    /** 单独成类，未安装 FTB Quests 时不会链接它的类。 */
    private static final class FtbQuestsAccess {
        private static void release() {
            Object handler = dev.ftb.mods.ftbquests.FTBQuestsEventHandler.INSTANCE;
            if (handler instanceof FTBQuestsEventHandlerAccessor accessor) {
                accessor.frmc$setKillTasks(null);
                accessor.frmc$setAutoSubmitTasks(null);
            }
        }
    }
}
