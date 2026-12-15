package com.y271727uy.FRMC.mixin.chloride.gui.accent;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(targets = "me.srrapero720.chloride.impl.sodium.controls.VanillaSettingsList$Entry", remap = false)
public abstract class VanillaEntryMixin {
    @ModifyConstant(method = {"render", "m_6311_"}, constant = @Constant(intValue = -1))
    private int frmc$headerColor(int original) {
        return EmbeddiumPortConfig.accentColor();
    }
}
