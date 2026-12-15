package com.y271727uy.FRMC.mixin.chloride.gui.accent;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.srrapero720.chloride.forge.sodium.client.config.structure.ModOptions;
import me.srrapero720.chloride.forge.sodium.client.gui.ColorTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ModOptions.class, remap = false)
public abstract class ModOptionsMixin {
    @Unique
    private static ColorTheme frmc$accentTheme;

    // All three custom layouts cache this palette in their tabs and option rows.
    @ModifyReturnValue(method = "theme", at = @At("RETURN"))
    private ColorTheme frmc$theme(ColorTheme original) {
        int accent = EmbeddiumPortConfig.accentColor();
        if (frmc$accentTheme == null || frmc$accentTheme.theme != accent) {
            frmc$accentTheme = new ColorTheme(accent);
        }
        return frmc$accentTheme;
    }
}
