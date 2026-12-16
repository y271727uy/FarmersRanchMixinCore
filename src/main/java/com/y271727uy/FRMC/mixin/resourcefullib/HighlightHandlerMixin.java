package com.y271727uy.FRMC.mixin.resourcefullib;

import com.google.gson.JsonElement;
import com.teamresourceful.resourcefullib.client.highlights.HighlightHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * ResourcefulLib 的方块高亮在 {@code apply}（主线程）里用 Codec 解码全部 JSON 并去重，启动时约 0.9 秒。
 * 它只读方块注册表、只写自己的两个静态缓存，而缓存只在世界里画方块轮廓时才读。
 * <p>
 * 没有进入世界时（启动、标题界面重载资源包），把原 {@code apply} 原样挪到 prepare 阶段末尾、在重载工作线程上执行
 * （其他 mod 对 apply 的 mixin 一并生效），主线程的 apply 收到同一份数据时直接跳过。
 * 世界里的重载照原样在主线程执行，避免与渲染线程读缓存并发。挪过去执行失败则不跳过，主线程照原样再来一次。
 * Checked against ResourcefulLib 1.20.1-2.1.29.
 */
@Mixin(value = HighlightHandler.class, remap = false)
public abstract class HighlightHandlerMixin {
    @Unique
    private volatile Object frmc$appliedEarly;

    @Shadow
    protected abstract void apply(Map<ResourceLocation, JsonElement> map, ResourceManager manager, ProfilerFiller profiler);

    @Inject(method = "m_5944_(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/lang/Object;",
            at = @At("RETURN"), require = 0)
    @SuppressWarnings("unchecked")
    private void frmc$applyOffThread(ResourceManager manager, ProfilerFiller profiler, CallbackInfoReturnable<Object> cir) {
        Object prepared = cir.getReturnValue();
        if (!(prepared instanceof Map<?, ?> map) || Minecraft.getInstance().level != null) {
            return;
        }
        try {
            apply((Map<ResourceLocation, JsonElement>) map, manager, profiler);
            frmc$appliedEarly = prepared;
        } catch (Throwable ignored) {
            // 主线程 apply 照原样重做
        }
    }

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"), cancellable = true)
    private void frmc$skipIfAppliedEarly(Map<ResourceLocation, JsonElement> map, ResourceManager manager, ProfilerFiller profiler,
                                         CallbackInfo ci) {
        Object early = frmc$appliedEarly;
        if (early != null && early == map) {
            frmc$appliedEarly = null;
            ci.cancel();
        }
    }
}
