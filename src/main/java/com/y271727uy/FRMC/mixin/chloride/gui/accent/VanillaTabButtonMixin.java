package com.y271727uy.FRMC.mixin.chloride.gui.accent;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.minecraft.client.gui.components.TabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(TabButton.class)
public abstract class VanillaTabButtonMixin {
    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = -1))
    private int frmc$selectedTabColor(int original) {
        TabButton button = (TabButton) (Object) this;
        return button.isSelected() && button.tab().getClass().getName().equals(
                "me.srrapero720.chloride.impl.sodium.screens.VanillaSettingsScreen$PageTab")
                ? EmbeddiumPortConfig.accentColor() : original;
    }
}
