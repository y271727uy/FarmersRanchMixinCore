package com.y271727uy.FRMC.mixin.minecraft.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.y271727uy.FRMC.capability.hud.HudFrameLimiter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * HUD 限帧重画缓存期间，把"主画面"指向缓存图：Xaero 等 mod 画完自己的离屏缓冲后会切回 getMainRenderTarget()，
 * 不这样做的话，它们之后的 HUD 会直接画到屏幕上而不进缓存。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftHudCaptureTargetMixin {
    @Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void frmc$hudCaptureTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget target = HudFrameLimiter.captureTarget();
        if (target != null) {
            cir.setReturnValue(target);
        }
    }
}
