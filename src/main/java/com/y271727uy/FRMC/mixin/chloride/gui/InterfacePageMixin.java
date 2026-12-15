package com.y271727uy.FRMC.mixin.chloride.gui;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.srrapero720.chloride.Chloride;
import me.srrapero720.chloride.ChlorideConfig;
import me.srrapero720.chloride.forge.sodium.api.config.structure.ConfigBuilder;
import me.srrapero720.chloride.forge.sodium.api.config.structure.OptionPageBuilder;
import me.srrapero720.chloride.impl.SettingsScreens.Style;
import me.srrapero720.chloride.impl.sodium.SodiumFeatures;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "me.srrapero720.chloride.impl.sodium.pages.InterfacePage", remap = false)
public abstract class InterfacePageMixin {
    @ModifyReturnValue(method = "build", at = @At("RETURN"))
    private static OptionPageBuilder frmc$addScreenStyle(OptionPageBuilder page, ConfigBuilder builder) {
        var style = builder.createEnumOption(Chloride.id("settingsScreen"), Style.class)
                .setName(Component.translatable("frmc.chloride.screen_style"))
                .setTooltip(Component.translatable("frmc.chloride.screen_style.tooltip"))
                .setElementNameProvider(SodiumFeatures.enumNames("chloride.settings.design"))
                .setStorageHandler(SodiumFeatures.STORAGE)
                .setDefaultValue(Style.SODIUM)
                .setBinding(value -> ChlorideConfig.ui.settingsScreen = value, () -> ChlorideConfig.ui.settingsScreen);
        return page.addOptionGroup(builder.createOptionGroup().addOption(style));
    }
}
