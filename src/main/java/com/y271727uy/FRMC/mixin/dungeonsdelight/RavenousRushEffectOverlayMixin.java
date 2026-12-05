package com.y271727uy.FRMC.mixin.dungeonsdelight;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.yirmiri.dungeonsdelight.core.event.overlay.effect.RavenousRushEffectOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Dungeons Delight 的贪食冲刺覆盖层：只要玩家没有"贪食"效果，每帧都会以透明度 = 冲刺进度画一张全屏贴图，
 * 没有冲刺效果时透明度是 0，白画一个全屏四边形。透明度为 0 时跳过这次绘制，画面不变。
 */
@Mixin(value = RavenousRushEffectOverlay.class, remap = false)
public abstract class RavenousRushEffectOverlayMixin {
    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/yirmiri/dungeonsdelight/core/event/overlay/effect/RavenousRushEffectOverlay;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;F)V"))
    private void frmc$skipInvisibleOverlay(RavenousRushEffectOverlay self, GuiGraphics guiGraphics, ResourceLocation texture,
                                           float alpha, Operation<Void> original) {
        if (alpha > 0.0f) {
            original.call(self, guiGraphics, texture, alpha);
        }
    }
}
