package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyDiagnostics;
import net.povstalec.stellarview.client.render.space_objects.TexturedObjectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 天空诊断：给 {@code renderTextureLayers} 计时（只在 sky_diagnostics 开启时生效）。 */
@Mixin(value = TexturedObjectRenderer.class, remap = false)
public abstract class TexturedObjectRendererDiagnosticsMixin {
    @Inject(method = "renderTextureLayers", at = @At("HEAD"), require = 0)
    private void frmc$diagBegin(CallbackInfo ci) {
        SkyDiagnostics.begin(SkyDiagnostics.TEXTURED);
    }

    @Inject(method = "renderTextureLayers", at = @At("RETURN"), require = 0)
    private void frmc$diagEnd(CallbackInfo ci) {
        SkyDiagnostics.end(SkyDiagnostics.TEXTURED);
    }
}
