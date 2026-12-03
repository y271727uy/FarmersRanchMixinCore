package com.y271727uy.FRMC.mixin.sereneseasons;

import com.y271727uy.FRMC.integration.sereneseasons.SeasonColorCache;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SS 配置走 GlitchCore 而不是 ForgeConfigSpec，在 {@code load()} 结束时清空季节颜色缓存。 */
@Pseudo
@Mixin(targets = "sereneseasons.config.SeasonsConfig", remap = false)
public abstract class SeasonsConfigReloadMixin {
    @Inject(method = "load", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$invalidateColorCache(CallbackInfo ci) {
        SeasonColorCache.invalidate();
    }
}
