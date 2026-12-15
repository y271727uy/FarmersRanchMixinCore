package com.y271727uy.FRMC.mixin.embeddium.gui;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.gui.widgets.FlatButtonWidget;
import org.embeddedt.embeddium.gui.EmbeddiumVideoOptionsScreen;
import org.embeddedt.embeddium.gui.frame.OptionPageFrame;
import org.embeddedt.embeddium.gui.theme.DefaultColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

// ELEMENT_ACTIVATED 被编译器内联，背景徽标的三个颜色通道也各自读取一次。
@Mixin(
    value = {FlatButtonWidget.class, EmbeddiumVideoOptionsScreen.class, OptionPageFrame.class},
    targets = "me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl$TickBoxControlElement",
    remap = false
)
public abstract class AccentColorMixin {
    @ModifyConstant(
        method = {"render", "m_88315_", "renderBackground", "m_280273_", "renderOptionTooltip"},
        constant = @Constant(intValue = DefaultColors.ELEMENT_ACTIVATED),
        require = 0
    )
    private int frmc$accentColor(int original) {
        return EmbeddiumPortConfig.accentColor();
    }
}
