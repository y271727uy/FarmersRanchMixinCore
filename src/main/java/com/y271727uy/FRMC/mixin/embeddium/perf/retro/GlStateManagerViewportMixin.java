package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.mojang.blaze3d.platform.GlStateManager;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.GlViewportCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlStateManager.class)
public abstract class GlStateManagerViewportMixin {
    @Inject(method = "_viewport(IIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheViewport(int x, int y, int width, int height, CallbackInfo ci) {
        if (EmbeddiumPortConfig.glViewportCache() && GlViewportCache.trySkip(x, y, width, height)) {
            ci.cancel();
        }
    }

    @Inject(method = "_glBindFramebuffer(II)V", at = @At("HEAD"), require = 0)
    private static void frmc$invalidateViewportOnFboBind(int target, int framebuffer, CallbackInfo ci) {
        if (EmbeddiumPortConfig.glViewportCache()) {
            GlViewportCache.invalidate();
        }
    }
}
