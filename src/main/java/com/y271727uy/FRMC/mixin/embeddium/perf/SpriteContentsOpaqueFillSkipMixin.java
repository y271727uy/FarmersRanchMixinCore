package com.y271727uy.FRMC.mixin.embeddium.perf;

import com.mojang.blaze3d.platform.NativeImage;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.OpaqueSpriteFillSkip;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 跳过 Embeddium 对没有全透明像素的贴图做的透明像素填色。
 * 目标方法由 Embeddium 的 SpriteContentsMixin 合并进 SpriteContents，priority 高于它以保证在其之后应用；
 * Embeddium 改名或删掉该方法时 require = 0 让本 mixin 静默失效，回到原行为。
 */
@Mixin(value = SpriteContents.class, priority = 1100)
public abstract class SpriteContentsOpaqueFillSkipMixin {
    @Dynamic("Merged into SpriteContents by Embeddium's SpriteContentsMixin")
    @Inject(method = "sodium$fillInTransparentPixelColors", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void frmc$skipOpaqueSprites(NativeImage image, CallbackInfo ci) {
        if (!EmbeddiumPortConfig.opaqueSpriteFillSkip()) {
            return;
        }
        boolean skip = !OpaqueSpriteFillSkip.hasFullyTransparentPixel(image);
        OpaqueSpriteFillSkip.record(skip);
        if (skip) {
            ci.cancel();
        }
    }
}
