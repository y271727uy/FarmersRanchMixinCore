package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyBatchState;
import net.povstalec.stellarview.client.util.CelestialBuffer;
import net.povstalec.stellarview.client.util.CelestialInstancedBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 星星、尘埃云用自己的缓冲绘制，模式是 {@code bind(); drawWithShader(...); unbind()}。在 {@code bind} 之前
 * 先画掉攒着的天体层：此时它们还没绑定任何东西，flush 不会打乱它们的 GL 状态。
 */
@Mixin(value = {CelestialBuffer.class, CelestialInstancedBuffer.class}, remap = false)
public abstract class CelestialBufferBatchFlushMixin {
    @Inject(method = "bind", at = @At("HEAD"), require = 1)
    private void frmc$flushBeforeBind(CallbackInfo ci) {
        SkyBatchState.flushIfPending();
    }
}
