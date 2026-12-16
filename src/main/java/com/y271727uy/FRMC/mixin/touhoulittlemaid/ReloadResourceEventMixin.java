package com.y271727uy.FRMC.mixin.touhoulittlemaid;

import com.github.tartaricacid.touhoulittlemaid.client.event.ReloadResourceEvent;
import com.y271727uy.FRMC.integration.touhoulittlemaid.AnimationParseCache;
import org.apache.logging.log4j.LogManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 车万女仆在资源重载的 apply 阶段（渲染线程）加载全部自定义模型包，启动时要 3–4 秒，期间渲染线程什么也做不了。
 * 改到 prepare 阶段（后台线程）执行：车万女仆自己的 asyncReloadAllPack 也是在后台线程调用同一个方法。
 * 所有监听器的 prepare 都完成后才开始 apply，所以后面的监听器看到的模型数据与原来相同。
 */
@Mixin(value = ReloadResourceEvent.class, remap = false)
public abstract class ReloadResourceEventMixin {
    @Shadow
    private static void reloadAllPack() {
        throw new AssertionError();
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void frmc$loadPacksOffThread(ResourceManager manager, ProfilerFiller profiler, CallbackInfoReturnable<Void> cir) {
        if (Boolean.getBoolean("frmc.disableMaidAnimationCache")) {
            reloadAllPack();
            return;
        }
        int hits = AnimationParseCache.MAID.duringReload(() -> reloadAllPack());
        LogManager.getLogger("FRMC").info("TLM: reused {} animation file parses during reload", hits);
    }

    @Redirect(method = "apply", at = @At(value = "INVOKE",
            target = "Lcom/github/tartaricacid/touhoulittlemaid/client/event/ReloadResourceEvent;reloadAllPack()V"))
    private void frmc$alreadyLoaded() {
    }
}
