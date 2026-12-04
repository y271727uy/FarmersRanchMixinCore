package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyDiagnostics;
import com.y271727uy.FRMC.integration.stellarview.SkyObjectBatcher;
import net.povstalec.stellarview.client.resourcepack.ViewCenter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 合批只在一次 {@code renderSky} 之内进行；天体画完、天空画完时把剩余的画掉。 */
@Mixin(value = ViewCenter.class, remap = false)
public abstract class ViewCenterBatchScopeMixin {
    @Inject(method = "renderSky", at = @At("HEAD"), require = 1)
    private void frmc$beginSky(CallbackInfoReturnable<Boolean> cir) {
        SkyDiagnostics.beginSky();
        SkyObjectBatcher.beginSky();
    }

    @Inject(method = "renderSky", at = @At("RETURN"), require = 1)
    private void frmc$endSky(CallbackInfoReturnable<Boolean> cir) {
        SkyObjectBatcher.endSky();
        SkyDiagnostics.endSky();
    }

    @Inject(method = "renderSkyObjectsFrom", at = @At("RETURN"), require = 1)
    private void frmc$endSkyObjects(CallbackInfoReturnable<Boolean> cir) {
        SkyObjectBatcher.endSkyObjects();
    }
}
