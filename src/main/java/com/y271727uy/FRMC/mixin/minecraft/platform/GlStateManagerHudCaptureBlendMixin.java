package com.y271727uy.FRMC.mixin.minecraft.platform;

import com.mojang.blaze3d.platform.GlStateManager;
import com.y271727uy.FRMC.capability.hud.HudFrameLimiter;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUD 限帧重画缓存期间修正透明度通道的混合。原版 {@code defaultBlendFunc()} 的透明度因子是 ONE/ZERO（新透明度直接覆盖旧的），
 * 画在屏幕上看不出来，画进透明缓存时，任何半透明或全透明的绘制都会把下面已画好的 HUD 透明度改低，贴回屏幕后那块就缺了。
 * 只在重画缓存时、且颜色通道是标准半透明混合（SRC_ALPHA/ONE_MINUS_SRC_ALPHA）时，把透明度因子换成 ONE/ONE_MINUS_SRC_ALPHA
 * （标准叠加）。颜色通道不变，所以缓存贴回去后与直接画在屏幕上一致。其他时候不做任何事。
 */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerHudCaptureBlendMixin {
    @Inject(method = "_blendFuncSeparate", at = @At("HEAD"), cancellable = true)
    private static void frmc$overAlphaSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, CallbackInfo ci) {
        if (srcRgb == GL11.GL_SRC_ALPHA && dstRgb == GL11.GL_ONE_MINUS_SRC_ALPHA
                && srcAlpha == GL11.GL_ONE && dstAlpha == GL11.GL_ZERO
                && HudFrameLimiter.captureTarget() != null) {
            ci.cancel();
            GlStateManager._blendFuncSeparate(srcRgb, dstRgb, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    @Inject(method = "_blendFunc", at = @At("HEAD"), cancellable = true)
    private static void frmc$overAlpha(int src, int dst, CallbackInfo ci) {
        if (src == GL11.GL_SRC_ALPHA && dst == GL11.GL_ONE_MINUS_SRC_ALPHA && HudFrameLimiter.captureTarget() != null) {
            ci.cancel();
            GlStateManager._blendFuncSeparate(src, dst, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }
}
