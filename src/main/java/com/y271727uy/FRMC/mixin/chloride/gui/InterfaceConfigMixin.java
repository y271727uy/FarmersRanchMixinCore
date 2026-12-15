package com.y271727uy.FRMC.mixin.chloride.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.srrapero720.chloride.impl.SettingsScreens.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "me.srrapero720.chloride.ChlorideConfig$InterfaceConfig", remap = false)
public abstract class InterfaceConfigMixin {
    // Set the initial value before WaterConfig loads any saved choice.
    @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD",
            target = "Lme/srrapero720/chloride/impl/SettingsScreens$Style;CHLORIDE:Lme/srrapero720/chloride/impl/SettingsScreens$Style;"),
            require = 0)
    private Style frmc$defaultScreen(Style original) {
        return Style.SODIUM;
    }
}
