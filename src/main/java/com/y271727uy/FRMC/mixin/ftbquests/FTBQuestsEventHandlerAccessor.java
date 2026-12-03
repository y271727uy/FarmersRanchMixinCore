package com.y271727uy.FRMC.mixin.ftbquests;

import dev.ftb.mods.ftbquests.FTBQuestsEventHandler;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 供 {@code FtbQuestsServerRelease} 在停服后清掉按需缓存的任务列表。 */
@Mixin(value = FTBQuestsEventHandler.class, remap = false)
public interface FTBQuestsEventHandlerAccessor {
    @Accessor(value = "killTasks", remap = false)
    void frmc$setKillTasks(List<?> tasks);

    @Accessor(value = "autoSubmitTasks", remap = false)
    void frmc$setAutoSubmitTasks(List<?> tasks);
}
