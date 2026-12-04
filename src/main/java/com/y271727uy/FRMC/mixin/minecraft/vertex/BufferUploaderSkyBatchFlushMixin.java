package com.y271727uy.FRMC.mixin.minecraft.vertex;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.y271727uy.FRMC.integration.stellarview.SkyBatchState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stellar View 天空合批：别的即时绘制（流星、天空盒、日出等）发生前，先画掉攒着的天体层，保持先后顺序。
 * 没在合批时只是一次静态布尔判断。{@code drawWithShader} 自己设置着色器，所以在它开头 flush 不会影响它。
 */
@Mixin(BufferUploader.class)
public abstract class BufferUploaderSkyBatchFlushMixin {
    @Inject(method = "drawWithShader", at = @At("HEAD"), require = 1)
    private static void frmc$flushSkyBatch(BufferBuilder.RenderedBuffer buffer, CallbackInfo ci) {
        SkyBatchState.flushIfPending();
    }
}
