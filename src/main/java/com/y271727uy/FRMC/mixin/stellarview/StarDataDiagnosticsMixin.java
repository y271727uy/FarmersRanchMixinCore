package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyDiagnostics;
import net.povstalec.stellarview.client.util.StarData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 天空诊断：给 {@code renderStars} 计时（只在 sky_diagnostics 开启时生效）。 */
@Mixin(value = StarData.class, remap = false)
public abstract class StarDataDiagnosticsMixin {
    @Inject(method = "renderStars", at = @At("HEAD"), require = 0)
    private void frmc$diagBegin(CallbackInfo ci) {
        SkyDiagnostics.begin(SkyDiagnostics.STARS);
    }

    @Inject(method = "renderStars", at = @At("RETURN"), require = 0)
    private void frmc$diagEnd(CallbackInfo ci) {
        SkyDiagnostics.end(SkyDiagnostics.STARS);
    }
}
