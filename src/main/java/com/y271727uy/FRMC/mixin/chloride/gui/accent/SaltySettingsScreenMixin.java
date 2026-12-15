package com.y271727uy.FRMC.mixin.chloride.gui.accent;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.srrapero720.chloride.impl.sodium.screens.SaltySettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = SaltySettingsScreen.class, remap = false)
public abstract class SaltySettingsScreenMixin {
    @Shadow
    protected abstract void requestRelayout();

    @WrapMethod(method = "apply")
    private void frmc$refreshAccent(Operation<Void> original) {
        int previous = EmbeddiumPortConfig.accentColor();
        original.call();
        if (previous != EmbeddiumPortConfig.accentColor()) {
            requestRelayout();
        }
    }
}
